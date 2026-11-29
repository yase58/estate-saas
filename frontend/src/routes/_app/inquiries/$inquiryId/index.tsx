import { Link, createFileRoute, notFound, useNavigate } from '@tanstack/react-router'
import { useQueryClient, useSuspenseQuery } from '@tanstack/react-query'
import { ArrowLeftIcon, PencilIcon, Trash2Icon, UserIcon } from 'lucide-react'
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
import { formatBudget } from '@/features/customers/format'
import { inquiryQuery } from '@/features/inquiries/api'
import { formatAreaRange, inquiryStatusLabel } from '@/features/inquiries/format'
import { dealTypeLabel, propertyTypeLabel } from '@/features/listings/format'
import { SubjectMatches } from '@/features/matches/subject-matches'
import { SubjectDescription } from '@/features/voice/subject-description'
import { SubjectVoiceNotes } from '@/features/voice/subject-voice-notes'

export const Route = createFileRoute('/_app/inquiries/$inquiryId/')({
  loader: async ({ context, params }) => {
    const inquiry = await context.queryClient.ensureQueryData(inquiryQuery(params.inquiryId))
    if (!inquiry) throw notFound()
  },
  notFoundComponent: () => (
    <div className="mx-auto flex max-w-4xl flex-col gap-2 px-4 py-10 md:px-8">
      <h1 className="text-2xl font-semibold">Talep bulunamadı</h1>
      <p className="text-muted-foreground">Silinmiş ya da müşterisi başka bir danışmana atanmış olabilir.</p>
      <Button asChild variant="outline" className="self-start">
        <Link to="/inquiries">Taleplere dön</Link>
      </Button>
    </div>
  ),
  component: InquiryPage,
})

function InquiryPage() {
  const { inquiryId } = Route.useParams()
  const { data: inquiry } = useSuspenseQuery(inquiryQuery(inquiryId))
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  if (!inquiry) return null
  const i = inquiry

  async function remove() {
    const { error } = await api.DELETE('/inquiries/{id}', { params: { path: { id: inquiryId } } })
    if (error) {
      toast.error(problemMessage(error, 'Talep silinemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: ['inquiries'] })
    toast.success('Talep silindi')
    await navigate({ to: '/inquiries', replace: true })
  }

  return (
    <div className="mx-auto flex w-full max-w-4xl flex-col gap-6 px-4 py-4 md:px-8 md:py-8">
      <div className="flex items-center justify-between">
        <Button asChild variant="ghost" size="sm" className="-ml-2">
          <Link to="/inquiries">
            <ArrowLeftIcon data-icon="inline-start" />
            Talepler
          </Link>
        </Button>
        <Button asChild variant="outline" size="sm">
          <Link to="/inquiries/$inquiryId/edit" params={{ inquiryId }}>
            <PencilIcon data-icon="inline-start" />
            Düzenle
          </Link>
        </Button>
      </div>

      <header className="flex flex-col gap-2">
        <div className="flex flex-wrap gap-1.5">
          <Badge variant="secondary">
            {dealTypeLabel[i.dealType]} {propertyTypeLabel[i.propertyType].toLocaleLowerCase('tr-TR')}
          </Badge>
          {i.status === 'CLOSED' && <Badge variant="outline">{inquiryStatusLabel.CLOSED}</Badge>}
          {i.visibility !== 'PRIVATE' && <Badge variant="outline">{visibilityLabel[i.visibility]}</Badge>}
        </div>
        <h1 className="text-3xl font-semibold break-words">{i.customerName}</h1>
        <Button asChild variant="link" className="self-start px-0">
          <Link to="/customers/$customerId" params={{ customerId: i.customerId }}>
            <UserIcon data-icon="inline-start" />
            Müşteri kartı
          </Link>
        </Button>
      </header>

      <dl className="grid grid-cols-2 gap-4 rounded-xl border bg-card p-4">
        <div className="col-span-2 flex flex-col gap-0.5">
          <dt className="text-sm text-muted-foreground">Konum</dt>
          <dd className={i.locationText ? 'font-medium' : 'text-muted-foreground'}>{i.locationText || 'Fark etmez'}</dd>
        </div>
        <Detail label="Oda" value={i.roomTypes.join(', ')} />
        <Detail label="Alan" value={formatAreaRange(i.areaMin, i.areaMax)} />
        <Detail label={i.dealType === 'RENT' ? 'Aylık kira' : 'Bütçe'} value={formatBudget(i.budgetMin, i.budgetMax)} />
        <Detail
          label="Ödeme"
          value={[i.mortgage && 'Kredi kullanacak', i.tradeIn && 'Takas teklif ediyor'].filter(Boolean).join(', ')}
        />
        {i.urgencyNote && (
          <div className="col-span-2">
            <Detail label="Aciliyet" value={i.urgencyNote} />
          </div>
        )}
      </dl>

      <SubjectMatches inquiryId={i.id} />

      <section className="flex flex-col gap-3">
        <h2 className="text-lg font-semibold">Talebi anlatın</h2>
        <SubjectVoiceNotes subject="inquiries" subjectId={i.id} />
      </section>

      <SubjectDescription
        key={i.updatedAt}
        subject="inquiries"
        id={i.id}
        description={i.description}
        canEdit
        placeholder="Neye önem veriyor, nelerden kaçınıyor?"
      />

      <AlertDialog>
        <AlertDialogTrigger asChild>
          <Button variant="ghost" className="self-start text-destructive">
            <Trash2Icon data-icon="inline-start" />
            Talebi sil
          </Button>
        </AlertDialogTrigger>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Talep silinsin mi?</AlertDialogTitle>
            <AlertDialogDescription>
              Talep ve sesli anlatımları silinir. Müşteri vazgeçtiyse silmek yerine talebi kapatabilirsiniz.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Vazgeç</AlertDialogCancel>
            <AlertDialogAction variant="destructive" onClick={() => void remove()}>
              Talebi sil
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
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
