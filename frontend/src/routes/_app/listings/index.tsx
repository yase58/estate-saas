import { useEffect, useState } from 'react'
import { Link, createFileRoute, useNavigate } from '@tanstack/react-router'
import { useInfiniteQuery } from '@tanstack/react-query'
import { HomeIcon, PlusIcon, SearchIcon, XIcon } from 'lucide-react'
import { z } from 'zod'
import { Page } from '@/components/page'
import { PortfolioTabs } from '@/components/portfolio-tabs'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput } from '@/components/ui/input-group'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { Spinner } from '@/components/ui/spinner'
import { imageSrc } from '@/features/gallery/image-src'
import { listingListQuery, type ListingSearch } from '@/features/listings/api'
import {
  LISTING_STATUSES,
  PROPERTY_TYPES,
  dealTypeLabel,
  formatArea,
  formatListingLocation,
  formatPrice,
  listingStatusLabel,
  propertyTypeLabel,
  type Listing,
} from '@/features/listings/format'

const searchSchema = z.object({
  q: z.string().optional().catch(undefined),
  dealType: z.enum(['SALE', 'RENT']).optional().catch(undefined),
  propertyType: z.enum(['APARTMENT', 'VILLA', 'DETACHED', 'LAND', 'COMMERCIAL']).optional().catch(undefined),
  status: z.enum(['ACTIVE', 'PASSIVE', 'CLOSED']).optional().catch(undefined),
  mine: z.boolean().optional().catch(undefined),
})

export const Route = createFileRoute('/_app/listings/')({
  validateSearch: (search): ListingSearch => searchSchema.parse(search),
  component: ListingsPage,
})

const ALL = 'all'

function ListingsPage() {
  const search = Route.useSearch()
  const navigate = useNavigate({ from: Route.fullPath })
  const [query, setQuery] = useState(search.q ?? '')
  const list = useInfiniteQuery(listingListQuery(search))
  const listings = list.data?.pages.flatMap((p) => p.items) ?? []
  const total = list.data?.pages[0]?.total ?? 0
  const set = (patch: Partial<ListingSearch>) =>
    void navigate({ search: (prev) => ({ ...prev, ...patch }), replace: true })

  useEffect(() => {
    const handle = setTimeout(() => {
      if ((search.q ?? '') !== query.trim()) set({ q: query.trim() || undefined })
    }, 300)
    return () => clearTimeout(handle)
  })

  return (
    <Page
      title="İlanlar"
      action={
        <Button asChild>
          <Link to="/listings/new">
            <PlusIcon data-icon="inline-start" />
            Yeni ilan
          </Link>
        </Button>
      }
    >
      <PortfolioTabs />
      <div className="flex flex-col gap-3">
        <InputGroup className="h-11">
          <InputGroupAddon>
            <SearchIcon />
          </InputGroupAddon>
          <InputGroupInput
            type="search"
            placeholder="Başlık, mahalle ya da adres"
            aria-label="İlan ara"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
          {query && (
            <InputGroupAddon align="inline-end">
              <InputGroupButton size="icon-xs" aria-label="Aramayı temizle" onClick={() => setQuery('')}>
                <XIcon />
              </InputGroupButton>
            </InputGroupAddon>
          )}
        </InputGroup>
        <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
          <FilterSelect
            label="İlan türü"
            value={search.dealType}
            options={[
              ['SALE', dealTypeLabel.SALE],
              ['RENT', dealTypeLabel.RENT],
            ]}
            allLabel="Satılık ve kiralık"
            onChange={(v) => set({ dealType: v as ListingSearch['dealType'] })}
          />
          <FilterSelect
            label="Emlak tipi"
            value={search.propertyType}
            options={PROPERTY_TYPES.map((t) => [t, propertyTypeLabel[t]])}
            allLabel="Tüm tipler"
            onChange={(v) => set({ propertyType: v as ListingSearch['propertyType'] })}
          />
          <FilterSelect
            label="Durum"
            value={search.status}
            options={LISTING_STATUSES.map((s) => [s, listingStatusLabel[s]])}
            allLabel="Tüm durumlar"
            onChange={(v) => set({ status: v as ListingSearch['status'] })}
          />
          <FilterSelect
            label="Sorumlu"
            value={search.mine ? 'mine' : undefined}
            options={[['mine', 'Benim ilanlarım']]}
            allLabel="Ofisin ilanları"
            onChange={(v) => set({ mine: v === 'mine' || undefined })}
          />
        </div>
      </div>

      {list.isPending ? (
        <div className="flex flex-col gap-2">
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
        </div>
      ) : listings.length === 0 ? (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <HomeIcon />
            </EmptyMedia>
            <EmptyTitle>İlan yok</EmptyTitle>
            <EmptyDescription>Portföyünüzdeki daire, arsa ve işyerlerini ekleyin; talepler bunlarla eşleşir.</EmptyDescription>
          </EmptyHeader>
          <EmptyContent>
            <Button asChild>
              <Link to="/listings/new">
                <PlusIcon data-icon="inline-start" />
                Yeni ilan
              </Link>
            </Button>
          </EmptyContent>
        </Empty>
      ) : (
        <div className="flex flex-col gap-3">
          <p className="text-sm text-muted-foreground">{total} ilan</p>
          <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
            {listings.map((l) => (
              <ListingRow key={l.id} listing={l} />
            ))}
          </ul>
          {list.hasNextPage && (
            <Button variant="outline" onClick={() => void list.fetchNextPage()} disabled={list.isFetchingNextPage}>
              {list.isFetchingNextPage && <Spinner data-icon="inline-start" />}
              Daha fazla göster
            </Button>
          )}
        </div>
      )}
    </Page>
  )
}

