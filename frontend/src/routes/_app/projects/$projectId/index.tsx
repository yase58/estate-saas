import { Link, createFileRoute, notFound, useNavigate } from '@tanstack/react-router'
import { useQueryClient, useSuspenseQuery } from '@tanstack/react-query'
import { ArrowLeftIcon, PencilIcon, Trash2Icon, UsersIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { isOfficeAdmin, useMe } from '@/features/auth/session'
import { projectQuery } from '@/features/projects/api'
import { ProjectDescriptionEditor } from '@/features/projects/description-editor'
import { categoryLabel, formatDelivery, formatPriceRange, highlightLines } from '@/features/projects/format'
import { Gallery } from '@/features/gallery/gallery'
import { PitchCard } from '@/features/pitch/pitch-card'
import { SubjectVoiceNotes } from '@/features/voice/subject-voice-notes'

export const Route = createFileRoute('/_app/projects/$projectId/')({
  loader: async ({ context, params }) => {
    const project = await context.queryClient.ensureQueryData(projectQuery(params.projectId))
    if (!project) throw notFound()
  },
  notFoundComponent: () => (
    <div className="mx-auto flex max-w-4xl flex-col gap-2 px-4 py-10 md:px-8">
      <h1 className="text-2xl font-semibold">Proje bulunamadı</h1>
      <p className="text-muted-foreground">Silinmiş olabilir.</p>
      <Button asChild variant="outline" className="self-start">
        <Link to="/projects">Projelere dön</Link>
      </Button>
    </div>
  ),
  component: ProjectPage,
})

function ProjectPage() {
  const { projectId } = Route.useParams()
  const { data: project } = useSuspenseQuery(projectQuery(projectId))
  const me = useMe()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  if (!project) return null
  const p = project
  const price = formatPriceRange(p)
  const delivery = formatDelivery(p.deliveryDate)
  const highlights = highlightLines(p.highlights)

  async function remove() {
    const { error } = await api.DELETE('/projects/{id}', { params: { path: { id: projectId } } })
    if (error) {
      toast.error(problemMessage(error, 'Proje silinemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: ['projects'] })
    toast.success(`${p.name} silindi`)
    await navigate({ to: '/projects', replace: true })
  }

  return (
    <div className="mx-auto flex w-full max-w-4xl flex-col gap-6 px-4 py-4 md:px-8 md:py-8">
      <div className="flex items-center justify-between">
        <Button asChild variant="ghost" size="sm" className="-ml-2">
          <Link to="/projects">
            <ArrowLeftIcon data-icon="inline-start" />
            Projeler
          </Link>
        </Button>
        <Button asChild variant="outline" size="sm">
          <Link to="/projects/$projectId/edit" params={{ projectId }}>
            <PencilIcon data-icon="inline-start" />
            Düzenle
          </Link>
        </Button>
      </div>

      <header className="flex flex-col gap-2">
        <Badge variant="secondary" className="self-start">
          {categoryLabel[p.category]}
        </Badge>
        <h1 className="text-3xl font-semibold break-words md:text-4xl">{p.name}</h1>
        {p.location && <p className="text-muted-foreground">{p.location}</p>}
      </header>

      <Gallery
        kind="projects"
        ownerId={p.id}
        name={p.name}
        images={p.images}
        emptyHint="Cephe, örnek daire ve vaziyet planı görsellerini ekleyin. İlk görsel kapak olur."
      />

      <dl className="grid grid-cols-1 gap-4 rounded-xl border bg-card p-4 sm:grid-cols-2">
        <Detail label="Fiyat" value={price || 'Belirtilmedi'} muted={!price} />
        <Detail label="Teslim" value={delivery || 'Belirtilmedi'} muted={!delivery} />
        <div className="flex flex-col gap-1 sm:col-span-2">
          <dt className="text-sm text-muted-foreground">Oda tipleri</dt>
          <dd className="flex flex-wrap gap-1.5">
            {p.roomTypes.length ? (
              p.roomTypes.map((t) => (
                <Badge key={t} variant="outline" className="tabular-nums">
                  {t}
                </Badge>
              ))
            ) : (
              <span className="text-muted-foreground">Belirtilmedi</span>
            )}
          </dd>
        </div>
        {p.paymentPlan && (
          <div className="flex flex-col gap-0.5 sm:col-span-2">
            <dt className="text-sm text-muted-foreground">Ödeme planı</dt>
            <dd className="font-medium whitespace-pre-line">{p.paymentPlan}</dd>
          </div>
        )}
      </dl>

      {highlights.length > 0 && (
        <section className="flex flex-col gap-2">
          <h2 className="text-lg font-semibold">Öne çıkanlar</h2>
          <ul className="grid gap-x-6 gap-y-1.5 sm:grid-cols-2">
            {highlights.map((h) => (
              <li key={h} className="flex gap-2">
                <span className="mt-2 size-1.5 shrink-0 rounded-full bg-primary" aria-hidden="true" />
                {h}
              </li>
            ))}
          </ul>
        </section>
      )}

      <Button asChild variant="outline" className="self-start">
        <Link to="/customers" search={{ tag: p.name }}>
          <UsersIcon data-icon="inline-start" />
          İlgilenen müşteriler
        </Link>
      </Button>

      <PitchCard project={p} />

      <section className="flex flex-col gap-3">
        <h2 className="text-lg font-semibold">Projeyi anlatın</h2>
        <SubjectVoiceNotes subject="projects" subjectId={p.id} />
      </section>

      <ProjectDescriptionEditor key={p.updatedAt} project={p} />

      {isOfficeAdmin(me.role) && (
        <AlertDialog>
          <AlertDialogTrigger asChild>
            <Button variant="ghost" className="self-start text-destructive">
              <Trash2Icon data-icon="inline-start" />
              Projeyi sil
            </Button>
          </AlertDialogTrigger>
          <AlertDialogContent>
            <AlertDialogHeader>
              <AlertDialogTitle>{p.name} silinsin mi?</AlertDialogTitle>
              <AlertDialogDescription>
                Proje ve tüm görselleri silinir. Müşteri kartlarındaki proje etiketi kalır.
              </AlertDialogDescription>
            </AlertDialogHeader>
            <AlertDialogFooter>
              <AlertDialogCancel>Vazgeç</AlertDialogCancel>
              <AlertDialogAction variant="destructive" onClick={() => void remove()}>
                Projeyi sil
              </AlertDialogAction>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>
      )}
    </div>
  )
}

function Detail({ label, value, muted = false }: { label: string; value: string; muted?: boolean }) {
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className={muted ? 'text-muted-foreground' : 'font-medium'}>{value}</dd>
    </div>
  )
}
