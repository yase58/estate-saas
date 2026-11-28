import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { PencilIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { isOfficeAdmin, useMe } from '@/features/auth/session'
import { Button } from '@/components/ui/button'
import { Field, FieldLabel } from '@/components/ui/field'
import { Skeleton } from '@/components/ui/skeleton'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { interactionsQuery } from './api'
import { formatDateTime, sourceLabel, type Interaction, type InteractionSource } from './format'

type ManualSource = Extract<InteractionSource, 'TEXT' | 'CALL' | 'MEETING'>
const MANUAL: ManualSource[] = ['TEXT', 'CALL', 'MEETING']

/** Chronological history (newest first) with a quick "add note" form on top. */
export function History({ customerId }: { customerId: string }) {
  const { data, isPending } = useQuery(interactionsQuery(customerId))

  return (
    <section className="flex flex-col gap-4" aria-labelledby="history-title">
      <h2 id="history-title" className="text-lg font-semibold">
        Geçmiş
      </h2>
      <AddNote customerId={customerId} />
      {isPending ? (
        <Skeleton className="h-24" />
      ) : data && data.length > 0 ? (
        <ol className="flex flex-col">
          {data.map((entry) => (
            <HistoryEntry key={entry.id} customerId={customerId} entry={entry} />
          ))}
        </ol>
      ) : (
        <p className="text-sm text-muted-foreground">Henüz kayıt yok. İlk görüşmeyi yukarıya yazın.</p>
      )}
    </section>
  )
}

function useRefresh(customerId: string) {
  const queryClient = useQueryClient()
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: interactionsQuery(customerId).queryKey }),
      queryClient.invalidateQueries({ queryKey: ['customers', 'detail', customerId], exact: true }),
      queryClient.invalidateQueries({ queryKey: ['customers', 'list'] }),
    ])
}

function AddNote({ customerId }: { customerId: string }) {
  const [source, setSource] = useState<ManualSource>('TEXT')
  const [body, setBody] = useState('')
  const [saving, setSaving] = useState(false)
  const refresh = useRefresh(customerId)

  async function save() {
    if (!body.trim()) return
    setSaving(true)
    const { data, error } = await api.POST('/customers/{customerId}/interactions', {
      params: { path: { customerId } },
      body: { source, body },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Kayıt eklenemedi.'))
      return
    }
    setBody('')
    await refresh()
  }

  return (
    <div className="flex flex-col gap-3 rounded-xl border bg-card p-3">
      <ToggleGroup
        type="single"
        variant="outline"
        size="sm"
        value={source}
        onValueChange={(v) => v && setSource(v as ManualSource)}
        className="justify-start"
        aria-label="Kayıt türü"
      >
        {MANUAL.map((s) => (
          <ToggleGroupItem key={s} value={s}>
            {sourceLabel[s]}
          </ToggleGroupItem>
        ))}
      </ToggleGroup>
      <Textarea
        rows={3}
        value={body}
        onChange={(e) => setBody(e.target.value)}
        placeholder="Ne konuştunuz?"
        aria-label="Kayıt metni"
      />
      <Button onClick={() => void save()} disabled={saving || !body.trim()} className="self-end">
        {saving && <Spinner data-icon="inline-start" />}
        Kaydı ekle
      </Button>
    </div>
  )
}

function HistoryEntry({ customerId, entry }: { customerId: string; entry: Interaction }) {
  const me = useMe()
  const canEdit = isOfficeAdmin(me.role) || entry.authorUserId === me.id
  const [editing, setEditing] = useState(false)
  const [text, setText] = useState(entry.body)
  const [saving, setSaving] = useState(false)
  const refresh = useRefresh(customerId)
  const edited = Date.parse(entry.updatedAt) - Date.parse(entry.createdAt) > 1000

  async function save() {
    setSaving(true)
    const { data, error } = await api.PUT('/customers/{customerId}/interactions/{id}', {
      params: { path: { customerId, id: entry.id } },
      body: { body: text },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Kayıt düzeltilemedi.'))
      return
    }
    setEditing(false)
    await refresh()
  }

  return (
    <li className="relative flex flex-col gap-1 border-l-2 border-border py-3 pl-4">
      <span className="absolute top-4.5 -left-[5px] size-2 rounded-full bg-primary" aria-hidden="true" />
      <div className="flex items-center justify-between gap-2">
        <p className="text-sm text-muted-foreground">
          <span className="font-medium text-foreground">{sourceLabel[entry.source]}</span>
          {', '}
          {formatDateTime(entry.occurredAt)}
          {entry.authorName && `, ${entry.authorName}`}
          {edited && ' (düzeltildi)'}
        </p>
        {canEdit && !editing && (
          <Button variant="ghost" size="icon-sm" aria-label="Kaydı düzelt" onClick={() => setEditing(true)}>
            <PencilIcon />
          </Button>
        )}
      </div>
      {editing ? (
        <Field>
          <FieldLabel htmlFor={`entry-${entry.id}`} className="sr-only">
            Kayıt metni
          </FieldLabel>
          <Textarea id={`entry-${entry.id}`} rows={3} value={text} onChange={(e) => setText(e.target.value)} />
          <div className="flex gap-2">
            <Button size="sm" onClick={() => void save()} disabled={saving || !text.trim()}>
              {saving && <Spinner data-icon="inline-start" />}
              Düzeltmeyi kaydet
            </Button>
            <Button
              size="sm"
              variant="ghost"
              onClick={() => {
                setText(entry.body)
                setEditing(false)
              }}
            >
              Vazgeç
            </Button>
          </div>
        </Field>
      ) : (
        <p className="whitespace-pre-wrap">{entry.body}</p>
      )}
    </li>
  )
}
