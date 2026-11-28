import { Link, createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { PlusIcon, SearchCheckIcon } from 'lucide-react'
import { z } from 'zod'
import { Page } from '@/components/page'
import { PortfolioTabs } from '@/components/portfolio-tabs'
import { Button } from '@/components/ui/button'
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Skeleton } from '@/components/ui/skeleton'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { inquiryListQuery } from '@/features/inquiries/api'
import { InquiryRow } from '@/features/inquiries/inquiry-row'

export const Route = createFileRoute('/_app/inquiries/')({
  validateSearch: z.object({ closed: z.boolean().optional().catch(undefined) }),
  component: InquiriesPage,
})

function InquiriesPage() {
  const { closed } = Route.useSearch()
  const navigate = useNavigate({ from: Route.fullPath })
  const { data: inquiries, isPending } = useQuery(inquiryListQuery({ status: closed ? 'CLOSED' : 'OPEN' }))

  return (
    <Page
      title="Talepler"
      action={
        <Button asChild>
          <Link to="/inquiries/new">
            <PlusIcon data-icon="inline-start" />
            Yeni talep
          </Link>
        </Button>
      }
    >
      <PortfolioTabs />
      <ToggleGroup
        type="single"
        variant="outline"
        size="sm"
        value={closed ? 'closed' : 'open'}
        onValueChange={(v) => v && void navigate({ search: { closed: v === 'closed' || undefined }, replace: true })}
        className="self-start"
        aria-label="Duruma göre süz"
      >
        <ToggleGroupItem value="open">Açık</ToggleGroupItem>
        <ToggleGroupItem value="closed">Kapanan</ToggleGroupItem>
      </ToggleGroup>
      {isPending ? (
        <Skeleton className="h-40" />
      ) : !inquiries?.length ? (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <SearchCheckIcon />
            </EmptyMedia>
            <EmptyTitle>{closed ? 'Kapanan talep yok' : 'Açık talep yok'}</EmptyTitle>
            <EmptyDescription>Müşterinin aradığı yeri talep olarak kaydedin; uygun ilanlar eşleşir.</EmptyDescription>
          </EmptyHeader>
          <EmptyContent>
            <Button asChild>
              <Link to="/inquiries/new">
                <PlusIcon data-icon="inline-start" />
                Yeni talep
              </Link>
            </Button>
          </EmptyContent>
        </Empty>
      ) : (
        <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
          {inquiries.map((i) => (
            <InquiryRow key={i.id} inquiry={i} />
          ))}
        </ul>
      )}
    </Page>
  )
}