function FilterSelect({
  label,
  value,
  options,
  allLabel,
  onChange,
}: {
  label: string
  value: string | undefined
  options: (readonly [string, string])[]
  allLabel: string
  onChange: (v: string | undefined) => void
}) {
  return (
    <Select value={value ?? ALL} onValueChange={(v) => onChange(v === ALL ? undefined : v)}>
      <SelectTrigger className="w-full" aria-label={label}>
        <SelectValue />
      </SelectTrigger>
      <SelectContent>
        <SelectGroup>
          <SelectItem value={ALL}>{allLabel}</SelectItem>
          {options.map(([v, l]) => (
            <SelectItem key={v} value={v}>
              {l}
            </SelectItem>
          ))}
        </SelectGroup>
      </SelectContent>
    </Select>
  )
}

function ListingRow({ listing: l }: { listing: Listing }) {
  const cover = l.images[0]
  const facts = [l.roomType, formatArea(l.areaGross, null)].filter(Boolean).join(', ')
  return (
    <li>
      <Link
        to="/listings/$listingId"
        params={{ listingId: l.id }}
        className="flex gap-3 p-3 hover:bg-accent/50 focus-visible:bg-accent/50 focus-visible:outline-none"
      >
        <div className="size-20 shrink-0 overflow-hidden rounded-lg bg-muted">
          {cover ? (
            <img src={imageSrc(cover)} alt="" loading="lazy" className="size-full object-cover" />
          ) : (
            <div className="flex size-full items-center justify-center text-muted-foreground">
              <HomeIcon className="size-6" aria-hidden="true" />
            </div>
          )}
        </div>
        <div className="flex min-w-0 flex-1 flex-col gap-0.5">
          <div className="flex items-center gap-1.5">
            <Badge variant={l.dealType === 'RENT' ? 'outline' : 'secondary'}>{dealTypeLabel[l.dealType]}</Badge>
            {l.status !== 'ACTIVE' && <Badge variant="outline">{listingStatusLabel[l.status]}</Badge>}
          </div>
          <span className="truncate font-medium">{l.title}</span>
          <span className="truncate text-sm text-muted-foreground">
            {[formatListingLocation(l), facts].filter(Boolean).join(' · ') || propertyTypeLabel[l.propertyType]}
          </span>
          <span className="text-sm font-semibold tabular-nums">{formatPrice(l)}</span>
        </div>
      </Link>
    </li>
  )
}
