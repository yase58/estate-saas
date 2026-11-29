import { useState } from 'react'
import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckIcon, InboxIcon, MailIcon, NetworkIcon, XIcon } from 'lucide-react'
import { toast } from 'sonner'
import { z } from 'zod'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { PortfolioTabs } from '@/components/portfolio-tabs'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Skeleton } from '@/components/ui/skeleton'
import { Textarea } from '@/components/ui/textarea'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { formatDateTime, formatTRY } from '@/features/customers/format'
import {
  contactRequestsQuery,
  poolInquiriesQuery,
  poolListingsQuery,
  type ContactRequest,
  type PoolInquiry,
} from '@/features/pool/api'
import { inquiryTitle } from '@/features/pool/format'
import { HolderBlock } from '@/features/pool/holder'
import { PoolListingCard } from '@/features/pool/pool-listing-card'

const searchSchema = z.object({
  view: z.enum(['listings', 'inquiries', 'requests']).optional().catch(undefined),
  deal: z.enum(['SALE', 'RENT']).optional().catch(undefined),
})

export const Route = createFileRoute('/_app/pool')({
  validateSearch: searchSchema,
  component: PoolPage,
})

/** Other offices' pooled listings and inquiries, and contact requests between offices. */
function PoolPage() {
  const search = Route.useSearch()
  const navigate = useNavigate({ from: Route.fullPath })
  const view = search.view ?? 'listings'
  const { data: requests = [] } = useQuery(contactRequestsQuery)
  const waiting = requests.filter((r) => r.incoming && r.status === 'PENDING').length

  return (
    <Page title="Ortak havuz">
      <PortfolioTabs />
      <p className="-mt-3 text-muted-foreground">
        Diğer ofislerin paylaştığı ilan ve talepler. Talepleriniz bu ilanlarla otomatik eşleşir; sonuçlar Eşleşmeler'de.
      </p>
      <div className="flex flex-wrap items-center gap-2">
        <ToggleGroup
          type="single"
          variant="outline"
          size="sm"
          value={view}
          onValueChange={(v) => v && void navigate({ search: (p) => ({ ...p, view: v === 'listings' ? undefined : (v as typeof view) }), replace: true })}
          aria-label="Görünüm"
        >
          <ToggleGroupItem value="listings">İlanlar</ToggleGroupItem>
          <ToggleGroupItem value="inquiries">Talepler</ToggleGroupItem>
          <ToggleGroupItem value="requests">
            İstekler
            {waiting > 0 && <Badge className="ml-1.5 h-5 min-w-5 px-1.5">{waiting}</Badge>}
          </ToggleGroupItem>
        </ToggleGroup>
        {view !== 'requests' && (
          <ToggleGroup
            type="single"
            variant="outline"
            size="sm"
            value={search.deal ?? 'ALL'}
            onValueChange={(v) => v && void navigate({ search: (p) => ({ ...p, deal: v === 'ALL' ? undefined : (v as 'SALE' | 'RENT') }), replace: true })}
            aria-label="İşlem türü"
          >
            <ToggleGroupItem value="ALL">Tümü</ToggleGroupItem>
            <ToggleGroupItem value="SALE">Satılık</ToggleGroupItem>
            <ToggleGroupItem value="RENT">Kiralık</ToggleGroupItem>
          </ToggleGroup>
        )}
      </div>
      {view === 'listings' && <Listings deal={search.deal} />}
      {view === 'inquiries' && <Inquiries deal={search.deal} />}
      {view === 'requests' && <Requests requests={requests} />}
    </Page>
  )
}

function Nothing({ title, text }: { title: string; text: string }) {
  return (
    <Empty>
      <EmptyHeader>
        <EmptyMedia variant="icon">
          <NetworkIcon />
        </EmptyMedia>
        <EmptyTitle>{title}</EmptyTitle>
        <EmptyDescription>{text}</EmptyDescription>
      </EmptyHeader>
    </Empty>
  )
}

function Listings({ deal }: { deal?: 'SALE' | 'RENT' }) {
  const { data, isPending } = useQuery(poolListingsQuery({ dealType: deal }))
  if (isPending) return <Skeleton className="h-48" />
  if (!data?.length)
    return <Nothing title="Havuzda ilan yok" text="Diğer ofisler ilanlarını havuza açtıkça burada görünür." />
  return (
    <ul className="flex flex-col gap-3">
      {data.map((l) => (
        <PoolListingCard key={l.id} listing={l} />
      ))}
    </ul>
  )
}

function budget(i: PoolInquiry) {
  if (i.budgetMin != null && i.budgetMax != null) return `${formatTRY(i.budgetMin)} – ${formatTRY(i.budgetMax)}`
  if (i.budgetMax != null) return `en fazla ${formatTRY(i.budgetMax)}`
  if (i.budgetMin != null) return `en az ${formatTRY(i.budgetMin)}`
  return null
}

