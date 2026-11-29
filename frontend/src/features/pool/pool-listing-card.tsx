import { formatTRY } from '@/features/customers/format'
import type { PoolListing } from './api'
import { listingFacts } from './format'
import { HolderBlock } from './holder'

/** Another office's pooled listing. */
export function PoolListingCard({ listing: l }: { listing: PoolListing }) {
  return (
    <li className="flex flex-col gap-2 rounded-xl border bg-card p-4">
      <div className="flex items-start justify-between gap-3">
        <div className="flex min-w-0 flex-col gap-0.5">
          <span className="font-semibold">{l.title}</span>
          <span className="text-sm text-muted-foreground">{listingFacts(l)}</span>
        </div>
        {l.price != null && <span className="shrink-0 font-semibold tabular-nums">{formatTRY(l.price)}</span>}
      </div>
      <HolderBlock record={l} kind="LISTING" title={l.title} />
    </li>
  )
}
