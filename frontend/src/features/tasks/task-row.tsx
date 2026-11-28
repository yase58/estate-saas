import { useState } from 'react'
import { Link } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { AlarmClockIcon, PhoneIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { cn } from '@/lib/utils'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { formatPhone, temperatureBg } from '@/features/customers/format'
import { refreshTasks, type Task } from './api'
import { formatDayTime, formatTime, quickDue } from './time'

const POSTPONE = [
  { value: 'inOneHour', label: '1 saat sonra' },
  { value: 'tomorrow10', label: 'Yarın 10:00' },
  { value: 'nextWeek', label: '1 hafta sonra' },
] as const

/** One to-do: time, customer (tap to call), projects and topic; check to complete, or postpone. */
export function TaskRow({ task, showDay = false }: { task: Task; showDay?: boolean }) {
  const queryClient = useQueryClient()
  const [busy, setBusy] = useState(false)

  async function complete() {
    setBusy(true)
    const { data, error } = await api.POST('/tasks/{id}/done', { params: { path: { id: task.id } } })
    setBusy(false)
    if (!data) {
      toast.error(problemMessage(error, 'Görev tamamlanamadı.'))
      return
    }
    await refreshTasks(queryClient)
    toast.success('Görev tamamlandı', {
      action: {
        label: 'Geri al',
        onClick: () =>
          void api.POST('/tasks/{id}/reopen', { params: { path: { id: task.id } } }).then(() => refreshTasks(queryClient)),
      },
    })
  }

  async function postpone(option: (typeof POSTPONE)[number]['value']) {
    const due = quickDue(option)
    const { data, error } = await api.PUT('/tasks/{id}', {
      params: { path: { id: task.id } },
      body: { title: task.title, notes: task.notes ?? undefined, dueAt: due.toISOString() },
    })
    if (!data) {
      toast.error(problemMessage(error, 'Görev ertelenemedi.'))
      return
    }
    await refreshTasks(queryClient)
    toast.success(`Ertelendi: ${formatDayTime(data.dueAt)}`)
  }

  return (
    <li className="flex items-start gap-3 px-4 py-3">
      <Checkbox
        className="mt-1 size-5"
        checked={false}
        disabled={busy}
        onCheckedChange={() => void complete()}
        aria-label={`${task.title} tamamlandı`}
      />
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        {showDay ? (
          <>
            <span className="font-heading text-sm font-semibold tabular-nums">{formatDayTime(task.dueAt)}</span>
            <span className="break-words">{task.title}</span>
          </>
        ) : (
          <div className="flex items-baseline gap-2">
            <span className="font-heading font-semibold tabular-nums">{formatTime(task.dueAt)}</span>
            <span className="min-w-0 break-words">{task.title}</span>
          </div>
        )}
        {task.customerId && task.customerName && (
          <Link
            to="/customers/$customerId"
            params={{ customerId: task.customerId }}
            className="flex items-center gap-1.5 text-sm font-medium underline-offset-4 hover:underline"
          >
            {task.customerTemperature && (
              <span className={cn('size-2 rounded-full', temperatureBg[task.customerTemperature])} aria-hidden="true" />
            )}
            {task.customerName}
          </Link>
        )}
        {task.customerTags.length > 0 && (
          <span className="flex flex-wrap gap-1">
            {task.customerTags.slice(0, 2).map((t) => (
              <Badge key={t} variant="secondary">
                {t}
              </Badge>
            ))}
          </span>
        )}
      </div>
      <div className="flex shrink-0 items-center gap-1">
        {task.customerPhone && (
          <Button asChild variant="outline" size="icon" aria-label={`${formatPhone(task.customerPhone)} numarasını ara`}>
            <a href={`tel:${task.customerPhone}`}>
              <PhoneIcon />
            </a>
          </Button>
        )}
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button variant="ghost" size="icon" aria-label="Ertele">
              <AlarmClockIcon />
            </Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end">
            <DropdownMenuLabel>Ertele</DropdownMenuLabel>
            <DropdownMenuGroup>
              {POSTPONE.map((p) => (
                <DropdownMenuItem key={p.value} onSelect={() => void postpone(p.value)}>
                  {p.label}
                </DropdownMenuItem>
              ))}
            </DropdownMenuGroup>
          </DropdownMenuContent>
        </DropdownMenu>
      </div>
    </li>
  )
}
