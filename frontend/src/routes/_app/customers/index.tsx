import { useEffect, useState } from 'react'
import { Link, createFileRoute, useNavigate } from '@tanstack/react-router'
import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { ContactIcon, PlusIcon, SearchIcon, UploadIcon, XIcon } from 'lucide-react'
import { z } from 'zod'
import { cn } from '@/lib/utils'
import { Page } from '@/components/page'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput } from '@/components/ui/input-group'
import {
  Select,
  SelectContent,
  SelectGroup,
  SelectItem,
  SelectLabel,
  SelectSeparator,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import { CATEGORIES, categoryLabel, type ProjectCategory } from '@/features/projects/format'
import { Skeleton } from '@/components/ui/skeleton'
import { Spinner } from '@/components/ui/spinner'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { customerListQuery, tagsQuery, type CustomerSearch } from '@/features/customers/api'
import {
  TEMPERATURES,
  formatPhone,
  temperatureBg,
  temperatureLabel,
  type Customer,
} from '@/features/customers/format'
import { HeatScore } from '@/features/customers/temperature'
import { isOfficeAdmin, useMe } from '@/features/auth/session'

const temperatureSchema = z.enum(['COLD', 'WARM', 'HOT', 'POSITIVE', 'PASSIVE'])

const searchSchema = z.object({
  q: z.string().optional().catch(undefined),
  temperature: z.array(temperatureSchema).optional().catch(undefined),
  tag: z.string().optional().catch(undefined),
  projectCategory: z.enum(['RESIDENTIAL', 'COMMERCIAL', 'MIXED', 'VILLA', 'LAND']).optional().catch(undefined),
  minScore: z.number().int().min(0).max(100).optional().catch(undefined),
})

export const Route = createFileRoute('/_app/customers/')({
  validateSearch: (search): CustomerSearch => searchSchema.parse(search),
  component: CustomersPage,
})

const SCORE_OPTIONS = [
  { value: 'all', label: 'Tüm puanlar' },
  { value: '70', label: '70 ve üzeri' },
  { value: '40', label: '40 ve üzeri' },
]

function CustomersPage() {
  const search = Route.useSearch()
  const navigate = useNavigate({ from: Route.fullPath })
  const [query, setQuery] = useState(search.q ?? '')
  const { data: tags = [] } = useQuery(tagsQuery)
  const list = useInfiniteQuery(customerListQuery(search))
  const customers = list.data?.pages.flatMap((p) => p.items) ?? []
  const total = list.data?.pages[0]?.total ?? 0
  const filtered = !!(search.q || search.temperature?.length || search.tag || search.projectCategory || search.minScore != null)

  // debounce typing into the URL, so the search survives back/forward and reloads
  useEffect(() => {
    const handle = setTimeout(() => {
      if ((search.q ?? '') !== query.trim()) {
        void navigate({ search: (prev) => ({ ...prev, q: query.trim() || undefined }), replace: true })
      }
    }, 300)
    return () => clearTimeout(handle)
  }, [query, search.q, navigate])

  return (
    <Page
      title="Müşteriler"
      action={
        <div className="flex gap-2">
          <Button asChild variant="outline">
            <Link to="/customers/import">
              <UploadIcon data-icon="inline-start" />
              İçe aktar
            </Link>
          </Button>
          <Button asChild className="max-md:hidden">
            <Link to="/customers/new">
              <PlusIcon data-icon="inline-start" />
              Yeni müşteri
            </Link>
          </Button>
        </div>
      }
    >
      <div className="flex flex-col gap-3">
        <InputGroup className="h-11">
          <InputGroupAddon>
            <SearchIcon />
          </InputGroupAddon>
          <InputGroupInput
            type="search"
            inputMode="search"
            placeholder="İsim ya da telefon"
            aria-label="Müşteri ara"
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

        <div className="-mx-4 overflow-x-auto px-4 md:mx-0 md:px-0">
          <ToggleGroup
            type="multiple"
            variant="outline"
            size="sm"
            value={search.temperature ?? []}
            onValueChange={(v) =>
              void navigate({
                search: (prev) => ({ ...prev, temperature: v.length ? (v as CustomerSearch['temperature']) : undefined }),
                replace: true,
              })
            }
            className="w-max"
            aria-label="Duruma göre süz"
          >
            {TEMPERATURES.map((t) => (
              <ToggleGroupItem key={t} value={t} className="gap-1.5">
                <span className={cn('size-2 rounded-full', temperatureBg[t])} aria-hidden="true" />
                {temperatureLabel[t]}
              </ToggleGroupItem>
            ))}
          </ToggleGroup>
        </div>

        <div className="grid grid-cols-2 gap-2">
          <Select
            value={search.tag ? `tag:${search.tag}` : search.projectCategory ? `cat:${search.projectCategory}` : 'all'}
            onValueChange={(v) =>
              void navigate({
                search: (prev) => ({
                  ...prev,
                  tag: v.startsWith('tag:') ? v.slice(4) : undefined,
                  projectCategory: v.startsWith('cat:') ? (v.slice(4) as ProjectCategory) : undefined,
                }),
                replace: true,
              })
            }
          >
            <SelectTrigger className="w-full" aria-label="Projeye göre süz">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectGroup>
                <SelectItem value="all">Tüm projeler</SelectItem>
              </SelectGroup>
              <SelectSeparator />
              <SelectGroup>
                <SelectLabel>Proje kategorisi</SelectLabel>
                {CATEGORIES.map((c) => (
                  <SelectItem key={c} value={`cat:${c}`}>
                    {categoryLabel[c]} projeleri
                  </SelectItem>
                ))}
              </SelectGroup>
              {tags.length > 0 && <SelectSeparator />}
              <SelectGroup>
                {tags.length > 0 && <SelectLabel>Etiket</SelectLabel>}
                {tags.map((t) => (
                  <SelectItem key={t} value={`tag:${t}`}>
                    {t}
                  </SelectItem>
                ))}
              </SelectGroup>
            </SelectContent>
          </Select>
          <Select
            value={search.minScore != null ? String(search.minScore) : 'all'}
            onValueChange={(v) =>
              void navigate({
                search: (prev) => ({ ...prev, minScore: v === 'all' ? undefined : Number(v) }),
                replace: true,
              })
            }
          >
            <SelectTrigger className="w-full" aria-label="Puana göre süz">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectGroup>
                {SCORE_OPTIONS.map((o) => (
                  <SelectItem key={o.value} value={o.value}>
                    {o.label}
                  </SelectItem>
                ))}
              </SelectGroup>
            </SelectContent>
          </Select>
        </div>
      </div>

      {list.isPending ? (
        <div className="flex flex-col gap-2">
          <Skeleton className="h-16" />
          <Skeleton className="h-16" />
          <Skeleton className="h-16" />
        </div>
      ) : customers.length === 0 ? (
        filtered ? (
          <Empty>
            <EmptyHeader>
              <EmptyTitle>Eşleşen müşteri yok</EmptyTitle>
              <EmptyDescription>Aramayı ya da süzgeçleri değiştirin.</EmptyDescription>
            </EmptyHeader>
            <EmptyContent>
              <Button
                variant="outline"
                onClick={() => {
                  setQuery('')
                  void navigate({ search: {}, replace: true })
                }}
              >
                Süzgeçleri temizle
              </Button>
            </EmptyContent>
          </Empty>
        ) : (
          <Empty>
            <EmptyHeader>
              <EmptyMedia variant="icon">
                <ContactIcon />
              </EmptyMedia>
              <EmptyTitle>Henüz müşteri yok</EmptyTitle>
              <EmptyDescription>İlk müşterinizi ekleyin; görüşme notlarını kartına yazabilirsiniz.</EmptyDescription>
            </EmptyHeader>
            <EmptyContent>
              <Button asChild>
                <Link to="/customers/new">
                  <PlusIcon data-icon="inline-start" />
                  Yeni müşteri
                </Link>
              </Button>
            </EmptyContent>
          </Empty>
        )
      ) : (
        <div className="flex flex-col gap-3">
          <p className="text-sm text-muted-foreground">{total} müşteri</p>
          <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
            {customers.map((c) => (
              <CustomerRow key={c.id} customer={c} />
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

      {/* phone: floating add button above the tab bar */}
      <Button
        asChild
        size="icon-lg"
        className="fixed right-4 bottom-[calc(5rem+env(safe-area-inset-bottom))] size-14 rounded-full shadow-lg md:hidden"
      >
        <Link to="/customers/new" aria-label="Yeni müşteri">
          <PlusIcon />
        </Link>
      </Button>
    </Page>
  )
}

function CustomerRow({ customer: c }: { customer: Customer }) {
  const me = useMe()
  const showOwner = isOfficeAdmin(me.role) && c.ownerUserId !== me.id && c.ownerName
  return (
    <li>
      <Link
        to="/customers/$customerId"
        params={{ customerId: c.id }}
        className="relative flex items-center gap-3 py-3 pr-4 pl-5 hover:bg-accent/50 focus-visible:bg-accent/50 focus-visible:outline-none"
      >
        <span className={cn('absolute inset-y-0 left-0 w-1.5', temperatureBg[c.temperature])} aria-hidden="true" />
        <span className="flex min-w-0 flex-1 flex-col gap-0.5">
          <span className="truncate font-medium">{c.fullName}</span>
          <span className="truncate text-sm text-muted-foreground">
            {[formatPhone(c.phone), showOwner ? c.ownerName : null].filter(Boolean).join(', ') ||
              temperatureLabel[c.temperature]}
          </span>
          {c.tags.length > 0 && (
            <span className="flex flex-wrap gap-1 pt-1">
              {c.tags.slice(0, 3).map((t) => (
                <Badge key={t} variant="secondary">
                  {t}
                </Badge>
              ))}
              {c.tags.length > 3 && <Badge variant="outline">+{c.tags.length - 3}</Badge>}
            </span>
          )}
        </span>
        <HeatScore score={c.score} temperature={c.temperature} />
      </Link>
    </li>
  )
}
