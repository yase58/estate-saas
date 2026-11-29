import { createFileRoute } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { CalendarCheckIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Page } from '@/components/page'
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Skeleton } from '@/components/ui/skeleton'
import { agendaQuery, type Task } from '@/features/tasks/api'
import { TaskRow } from '@/features/tasks/task-row'
import { BriefingCard } from '@/features/briefing/briefing-card'

export const Route = createFileRoute('/_app/tasks')({
  component: TasksPage,
})

const dayTitle = new Intl.DateTimeFormat('tr-TR', { timeZone: 'Europe/Istanbul', day: 'numeric', month: 'long', weekday: 'long' })

/** Today / tomorrow to-do (#5): overdue first, then today, tomorrow and the coming week. */
function TasksPage() {
  const { data, isPending } = useQuery(agendaQuery)

  if (isPending || !data) {
    return (
      <Page title="Görevler">
        <Skeleton className="h-40" />
      </Page>
    )
  }

  const today = new Date(`${data.today}T12:00:00+03:00`)
  const tomorrow = new Date(today.getTime() + 86_400_000)
  const empty = !data.overdue.length && !data.todayTasks.length && !data.tomorrow.length && !data.later.length

  return (
    <Page title="Görevler">
      <BriefingCard />
      {empty ? (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <CalendarCheckIcon />
            </EmptyMedia>
            <EmptyTitle>Planlanmış görev yok</EmptyTitle>
            <EmptyDescription>Müşteri kartından ya da hızlı not ekranından takip planlayabilirsiniz.</EmptyDescription>
          </EmptyHeader>
        </Empty>
      ) : (
        <div className="flex flex-col gap-8">
          {data.overdue.length > 0 && (
            <Section title="Geciken" tone="overdue" tasks={data.overdue} showDay />
          )}
          <Section title={`Bugün, ${dayTitle.format(today)}`} tasks={data.todayTasks} empty="Bugün için görev yok." />
          <Section title={`Yarın, ${dayTitle.format(tomorrow)}`} tasks={data.tomorrow} empty="Yarın için görev yok." />
          {data.later.length > 0 && <Section title="Önümüzdeki günler" tasks={data.later} showDay />}
        </div>
      )}
    </Page>
  )
}

function Section({
  title,
  tasks,
  empty,
  tone,
  showDay = false,
}: {
  title: string
  tasks: Task[]
  empty?: ReactNode
  tone?: 'overdue'
  showDay?: boolean
}) {
  return (
    <section className="flex flex-col gap-3">
      <h2 className={tone === 'overdue' ? 'text-lg font-semibold text-destructive' : 'text-lg font-semibold'}>
        {title}
        <span className="ml-2 text-sm font-normal text-muted-foreground">{tasks.length || ''}</span>
      </h2>
      {tasks.length > 0 ? (
        <ul
          className={
            tone === 'overdue'
              ? 'flex flex-col divide-y rounded-xl border border-destructive/40 bg-card'
              : 'flex flex-col divide-y rounded-xl border bg-card'
          }
        >
          {tasks.map((t) => (
            <TaskRow key={t.id} task={t} showDay={showDay} />
          ))}
        </ul>
      ) : (
        <p className="text-sm text-muted-foreground">{empty}</p>
      )}
    </section>
  )
}
