import { Link, createFileRoute, notFound, useNavigate } from '@tanstack/react-router'
import { useQueryClient, useSuspenseQuery } from '@tanstack/react-query'
import { ArrowLeftIcon, MessageCircleIcon, PencilIcon, PhoneIcon, Trash2Icon } from 'lucide-react'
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
import { visibilityLabel } from '@/features/pool/visibility'
import { Button } from '@/components/ui/button'
import { formatPhone, whatsappLink } from '@/features/customers/format'
import { Gallery } from '@/features/gallery/gallery'
import { listingQuery } from '@/features/listings/api'
import {
  dealTypeLabel,
  deedStatusLabel,
  facadeLabel,
  formatArea,
  formatListingLocation,
  formatPrice,
  listingStatusLabel,
  propertyTypeLabel,
} from '@/features/listings/format'
import { SubjectMatches } from '@/features/matches/subject-matches'
import { SubjectDescription } from '@/features/voice/subject-description'
import { SubjectVoiceNotes } from '@/features/voice/subject-voice-notes'

export const Route = createFileRoute('/_app/listings/$listingId/')({
  loader: async ({ context, params }) => {
    const listing = await context.queryClient.ensureQueryData(listingQuery(params.listingId))
    if (!listing) throw notFound()
  },
  notFoundComponent: () => (
    <div className="mx-auto flex max-w-4xl flex-col gap-2 px-4 py-10 md:px-8">
      <h1 className="text-2xl font-semibold">İlan bulunamadı</h1>
      <p className="text-muted-foreground">Silinmiş olabilir.</p>
      <Button asChild variant="outline" className="self-start">
        <Link to="/listings">İlanlara dön</Link>
      </Button>
    </div>
  ),
  component: ListingPage,
})

function ListingPage() {
  const { listingId } = Route.useParams()
  const { data: listing } = useSuspenseQuery(listingQuery(listingId))
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  if (!listing) return null
  const l = listing
  const area = formatArea(l.areaGross, l.areaNet)

  async function remove() {
    const { error } = await api.DELETE('/listings/{id}', { params: { path: { id: listingId } } })
    if (error) {
      toast.error(problemMessage(error, 'İlan silinemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: ['listings'] })
    toast.success('İlan silindi')
    await navigate({ to: '/listings', replace: true })
  }

  return (
    <div className="mx-auto flex w-full max-w-4xl flex-col gap-6 px-4 py-4 md:px-8 md:py-8">
      <div className="flex items-center justify-between">
        <Button asChild variant="ghost" size="sm" className="-ml-2">
          <Link to="/listings">
            <ArrowLeftIcon data-icon="inline-start" />
            İlanlar
          </Link>
        </Button>
        {l.canEdit && (
          <Button asChild variant="outline" size="sm">
            <Link to="/listings/$listingId/edit" params={{ listingId }}>
              <PencilIcon data-icon="inline-start" />
              Düzenle
            </Link>
          </Button>
        )}
      </div>

      <header className="flex flex-col gap-2">
        <div className="flex flex-wrap gap-1.5">
          <Badge variant="secondary">{dealTypeLabel[l.dealType]}</Badge>
          <Badge variant="outline">{propertyTypeLabel[l.propertyType]}</Badge>
          {l.status !== 'ACTIVE' && <Badge variant="outline">{listingStatusLabel[l.status]}</Badge>}
          {l.visibility !== 'PRIVATE' && <Badge variant="outline">{visibilityLabel[l.visibility]}</Badge>}
        </div>
        <h1 className="text-3xl font-semibold break-words">{l.title}</h1>
        <p className="text-muted-foreground">{formatListingLocation(l) || 'Konum belirtilmedi'}</p>
        <p className="font-heading text-2xl font-bold tabular-nums">{formatPrice(l)}</p>
      </header>

      <Gallery
        kind="listings"
        ownerId={l.id}
        name={l.title}
        images={l.images}
        canEdit={l.canEdit}
        emptyHint="Salon, mutfak, odalar ve cephe görsellerini ekleyin. İlk görsel kapak olur."
      />

      <dl className="grid grid-cols-2 gap-4 rounded-xl border bg-card p-4">
        <Detail label="Oda" value={l.roomType} />
        <Detail label="Alan" value={area} />
        <Detail label="Kat" value={l.floor} />
        <Detail label="Bina yaşı" value={l.buildingAge != null ? String(l.buildingAge) : null} />
        <Detail label="Tapu" value={l.deedStatus ? deedStatusLabel[l.deedStatus] : null} />
        <Detail label="Cephe" value={l.facades.map((f) => facadeLabel[f]).join(', ')} />
        <Detail label="Kredi" value={l.mortgageEligible ? 'Krediye uygun' : 'Krediye uygun değil'} />
        <Detail label="Sorumlu danışman" value={l.ownerName} />
        {l.address && (
          <div className="col-span-2">
            <Detail label="Adres" value={l.address} />
          </div>
        )}
      </dl>

      <SubjectMatches listingId={l.id} />

      {(l.contactName || l.contactPhone || l.source) && (
        <section className="flex flex-col gap-2 rounded-xl border p-4">
          <h2 className="text-sm text-muted-foreground">Mal sahibi / kaynak</h2>
          <p className="font-medium">
            {[l.contactName, l.source].filter(Boolean).join(', ') || 'İsim belirtilmedi'}
          </p>
          {l.contactPhone && (
            <div className="grid grid-cols-2 gap-2 sm:flex">
              <Button asChild variant="outline">
                <a href={`tel:${l.contactPhone}`}>
                  <PhoneIcon data-icon="inline-start" />
                  {formatPhone(l.contactPhone)}
                </a>
              </Button>
              <Button asChild variant="outline">
                <a href={whatsappLink(l.contactPhone)} target="_blank" rel="noreferrer">
                  <MessageCircleIcon data-icon="inline-start" />
                  WhatsApp
                </a>
              </Button>
            </div>
          )}
        </section>
      )}

      {l.canEdit && (
        <section className="flex flex-col gap-3">
          <h2 className="text-lg font-semibold">İlanı anlatın</h2>
          <SubjectVoiceNotes subject="listings" subjectId={l.id} />
        </section>
      )}

      <SubjectDescription
        key={l.updatedAt}
        subject="listings"
        id={l.id}
        description={l.description}
        canEdit={l.canEdit}
        placeholder="Evin durumu, manzara, ulaşım…"
      />

      {l.canEdit && (
        <AlertDialog>
          <AlertDialogTrigger asChild>
            <Button variant="ghost" className="self-start text-destructive">
              <Trash2Icon data-icon="inline-start" />
              İlanı sil
            </Button>
          </AlertDialogTrigger>
          <AlertDialogContent>
            <AlertDialogHeader>
              <AlertDialogTitle>İlan silinsin mi?</AlertDialogTitle>
              <AlertDialogDescription>
                İlan, görselleri ve sesli anlatımları silinir. Satıldıysa silmek yerine durumunu değiştirebilirsiniz.
              </AlertDialogDescription>
            </AlertDialogHeader>
            <AlertDialogFooter>
              <AlertDialogCancel>Vazgeç</AlertDialogCancel>
              <AlertDialogAction variant="destructive" onClick={() => void remove()}>
                İlanı sil
              </AlertDialogAction>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>
      )}
    </div>
  )
}

function Detail({ label, value }: { label: string; value: string | null | undefined }) {
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className={value ? 'font-medium' : 'text-muted-foreground'}>{value || 'Belirtilmedi'}</dd>
    </div>
  )
}
