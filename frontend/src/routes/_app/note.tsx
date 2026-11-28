import { useState } from 'react'
import { Link, createFileRoute, useNavigate } from '@tanstack/react-router'
import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { ArrowRightLeftIcon, SearchIcon, UserPlusIcon } from 'lucide-react'
import { z } from 'zod'
import { cn } from '@/lib/utils'
import { Page } from '@/components/page'
import { Button } from '@/components/ui/button'
import { InputGroup, InputGroupAddon, InputGroupInput } from '@/components/ui/input-group'
import { Skeleton } from '@/components/ui/skeleton'
import { customerListQuery, customerQuery } from '@/features/customers/api'
import { formatPhone, temperatureBg } from '@/features/customers/format'
import { History } from '@/features/customers/history'
import { StatusQuickEdit } from '@/features/customers/status-quick-edit'
import { HeatScore, TemperatureLabel } from '@/features/customers/temperature'
import { FollowUpForm } from '@/features/tasks/follow-up-form'

export const Route = createFileRoute('/_app/note')({
  validateSearch: z.object({ customer: z.string().uuid().optional().catch(undefined) }),
  component: QuickNotePage,
})

/** Quick note (#4): find or create the customer, then speak or type. Built for one hand, between calls. */
function QuickNotePage() {
  const { customer } = Route.useSearch()
  return <Page title="Hızlı not">{customer ? <NoteFor customerId={customer} /> : <PickCustomer />}</Page>
}

function PickCustomer() {
  const navigate = useNavigate({ from: Route.fullPath })
  const [query, setQuery] = useState('')
  const q = query.trim()
  const results = useInfiniteQuery(customerListQuery({ q: q.length >= 2 ? q : undefined }))
  const customers = results.data?.pages[0]?.items.slice(0, 8) ?? []

  return (
    <div className="flex flex-col gap-4">
      <InputGroup className="h-12">
        <InputGroupAddon>
          <SearchIcon />
        </InputGroupAddon>
        <InputGroupInput
          autoFocus
          type="search"
          placeholder="Müşteri adı ya da telefonu"
          aria-label="Müşteri ara"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
        />
      </InputGroup>
      <p className="text-sm text-muted-foreground">{q.length >= 2 ? 'Eşleşen müşteriler' : 'Son güncellenenler'}</p>
      {results.isPending ? (
        <Skeleton className="h-40" />
      ) : (
        <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
          {customers.map((c) => (
            <li key={c.id}>
              <button
                type="button"
                onClick={() => void navigate({ search: { customer: c.id } })}
                className="relative flex w-full items-center gap-3 py-3 pr-4 pl-5 text-left hover:bg-accent/50 focus-visible:bg-accent/50 focus-visible:outline-none"
              >
                <span className={cn('absolute inset-y-0 left-0 w-1.5', temperatureBg[c.temperature])} aria-hidden="true" />
                <span className="flex min-w-0 flex-1 flex-col">
                  <span className="truncate font-medium">{c.fullName}</span>
                  {c.phone && <span className="text-sm text-muted-foreground">{formatPhone(c.phone)}</span>}
                </span>
              </button>
            </li>
          ))}
          {customers.length === 0 && <li className="px-4 py-3 text-sm text-muted-foreground">Müşteri bulunamadı.</li>}
        </ul>
      )}
      <Button asChild variant="outline" size="lg" className="h-11">
        <Link to="/customers/new" search={{ then: 'note', name: q && !/\d/.test(q) ? q : undefined }}>
          <UserPlusIcon data-icon="inline-start" />
          Yeni müşteri ekle
        </Link>
      </Button>
    </div>
  )
}

function NoteFor({ customerId }: { customerId: string }) {
  const { data: customer, isPending } = useQuery(customerQuery(customerId))
  if (isPending) return <Skeleton className="h-24" />
  if (!customer) {
    return (
      <div className="flex flex-col gap-3">
        <p className="text-muted-foreground">Müşteri bulunamadı.</p>
        <Button asChild variant="outline" className="self-start">
          <Link to="/note">Başka müşteri seç</Link>
        </Button>
      </div>
    )
  }
  return (
    <div className="flex flex-col gap-6">
      <div className="flex items-center gap-3 rounded-xl border bg-card p-4">
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <Link
            to="/customers/$customerId"
            params={{ customerId }}
            className="truncate text-lg font-semibold underline-offset-4 hover:underline"
          >
            {customer.fullName}
          </Link>
          <TemperatureLabel value={customer.temperature} />
        </div>
        <HeatScore score={customer.score} temperature={customer.temperature} />
      </div>
      <Button asChild variant="ghost" size="sm" className="-mt-4 self-start">
        <Link to="/note">
          <ArrowRightLeftIcon data-icon="inline-start" />
          Başka müşteri seç
        </Link>
      </Button>
      <History customerId={customerId} />
      <StatusQuickEdit key={`${customer.temperature}-${customer.score}`} customer={customer} />
      <FollowUpForm customerId={customerId} />
    </div>
  )
}
