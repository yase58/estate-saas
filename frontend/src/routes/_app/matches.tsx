import { useEffect, useState } from 'react'
import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { HandshakeIcon, SearchIcon } from 'lucide-react'
import { z } from 'zod'
import { Page } from '@/components/page'
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { InputGroup, InputGroupAddon, InputGroupInput } from '@/components/ui/input-group'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { isOfficeAdmin, useMe } from '@/features/auth/session'
import { matchListQuery } from '@/features/matches/api'
import { MatchCard } from '@/features/matches/match-card'
import { teamQuery } from '@/features/team/api'
import { poolMatchesQuery } from '@/features/pool/api'
import { PoolMatchCard } from '@/features/pool/pool-match-card'

const searchSchema = z.object({
  q: z.string().optional().catch(undefined),
  status: z.enum(['NEW', 'CONTACTED', 'DISMISSED']).optional().catch(undefined),
  agent: z.string().uuid().optional().catch(undefined),
})

export const Route = createFileRoute('/_app/matches')({
  validateSearch: searchSchema,
  component: MatchesPage,
})

const ALL = 'all'

function MatchesPage() {
  const search = Route.useSearch()
  const navigate = useNavigate({ from: Route.fullPath })
  const me = useMe()
  const admin = isOfficeAdmin(me.role)
  const { data: team = [] } = useQuery({ ...teamQuery, enabled: admin })
  const [query, setQuery] = useState(search.q ?? '')
  const { data: matches, isPending } = useQuery(matchListQuery(search))

  useEffect(() => {
    const handle = setTimeout(() => {
      if ((search.q ?? '') !== query.trim()) {
        void navigate({ search: (prev) => ({ ...prev, q: query.trim() || undefined }), replace: true })
      }
    }, 300)
    return () => clearTimeout(handle)
  }, [query, search.q, navigate])

  return (
    <Page title="Eşleşmeler">
      <p className="-mt-3 text-muted-foreground">Taleplerinize uyan ilanlar, en uygun olan önce.</p>
      <div className="flex flex-col gap-3">
        <InputGroup className="h-11">
          <InputGroupAddon>
            <SearchIcon />
          </InputGroupAddon>
          <InputGroupInput
            type="search"
            placeholder="Müşteri adı ya da ilan başlığı"
            aria-label="Eşleşme ara"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </InputGroup>
        <div className="flex flex-wrap items-center gap-2">
          <ToggleGroup
            type="single"
            variant="outline"
            size="sm"
            value={search.status ?? 'OPEN'}
            onValueChange={(v) =>
              v &&
              void navigate({
                search: (prev) => ({ ...prev, status: v === 'OPEN' ? undefined : (v as typeof search.status) }),
                replace: true,
              })
            }
            aria-label="Duruma göre süz"
          >
            <ToggleGroupItem value="OPEN">Güncel</ToggleGroupItem>
            <ToggleGroupItem value="NEW">Yeni</ToggleGroupItem>
            <ToggleGroupItem value="CONTACTED">Görüşülen</ToggleGroupItem>
            <ToggleGroupItem value="DISMISSED">Gizlenen</ToggleGroupItem>
          </ToggleGroup>
          {admin && team.length > 1 && (
            <Select
              value={search.agent ?? ALL}
              onValueChange={(v) =>
                void navigate({ search: (prev) => ({ ...prev, agent: v === ALL ? undefined : v }), replace: true })
              }
            >
              <SelectTrigger className="w-48" aria-label="Danışmana göre süz">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectGroup>
                  <SelectItem value={ALL}>Tüm danışmanlar</SelectItem>
                  {team.map((u) => (
                    <SelectItem key={u.id} value={u.id}>
                      {u.fullName}
                    </SelectItem>
                  ))}
                </SelectGroup>
              </SelectContent>
            </Select>
          )}
        </div>
      </div>
      {isPending ? (
        <Skeleton className="h-48" />
      ) : !matches?.length ? (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <HandshakeIcon />
            </EmptyMedia>
            <EmptyTitle>Eşleşme yok</EmptyTitle>
            <EmptyDescription>
              Müşterilerin taleplerini ve ofisin ilanlarını girdikçe uygun olanlar burada otomatik eşleşir.
            </EmptyDescription>
          </EmptyHeader>
        </Empty>
      ) : (
        <ul className="flex flex-col gap-3">
          {matches.map((m) => (
            <MatchCard key={m.id} match={m} />
          ))}
        </ul>
      )}
      <PoolMatches />
    </Page>
  )
}

/** Matches with other offices' pooled listings (shared pool). */
function PoolMatches() {
  const { data } = useQuery(poolMatchesQuery())
  if (!data?.length) return null
  return (
    <section className="flex flex-col gap-3" aria-labelledby="pool-matches-title">
      <h2 id="pool-matches-title" className="text-lg font-semibold">
        Diğer ofislerin ilanlarından
      </h2>
      <ul className="flex flex-col gap-3">
        {data.map((m) => (
          <PoolMatchCard key={m.id} match={m} />
        ))}
      </ul>
    </section>
  )
}
