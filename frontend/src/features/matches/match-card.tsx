import { Link } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { CheckIcon, HomeIcon, MessageCircleIcon, PhoneIcon, XIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { formatPhone, formatTRY } from '@/features/customers/format'
import { HeatScore } from '@/features/customers/temperature'
import type { Match, MatchStatus } from './api'

const statusLabel: Record<MatchStatus, string> = { NEW: 'Yeni', CONTACTED: 'Görüşüldü', DISMISSED: 'İlgilenmiyor' }

function heat(score: number) {
  return score >= 75 ? 'HOT' : score >= 60 ? 'WARM' : 'COLD'
}

function waText(m: Match) {
  const first = m.customerName.split(' ')[0]
  return [
    `Merhaba ${first}, aradığınıza uygun bir ilan buldum:`,
    m.listingTitle,
    m.listingSummary,
    m.listingPrice != null ? formatTRY(m.listingPrice) : null,
    'Görmek isterseniz hemen randevu ayarlayabilirim.',
  ]
    .filter(Boolean)
    .join('\n')
}

/**
 * One match: the listing, the customer, why they fit and the next step. The suggested action is the primary
 * button (call for strong matches, send the listing otherwise).
 */
export function MatchCard({ match: m, showCustomer = true, showListing = true }: { match: Match; showCustomer?: boolean; showListing?: boolean }) {
  const queryClient = useQueryClient()

  async function setStatus(status: MatchStatus) {
    const { data, error } = await api.PUT('/matches/{id}/status', { params: { path: { id: m.id } }, body: { status } })
    if (!data) {
      toast.error(problemMessage(error, 'Kaydedilemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: ['matches'] })
    toast.success(status === 'CONTACTED' ? 'Görüşüldü olarak işaretlendi' : status === 'DISMISSED' ? 'Eşleşme gizlendi' : 'Yeni olarak işaretlendi')
  }

  const call = m.customerPhone && (
    <Button asChild variant={m.suggestedAction === 'CALL' ? 'default' : 'outline'} size="sm">
      <a href={`tel:${m.customerPhone}`}>
        <PhoneIcon data-icon="inline-start" />
        Ara
      </a>
    </Button>
  )
  const send = m.customerPhone && (
    <Button asChild variant={m.suggestedAction === 'SEND_LISTING' ? 'default' : 'outline'} size="sm">
      <a href={`https://wa.me/${m.customerPhone.replace(/^\+/, '')}?text=${encodeURIComponent(waText(m))}`} target="_blank" rel="noreferrer">
        <MessageCircleIcon data-icon="inline-start" />
        İlanı gönder
      </a>
    </Button>
  )

  return (
    <li className="flex flex-col gap-3 rounded-xl border bg-card p-4">
      <div className="flex gap-3">
        {showListing && (
          <Link to="/listings/$listingId" params={{ listingId: m.listingId }} className="size-16 shrink-0 overflow-hidden rounded-lg bg-muted">
            {m.listingCoverUrl ? (
              <img src={`/api${m.listingCoverUrl}`} alt="" loading="lazy" className="size-full object-cover" />
            ) : (
              <span className="flex size-full items-center justify-center text-muted-foreground">
                <HomeIcon className="size-6" aria-hidden="true" />
              </span>
            )}
          </Link>
        )}
        <div className="flex min-w-0 flex-1 flex-col gap-0.5">
          {showCustomer && (
            <Link to="/customers/$customerId" params={{ customerId: m.customerId }} className="truncate font-semibold hover:underline">
              {m.customerName}
            </Link>
          )}
          {showListing && (
            <Link to="/listings/$listingId" params={{ listingId: m.listingId }} className="truncate text-sm hover:underline">
              {m.listingTitle}
            </Link>
          )}
          <span className="truncate text-sm text-muted-foreground">
            {[m.listingSummary, m.listingPrice != null ? formatTRY(m.listingPrice) : null].filter(Boolean).join(', ')}
          </span>
        </div>
        <HeatScore score={m.score} temperature={heat(m.score)} />
      </div>
      <ul className="flex flex-wrap gap-1.5" aria-label="Neden eşleşti">
        {m.reasons.map((r) => (
          <li key={r}>
            <Badge variant="secondary">{r}</Badge>
          </li>
        ))}
      </ul>
      <div className="flex flex-wrap items-center gap-2">
        {m.status !== 'NEW' && <Badge variant="outline">{statusLabel[m.status]}</Badge>}
        {m.suggestedAction === 'SEND_LISTING' ? (
          <>
            {send}
            {call}
          </>
        ) : (
          <>
            {call}
            {send}
          </>
        )}
        {!m.customerPhone && <span className="text-sm text-muted-foreground">Müşterinin telefonu yok</span>}
        <span className="ml-auto flex gap-1">
          {m.status !== 'CONTACTED' && (
            <Button variant="ghost" size="sm" onClick={() => void setStatus('CONTACTED')}>
              <CheckIcon data-icon="inline-start" />
              Görüşüldü
            </Button>
          )}
          {m.status !== 'DISMISSED' ? (
            <Button variant="ghost" size="icon-sm" aria-label="İlgilenmiyor, gizle" onClick={() => void setStatus('DISMISSED')}>
              <XIcon />
            </Button>
          ) : (
            <Button variant="ghost" size="sm" onClick={() => void setStatus('NEW')}>
              Geri al
            </Button>
          )}
        </span>
      </div>
      {showCustomer && m.agentName && <p className="sr-only">Danışman: {m.agentName}</p>}
      {m.customerPhone && <p className="sr-only">Telefon: {formatPhone(m.customerPhone)}</p>}
    </li>
  )
}
