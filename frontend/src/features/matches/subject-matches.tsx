import { useQuery } from '@tanstack/react-query'
import { matchListQuery } from './api'
import { MatchCard } from './match-card'

/** Matches of one inquiry or listing, on its page. */
export function SubjectMatches({ inquiryId, listingId }: { inquiryId?: string; listingId?: string }) {
  const { data: matches = [], isPending } = useQuery(matchListQuery({ inquiryId, listingId }))
  if (isPending) return null
  return (
    <section className="flex flex-col gap-3">
      <h2 className="text-lg font-semibold">
        {inquiryId ? 'Uygun ilanlar' : 'İlgilenebilecek müşteriler'}
        {matches.length > 0 && <span className="text-muted-foreground"> {matches.length}</span>}
      </h2>
      {matches.length === 0 ? (
        <p className="text-sm text-muted-foreground">
          {inquiryId
            ? 'Şu an bu talebe uyan aktif ilan yok. Yeni ilan eklendiğinde burada görünür.'
            : 'Şu an bu ilana uyan açık talep yok (ya da talepler başka danışmanların müşterilerinde).'}
        </p>
      ) : (
        <ul className="flex flex-col gap-3">
          {matches.map((m) => (
            <MatchCard key={m.id} match={m} showCustomer={!inquiryId} showListing={!listingId} />
          ))}
        </ul>
      )}
    </section>
  )
}