function Inquiries({ deal }: { deal?: 'SALE' | 'RENT' }) {
  const { data, isPending } = useQuery(poolInquiriesQuery({ dealType: deal }))
  if (isPending) return <Skeleton className="h-48" />
  if (!data?.length)
    return <Nothing title="Havuzda talep yok" text="Diğer ofisler müşteri taleplerini havuza açtıkça burada görünür." />
  return (
    <ul className="flex flex-col gap-3">
      {data.map((i) => {
        const title = inquiryTitle(i)
        const area = i.areaMin != null || i.areaMax != null ? `${i.areaMin ?? '…'}–${i.areaMax ?? '…'} m²` : null
        return (
          <li key={i.id} className="flex flex-col gap-2 rounded-xl border bg-card p-4">
            <div className="flex flex-col gap-0.5">
              <span className="font-semibold">{title}</span>
              <span className="text-sm text-muted-foreground">
                {[i.locationText, i.roomTypes.join(', '), area, budget(i), i.mortgage ? 'kredi kullanacak' : null]
                  .filter(Boolean)
                  .join(', ')}
              </span>
            </div>
            <HolderBlock record={i} kind="INQUIRY" title={title} />
          </li>
        )
      })}
    </ul>
  )
}

function Requests({ requests }: { requests: ContactRequest[] }) {
  if (!requests.length)
    return (
      <Nothing
        title="İstek yok"
        text="Gizli bir ilan ya da talep için iletişim istediğinizde ve size istek geldiğinde burada görünür."
      />
    )
  const incoming = requests.filter((r) => r.incoming)
  const outgoing = requests.filter((r) => !r.incoming)
  return (
    <div className="flex flex-col gap-6">
      {incoming.length > 0 && (
        <section className="flex flex-col gap-3" aria-labelledby="incoming-title">
          <h2 id="incoming-title" className="text-lg font-semibold">
            Size gelenler
          </h2>
          <ul className="flex flex-col gap-3">
            {incoming.map((r) => (
              <IncomingRequest key={r.id} request={r} />
            ))}
          </ul>
        </section>
      )}
      {outgoing.length > 0 && (
        <section className="flex flex-col gap-3" aria-labelledby="outgoing-title">
          <h2 id="outgoing-title" className="text-lg font-semibold">
            Gönderdikleriniz
          </h2>
          <ul className="flex flex-col gap-3">
            {outgoing.map((r) => (
              <li key={r.id} className="flex flex-col gap-2 rounded-xl border bg-card p-4">
                <div className="flex items-start justify-between gap-2">
                  <span className="font-medium">{r.subjectTitle}</span>
                  <RequestStatus status={r.status} />
                </div>
                <span className="text-sm text-muted-foreground">{formatDateTime(r.createdAt)}</span>
                {r.status === 'ACCEPTED' && (
                  <p className="flex flex-wrap items-center gap-x-2 text-sm">
                    {r.responderOffice}, {r.responderName}
                    {r.responderEmail && (
                      <a href={`mailto:${r.responderEmail}`} className="inline-flex items-center gap-1 text-primary hover:underline">
                        <MailIcon className="size-4" aria-hidden="true" />
                        {r.responderEmail}
                      </a>
                    )}
                  </p>
                )}
                {r.responseNote && <p className="text-sm">“{r.responseNote}”</p>}
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}

function RequestStatus({ status }: { status: string }) {
  if (status === 'ACCEPTED') return <Badge>Onaylandı</Badge>
  if (status === 'DECLINED') return <Badge variant="outline">Reddedildi</Badge>
  return <Badge variant="secondary">Bekliyor</Badge>
}

function IncomingRequest({ request: r }: { request: ContactRequest }) {
  const queryClient = useQueryClient()
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)

  async function answer(accept: boolean) {
    setBusy(true)
    const { data, error } = await api.POST('/pool/contact-requests/{id}/answer', {
      params: { path: { id: r.id } },
      body: { accept, note: note.trim() || undefined },
    })
    setBusy(false)
    if (!data) {
      toast.error(problemMessage(error, 'Yanıt kaydedilemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: ['pool'] })
    toast.success(accept ? 'Onaylandı; bilgileriniz karşı ofise açıldı' : 'İstek reddedildi')
  }

  return (
    <li className="flex flex-col gap-2 rounded-xl border bg-card p-4">
      <div className="flex items-start justify-between gap-2">
        <div className="flex flex-col">
          <span className="font-medium">
            {r.requesterOffice}, {r.requesterName}
          </span>
          <span className="text-sm text-muted-foreground">
            {r.subjectTitle}, {formatDateTime(r.createdAt)}
          </span>
        </div>
        <RequestStatus status={r.status} />
      </div>
      {r.message && <p className="text-sm">“{r.message}”</p>}
      <a href={`mailto:${r.requesterEmail}`} className="inline-flex items-center gap-1 self-start text-sm text-primary hover:underline">
        <MailIcon className="size-4" aria-hidden="true" />
        {r.requesterEmail}
      </a>
      {r.status === 'PENDING' && (
        <>
          <Textarea
            rows={2}
            maxLength={1000}
            placeholder="Not (isteğe bağlı): ne zaman aranabilirsiniz?"
            aria-label="Yanıt notu"
            value={note}
            onChange={(e) => setNote(e.target.value)}
          />
          <div className="flex gap-2">
            <Button size="sm" onClick={() => void answer(true)} disabled={busy}>
              <CheckIcon data-icon="inline-start" />
              Onayla, bilgilerimi paylaş
            </Button>
            <Button size="sm" variant="outline" onClick={() => void answer(false)} disabled={busy}>
              <XIcon data-icon="inline-start" />
              Reddet
            </Button>
          </div>
        </>
      )}
      {r.status !== 'PENDING' && r.respondedAt && (
        <span className="flex items-center gap-1 text-sm text-muted-foreground">
          <InboxIcon className="size-4" aria-hidden="true" />
          {formatDateTime(r.respondedAt)} yanıtlandı
        </span>
      )}
    </li>
  )
}
