import { useState } from 'react'
import { createFileRoute, redirect } from '@tanstack/react-router'
import { useInfiniteQuery } from '@tanstack/react-query'
import { ScrollTextIcon } from 'lucide-react'
import { api } from '@/api/client'
import { Page } from '@/components/page'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { isOfficeAdmin } from '@/features/auth/session'
import { formatDateTime } from '@/features/customers/format'
import { auditLabel, type AuditEvent } from '@/features/reports/api'

export const Route = createFileRoute('/_app/audit')({
  beforeLoad: ({ context }) => {
    if (!isOfficeAdmin(context.me.role)) throw redirect({ to: '/customers' })
  },
  component: AuditPage,
})

const ALL = 'all'

/** Who exported, deleted, merged or shared what, and what the platform operator did here (#19). */
function AuditPage() {
  const [action, setAction] = useState<AuditEvent['action'] | undefined>()
  const query = useInfiniteQuery({
    queryKey: ['audit', action ?? ALL],
    initialPageParam: undefined as string | undefined,
    queryFn: async ({ pageParam }) => {
      const { data } = await api.GET('/audit', { params: { query: { action, before: pageParam } } })
      if (!data) throw new Error('Kayıtlar yüklenemedi')
      return data
    },
    getNextPageParam: (last) => (last.length === 200 ? last.at(-1)?.createdAt : undefined),
  })
  const events = query.data?.pages.flat() ?? []

  return (
    <Page
      title="Erişim kayıtları"
      action={
        <Select value={action ?? ALL} onValueChange={(v) => setAction(v === ALL ? undefined : (v as AuditEvent['action']))}>
          <SelectTrigger className="w-48" aria-label="İşleme göre süz">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectGroup>
              <SelectItem value={ALL}>Tüm işlemler</SelectItem>
              {Object.entries(auditLabel).map(([key, label]) => (
                <SelectItem key={key} value={key}>
                  {label}
                </SelectItem>
              ))}
            </SelectGroup>
          </SelectContent>
        </Select>
      }
    >
      <p className="-mt-3 text-muted-foreground">Kayıtlar değiştirilemez ve silinemez.</p>
      {query.isPending ? (
        <Skeleton className="h-48" />
      ) : !events.length ? (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <ScrollTextIcon />
            </EmptyMedia>
            <EmptyTitle>Kayıt yok</EmptyTitle>
            <EmptyDescription>Dışa aktarma, silme, birleştirme ve paylaşım gibi işlemler burada listelenir.</EmptyDescription>
          </EmptyHeader>
        </Empty>
      ) : (
        <ol className="flex flex-col divide-y rounded-xl border bg-card">
          {events.map((e) => (
            <li key={e.id} className="flex flex-col gap-1 px-4 py-3">
              <div className="flex flex-wrap items-center gap-2">
                <Badge variant={e.actorLabel === 'Platform yöneticisi' ? 'default' : 'secondary'}>{auditLabel[e.action]}</Badge>
                <span className="text-sm text-muted-foreground">{formatDateTime(e.createdAt)}</span>
              </div>
              <span className="text-sm">{e.actorLabel}</span>
              {e.detail && <span className="text-sm text-muted-foreground">{e.detail}</span>}
            </li>
          ))}
        </ol>
      )}
      {query.hasNextPage && (
        <Button variant="outline" className="self-center" onClick={() => void query.fetchNextPage()} disabled={query.isFetchingNextPage}>
          Daha eski kayıtlar
        </Button>
      )}
    </Page>
  )
}
