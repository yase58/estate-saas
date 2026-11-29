import { Link, createFileRoute } from '@tanstack/react-router'
import { queryOptions, useQuery, useQueryClient } from '@tanstack/react-query'
import { CopyCheckIcon, MergeIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { Button } from '@/components/ui/button'
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Skeleton } from '@/components/ui/skeleton'
import { formatLastContact, formatPhone, type Customer } from '@/features/customers/format'

const duplicatesQuery = queryOptions({
  queryKey: ['customers', 'duplicates'],
  queryFn: async () => {
    const { data } = await api.GET('/customers/duplicates')
    if (!data) throw new Error('Yüklenemedi')
    return data
  },
})

export const Route = createFileRoute('/_app/customers/duplicates')({
  component: DuplicatesPage,
})

function DuplicatesPage() {
  const { data: groups, isPending } = useQuery(duplicatesQuery)
  return (
    <Page title="Aynı numaralı müşteriler">
      <p className="-mt-3 max-w-prose text-muted-foreground">
        Tutulacak kaydı seçin; diğerinin notları, görevleri ve talepleri ona taşınır, açıklaması sonuna eklenir.
      </p>
      {isPending ? (
        <Skeleton className="h-40" />
      ) : !groups?.length ? (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <CopyCheckIcon />
            </EmptyMedia>
            <EmptyTitle>Çift kayıt yok</EmptyTitle>
            <EmptyDescription>Aynı telefon numarasıyla kayıtlı birden fazla müşteri bulunmuyor.</EmptyDescription>
          </EmptyHeader>
        </Empty>
      ) : (
        groups.map((group) => <Group key={group[0].id} group={group} />)
      )}
    </Page>
  )
}

function Group({ group }: { group: Customer[] }) {
  const queryClient = useQueryClient()
  async function keep(target: Customer) {
    for (const other of group.filter((c) => c.id !== target.id)) {
      const { error } = await api.POST('/customers/{id}/merge', {
        params: { path: { id: target.id } },
        body: { duplicateId: other.id },
      })
      if (error) {
        toast.error(problemMessage(error, 'Birleştirilemedi.'))
        return
      }
    }
    await queryClient.invalidateQueries({ queryKey: ['customers'] })
    toast.success(`${target.fullName} kaydında birleştirildi`)
  }
  return (
    <section className="flex flex-col gap-2">
      <h2 className="font-medium tabular-nums">{formatPhone(group[0].phone)}</h2>
      <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
        {group.map((c) => (
          <li key={c.id} className="flex items-center gap-3 px-4 py-3">
            <div className="flex min-w-0 flex-1 flex-col">
              <Link to="/customers/$customerId" params={{ customerId: c.id }} className="truncate font-medium hover:underline">
                {c.fullName}
              </Link>
              <span className="truncate text-sm text-muted-foreground">
                {[c.ownerName, formatLastContact(c.lastContactAt)].filter(Boolean).join(', ')}
              </span>
            </div>
            <Button variant="outline" size="sm" onClick={() => void keep(c)}>
              <MergeIcon data-icon="inline-start" />
              Bunu tut
            </Button>
          </li>
        ))}
      </ul>
    </section>
  )
}
