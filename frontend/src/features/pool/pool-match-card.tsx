import { Link } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { CheckIcon, XIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { formatTRY } from '@/features/customers/format'
import { HeatScore } from '@/features/customers/temperature'
import type { PoolMatch } from './api'
import { HolderBlock } from './holder'
import { listingFacts } from './format'

/** An own inquiry matching another office's pooled listing. */
export function PoolMatchCard({ match: m, showCustomer = true }: { match: PoolMatch; showCustomer?: boolean }) {
  const queryClient = useQueryClient()

  async function setStatus(status: PoolMatch['status']) {
    const { data, error } = await api.PUT('/pool/matches/{id}/status', { params: { path: { id: m.id } }, body: { status } })
    if (!data) {
      toast.error(problemMessage(error, 'Kaydedilemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: ['pool', 'matches'] })
  }

  return (
    <li className="flex flex-col gap-3 rounded-xl border bg-card p-4">
      <div className="flex gap-3">
        <div className="flex min-w-0 flex-1 flex-col gap-0.5">
          {showCustomer && (
            <Link to="/customers/$customerId" params={{ customerId: m.customerId }} className="truncate font-semibold hover:underline">
              {m.customerName}
            </Link>
          )}
          <span className="truncate text-sm">{m.listing.title}</span>
          <span className="truncate text-sm text-muted-foreground">
            {[listingFacts(m.listing), m.listing.price != null ? formatTRY(m.listing.price) : null].filter(Boolean).join(', ')}
          </span>
        </div>
        <HeatScore score={m.score} temperature={m.score >= 75 ? 'HOT' : m.score >= 60 ? 'WARM' : 'COLD'} />
      </div>
      <ul className="flex flex-wrap gap-1.5" aria-label="Neden eşleşti">
        {m.reasons.map((r) => (
          <li key={r}>
            <Badge variant="secondary">{r}</Badge>
          </li>
        ))}
      </ul>
      <HolderBlock record={m.listing} kind="LISTING" title={m.listing.title} />
      <div className="flex items-center justify-end gap-1">
        {m.status === 'CONTACTED' && <Badge variant="outline" className="mr-auto">Görüşüldü</Badge>}
        {m.status !== 'CONTACTED' && (
          <Button variant="ghost" size="sm" onClick={() => void setStatus('CONTACTED')}>
            <CheckIcon data-icon="inline-start" />
            Görüşüldü
          </Button>
        )}
        <Button variant="ghost" size="icon-sm" aria-label="İlgilenmiyor, gizle" onClick={() => void setStatus('DISMISSED')}>
          <XIcon />
        </Button>
      </div>
    </li>
  )
}
