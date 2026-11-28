import { createFileRoute } from '@tanstack/react-router'
import { queryOptions, useQuery } from '@tanstack/react-query'
import { ContactIcon } from 'lucide-react'
import { api } from '@/api/client'
import { Page } from '@/components/page'
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Skeleton } from '@/components/ui/skeleton'

const customersQuery = queryOptions({
  queryKey: ['customers'],
  queryFn: async () => {
    const { data } = await api.GET('/customers')
    if (!data) throw new Error('Müşteriler yüklenemedi')
    return data
  },
})

export const Route = createFileRoute('/_app/customers')({
  component: CustomersPage,
})

// Placeholder list; the full customer screens (forms, search, detail card) come with issue #3.
function CustomersPage() {
  const { data, isPending } = useQuery(customersQuery)

  return (
    <Page title="Müşteriler">
      {isPending ? (
        <div className="flex flex-col gap-2">
          <Skeleton className="h-14" />
          <Skeleton className="h-14" />
        </div>
      ) : data && data.length > 0 ? (
        <ul className="flex flex-col divide-y rounded-xl border bg-card">
          {data.map((c) => (
            <li key={c.id} className="flex flex-col px-4 py-3">
              <span className="font-medium">{c.fullName}</span>
              {c.phone && <span className="text-sm text-muted-foreground">{c.phone}</span>}
            </li>
          ))}
        </ul>
      ) : (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <ContactIcon />
            </EmptyMedia>
            <EmptyTitle>Henüz müşteri yok</EmptyTitle>
            <EmptyDescription>Müşteri ekleme ekranı yakında burada olacak.</EmptyDescription>
          </EmptyHeader>
        </Empty>
      )}
    </Page>
  )
}
