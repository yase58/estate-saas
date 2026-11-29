import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { DownloadIcon } from 'lucide-react'
import { z } from 'zod'
import { Page } from '@/components/page'
import { Button } from '@/components/ui/button'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { isOfficeAdmin, useMe } from '@/features/auth/session'
import { temperatureLabel, type Temperature } from '@/features/customers/format'
import { analyticsQuery, budgetLabel, type Analytics } from '@/features/reports/api'
import { BarList } from '@/features/reports/bar-list'
import { teamQuery } from '@/features/team/api'

export const Route = createFileRoute('/_app/reports')({
  validateSearch: z.object({ agent: z.string().uuid().optional().catch(undefined) }),
  component: ReportsPage,
})

const ALL = 'all'
const tempColor: Record<string, string> = {
  HOT: 'var(--temp-hot)',
  POSITIVE: 'var(--temp-positive)',
  WARM: 'var(--temp-warm)',
  COLD: 'var(--temp-cold)',
  PASSIVE: 'var(--temp-passive)',
}

/** Office and agent reports (#19); agents see their own figures. */
function ReportsPage() {
  const me = useMe()
  const admin = isOfficeAdmin(me.role)
  const search = Route.useSearch()
  const navigate = useNavigate({ from: Route.fullPath })
  const { data: team = [] } = useQuery({ ...teamQuery, enabled: admin })
  const { data, isPending } = useQuery(analyticsQuery(admin ? search.agent : undefined))

  return (
    <Page
      title="Raporlar"
      action={
        admin && team.length > 1 ? (
          <Select
            value={search.agent ?? ALL}
            onValueChange={(v) => void navigate({ search: { agent: v === ALL ? undefined : v }, replace: true })}
          >
            <SelectTrigger className="w-44" aria-label="Danışman">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectGroup>
                <SelectItem value={ALL}>Tüm ofis</SelectItem>
                {team.map((u) => (
                  <SelectItem key={u.id} value={u.id}>
                    {u.fullName}
                  </SelectItem>
                ))}
              </SelectGroup>
            </SelectContent>
          </Select>
        ) : undefined
      }
    >
      {isPending || !data ? <Skeleton className="h-96" /> : <Report data={data} showAgents={admin && !search.agent} />}
      <Exports />
    </Page>
  )
}

