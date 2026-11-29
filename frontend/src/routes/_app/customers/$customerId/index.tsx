import { Link, createFileRoute, notFound } from '@tanstack/react-router'
import { useSuspenseQuery } from '@tanstack/react-query'
import { ArrowLeftIcon, MessageCircleIcon, PencilIcon, PhoneIcon } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Separator } from '@/components/ui/separator'
import { isOfficeAdmin, useMe } from '@/features/auth/session'
import { customerQuery, interactionsQuery } from '@/features/customers/api'
import { DescriptionEditor } from '@/features/customers/description-editor'
import { formatBudget, formatLastContact, formatPhone, whatsappLink } from '@/features/customers/format'
import { History } from '@/features/customers/history'
import { StatusQuickEdit } from '@/features/customers/status-quick-edit'
import { HeatScore, TemperatureLabel } from '@/features/customers/temperature'
import { CustomerInquiries } from '@/features/inquiries/customer-inquiries'
import { CustomerTasks } from '@/features/tasks/customer-tasks'
import { FollowUpForm } from '@/features/tasks/follow-up-form'

export const Route = createFileRoute('/_app/customers/$customerId/')({
  loader: async ({ context, params }) => {
    const customer = await context.queryClient.ensureQueryData(customerQuery(params.customerId))
    if (!customer) throw notFound()
    void context.queryClient.prefetchQuery(interactionsQuery(params.customerId))
  },
  notFoundComponent: () => (
    <div className="mx-auto flex max-w-4xl flex-col gap-2 px-4 py-10 md:px-8">
      <h1 className="text-2xl font-semibold">Müşteri bulunamadı</h1>
      <p className="text-muted-foreground">Silinmiş ya da başka bir danışmana atanmış olabilir.</p>
      <Button asChild variant="outline" className="self-start">
        <Link to="/customers">Müşterilere dön</Link>
      </Button>
    </div>
  ),
  component: CustomerPage,
})

function CustomerPage() {
  const { customerId } = Route.useParams()
  const { data: customer } = useSuspenseQuery(customerQuery(customerId))
  const me = useMe()
  if (!customer) return null
  const c = customer
  const budget = formatBudget(c.budgetMin, c.budgetMax)

  return (
    <div className="mx-auto flex w-full max-w-4xl flex-col gap-6 px-4 py-4 md:px-8 md:py-8">
      <div className="flex items-center justify-between">
        <Button asChild variant="ghost" size="sm" className="-ml-2">
          <Link to="/customers">
            <ArrowLeftIcon data-icon="inline-start" />
            Müşteriler
          </Link>
        </Button>
        <Button asChild variant="outline" size="sm">
          <Link to="/customers/$customerId/edit" params={{ customerId }}>
            <PencilIcon data-icon="inline-start" />
            Düzenle
          </Link>
        </Button>
      </div>

      <header className="flex items-start justify-between gap-4">
        <div className="flex min-w-0 flex-col gap-2">
          <h1 className="text-3xl font-semibold break-words">{c.fullName}</h1>
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
            <TemperatureLabel value={c.temperature} />
            <span className="text-sm text-muted-foreground">{formatLastContact(c.lastContactAt)}</span>
          </div>
        </div>
        <HeatScore score={c.score} temperature={c.temperature} size="lg" />
      </header>

      {c.phone && (
        <div className="grid grid-cols-2 gap-2 sm:flex">
          <Button asChild size="lg" className="h-11">
            <a href={`tel:${c.phone}`}>
              <PhoneIcon data-icon="inline-start" />
              {formatPhone(c.phone)}
            </a>
          </Button>
          <Button asChild size="lg" variant="outline" className="h-11">
            <a href={whatsappLink(c.phone)} target="_blank" rel="noreferrer">
              <MessageCircleIcon data-icon="inline-start" />
              WhatsApp
            </a>
          </Button>
        </div>
      )}

      <dl className="grid grid-cols-1 gap-4 rounded-xl border bg-card p-4 sm:grid-cols-2">
        <Detail label="Bütçe" value={budget || 'Belirtilmedi'} muted={!budget} />
        <Detail label="Ödeme notu" value={c.budgetNote ?? 'Belirtilmedi'} muted={!c.budgetNote} />
        {c.email && <Detail label="E-posta" value={c.email} />}
        {c.source && <Detail label="Kaynak" value={c.source} />}
        {isOfficeAdmin(me.role) && <Detail label="Sorumlu danışman" value={c.ownerName ?? '—'} />}
        {c.tags.length > 0 && (
          <div className="flex flex-col gap-1 sm:col-span-2">
            <dt className="text-sm text-muted-foreground">İlgilendiği projeler</dt>
            <dd className="flex flex-wrap gap-1.5">
              {c.tags.map((t) => (
                <Badge key={t} variant="secondary" asChild>
                  <Link to="/customers" search={{ tag: t }}>
                    {t}
                  </Link>
                </Badge>
              ))}
            </dd>
          </div>
        )}
      </dl>

      <CustomerTasks customerId={customerId} />
      <CustomerInquiries customerId={customerId} />
      <DescriptionEditor key={c.updatedAt} customer={c} />
      <Separator />
      <History customerId={customerId} />
      <div className="grid gap-4 md:grid-cols-2">
        <StatusQuickEdit key={`${c.temperature}-${c.score}`} customer={c} />
        <FollowUpForm customerId={customerId} />
      </div>
    </div>
  )
}

function Detail({ label, value, muted = false }: { label: string; value: string; muted?: boolean }) {
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className={muted ? 'text-muted-foreground' : 'font-medium'}>{value}</dd>
    </div>
  )
}
