import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { CalendarPlusIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Field, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Spinner } from '@/components/ui/spinner'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { refreshTasks } from './api'
import { formatDayTime, fromLocalInput, quickDue, toLocalInput } from './time'

const QUICK = [
  { value: 'tomorrow', label: 'Yarın' },
  { value: 'tomorrow10', label: 'Yarın 10:00' },
  { value: 'nextWeek', label: '1 hafta sonra' },
] as const

/** "Geri ara / randevu" form on the note screen and the customer card (#5). */
export function FollowUpForm({ customerId }: { customerId: string }) {
  const queryClient = useQueryClient()
  const [title, setTitle] = useState('Geri ara')
  const [due, setDue] = useState(() => toLocalInput(quickDue('tomorrow10')))
  const [quick, setQuick] = useState<string>('tomorrow10')
  const [saving, setSaving] = useState(false)
  const dueDate = fromLocalInput(due)

  async function save() {
    if (!dueDate || !title.trim()) return
    setSaving(true)
    const { data, error } = await api.POST('/tasks', {
      body: { customerId, title: title.trim(), dueAt: dueDate.toISOString() },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Görev eklenemedi.'))
      return
    }
    toast.success(`Görev eklendi: ${formatDayTime(data.dueAt)}`)
    await refreshTasks(queryClient)
  }

  return (
    <section className="flex flex-col gap-3 rounded-xl border bg-card p-3" aria-labelledby="follow-up-title">
      <h3 id="follow-up-title" className="font-semibold">
        Takip planla
      </h3>
      <FieldGroup className="gap-3">
        <Field>
          <FieldLabel htmlFor={`task-title-${customerId}`}>Konu</FieldLabel>
          <Input
            id={`task-title-${customerId}`}
            value={title}
            maxLength={200}
            onChange={(e) => setTitle(e.target.value)}
          />
        </Field>
        <ToggleGroup
          type="single"
          variant="outline"
          size="sm"
          value={quick}
          onValueChange={(v) => {
            if (!v) return
            setQuick(v)
            setDue(toLocalInput(quickDue(v as (typeof QUICK)[number]['value'])))
          }}
          className="flex-wrap justify-start"
          aria-label="Hızlı tarih"
        >
          {QUICK.map((q) => (
            <ToggleGroupItem key={q.value} value={q.value}>
              {q.label}
            </ToggleGroupItem>
          ))}
        </ToggleGroup>
        <Field>
          <FieldLabel htmlFor={`task-due-${customerId}`}>Tarih ve saat</FieldLabel>
          <Input
            id={`task-due-${customerId}`}
            type="datetime-local"
            value={due}
            onChange={(e) => {
              setDue(e.target.value)
              setQuick('')
            }}
          />
        </Field>
      </FieldGroup>
      <Button onClick={() => void save()} disabled={saving || !dueDate || !title.trim()} className="self-end">
        {saving ? <Spinner data-icon="inline-start" /> : <CalendarPlusIcon data-icon="inline-start" />}
        Görevi ekle
      </Button>
    </section>
  )
}