function Report({ data, showAgents }: { data: Analytics; showAgents: boolean }) {
  const total = data.temperatures.reduce((sum, t) => sum + t.count, 0)
  return (
    <div className="flex flex-col gap-8">
      <section className="flex flex-col gap-3" aria-labelledby="funnel-title">
        <div className="flex items-baseline justify-between gap-2">
          <h2 id="funnel-title" className="text-lg font-semibold">
            Müşteri durumu
          </h2>
          <span className="text-sm text-muted-foreground">{total} müşteri</span>
        </div>
        <BarList
          label="Müşteri durumu"
          unit="Müşteri"
          items={data.temperatures.map((t) => ({
            label: temperatureLabel[t.key as Temperature],
            count: t.count,
            color: tempColor[t.key],
          }))}
        />
      </section>

      <section className="flex flex-col gap-3" aria-labelledby="projects-title">
        <h2 id="projects-title" className="text-lg font-semibold">
          Projelere göre ilgilenen müşteri
        </h2>
        {data.projects.length ? (
          <BarList label="Projelere göre müşteri" unit="Müşteri" items={data.projects.map((p) => ({ label: p.key, count: p.count }))} />
        ) : (
          <p className="text-sm text-muted-foreground">Henüz projeyle etiketlenmiş müşteri yok.</p>
        )}
      </section>

      <section className="flex flex-col gap-3" aria-labelledby="budget-title">
        <h2 id="budget-title" className="text-lg font-semibold">
          Bütçe dağılımı
        </h2>
        <BarList
          label="Bütçe dağılımı"
          unit="Müşteri"
          items={data.budgets.map((b) => ({ label: budgetLabel[b.key] ?? b.key, count: b.count }))}
        />
      </section>

      <section className="flex flex-col gap-3" aria-labelledby="agents-title">
        <h2 id="agents-title" className="text-lg font-semibold">
          {showAgents ? 'Danışmanlar, son 30 gün' : 'Son 30 gün'}
        </h2>
        <div className="overflow-x-auto rounded-xl border bg-card">
          <Table>
            <TableHeader>
              <TableRow>
                {showAgents && <TableHead>Danışman</TableHead>}
                <TableHead className="text-right">Müşteri</TableHead>
                <TableHead className="text-right">Sıcak</TableHead>
                <TableHead className="text-right">Görüşme</TableHead>
                <TableHead className="text-right">Tamamlanan takip</TableHead>
                <TableHead className="text-right">Geciken</TableHead>
                <TableHead className="text-right">Eşleşmeden görüşme</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {data.agents.map((a) => (
                <TableRow key={a.userId}>
                  {showAgents && <TableCell className="font-medium">{a.name}</TableCell>}
                  <TableCell className="text-right tabular-nums">{a.customers}</TableCell>
                  <TableCell className="text-right tabular-nums">{a.hot}</TableCell>
                  <TableCell className="text-right tabular-nums">{a.contacts30}</TableCell>
                  <TableCell className="text-right tabular-nums">{a.followUps30}</TableCell>
                  <TableCell className="text-right tabular-nums">{a.overdue}</TableCell>
                  <TableCell className="text-right tabular-nums">{a.contacted30}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </div>
      </section>

      <section className="flex flex-col gap-3" aria-labelledby="pool-title">
        <h2 id="pool-title" className="text-lg font-semibold">
          Ortak havuz
        </h2>
        <dl className="grid grid-cols-2 gap-3 sm:grid-cols-3">
          <Figure label="Havuzdaki ilan" value={data.pool.pooledListings} />
          <Figure label="Havuzdaki talep" value={data.pool.pooledInquiries} />
          <Figure label="Diğer ofislerle eşleşme" value={data.pool.poolMatches} />
          <Figure label="Gönderilen istek" value={data.pool.requestsSent} />
          <Figure label="Gelen istek" value={data.pool.requestsReceived} />
          <Figure label="Onaylanan istek" value={data.pool.requestsAccepted} />
        </dl>
      </section>
    </div>
  )
}

function Figure({ label, value }: { label: string; value: number }) {
  return (
    <div className="flex flex-col gap-1 rounded-xl border bg-card p-3">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className="text-2xl font-semibold tabular-nums">{value}</dd>
    </div>
  )
}

const EXPORTS = [
  { path: 'customers', label: 'Müşteriler' },
  { path: 'inquiries', label: 'Talepler' },
  { path: 'listings', label: 'İlanlar' },
] as const

/** Plain links: the browser downloads with the session cookie; every export is written to the audit log. */
function Exports() {
  return (
    <section className="flex flex-col gap-3" aria-labelledby="export-title">
      <h2 id="export-title" className="text-lg font-semibold">
        Dışa aktar
      </h2>
      <p className="text-sm text-muted-foreground">
        Gördüğünüz kayıtlar Excel ya da CSV olarak iner. Her dışa aktarma ofisin erişim kayıtlarına yazılır.
      </p>
      <ul className="flex flex-col divide-y rounded-xl border bg-card">
        {EXPORTS.map((e) => (
          <li key={e.path} className="flex items-center justify-between gap-2 px-4 py-2">
            <span className="font-medium">{e.label}</span>
            <span className="flex gap-2">
              <Button asChild size="sm" variant="outline">
                <a href={`/api/exports/${e.path}?format=XLSX`} download>
                  <DownloadIcon data-icon="inline-start" />
                  Excel
                </a>
              </Button>
              <Button asChild size="sm" variant="ghost">
                <a href={`/api/exports/${e.path}?format=CSV`} download>
                  CSV
                </a>
              </Button>
            </span>
          </li>
        ))}
      </ul>
    </section>
  )
}
