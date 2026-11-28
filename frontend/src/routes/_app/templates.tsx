import { useRef, useState } from 'react'
import { createFileRoute, redirect } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { PlusIcon, Trash2Icon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardFooter } from '@/components/ui/card'
import { Field, FieldDescription, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'
import { isOfficeAdmin } from '@/features/auth/session'
import { PLACEHOLDERS, pitchTemplatesQuery } from '@/features/pitch/api'

export const Route = createFileRoute('/_app/templates')({
  beforeLoad: ({ context }) => {
    if (!isOfficeAdmin(context.me.role)) throw redirect({ to: '/projects' })
  },
  component: TemplatesPage,
})

type Draft = { id?: string; name: string; body: string }

function TemplatesPage() {
  const { data: templates, isPending } = useQuery(pitchTemplatesQuery)
  const [adding, setAdding] = useState(false)

  return (
    <Page
      title="Tanıtım şablonları"
      action={
        <Button variant="outline" onClick={() => setAdding(true)} disabled={adding}>
          <PlusIcon data-icon="inline-start" />
          Yeni şablon
        </Button>
      }
    >
      <p className="max-w-prose text-muted-foreground">
        Proje sayfasındaki tanıtım metni bu şablonlardan hazırlanır. Süslü parantezli alanlar projenin bilgileriyle
        dolar; boş kalan alanın satırı metinden çıkarılır.
      </p>
      {adding && (
        <TemplateEditor
          draft={{ name: '', body: '' }}
          onDone={() => setAdding(false)}
          canDelete={false}
        />
      )}
      {isPending ? (
        <Skeleton className="h-72" />
      ) : (
        templates?.map((t) => (
          <TemplateEditor key={`${t.id}-${t.name}-${t.body}`} draft={t} canDelete={(templates?.length ?? 0) > 1} />
        ))
      )}
    </Page>
  )
}

function TemplateEditor({ draft, canDelete, onDone }: { draft: Draft; canDelete: boolean; onDone?: () => void }) {
  const queryClient = useQueryClient()
  const [name, setName] = useState(draft.name)
  const [body, setBody] = useState(draft.body)
  const [saving, setSaving] = useState(false)
  const area = useRef<HTMLTextAreaElement>(null)
  const dirty = name !== draft.name || body !== draft.body
  const bodyId = `body-${draft.id ?? 'new'}`

  function insert(key: string) {
    const el = area.current
    const token = `{${key}}`
    const start = el?.selectionStart ?? body.length
    const end = el?.selectionEnd ?? body.length
    setBody(body.slice(0, start) + token + body.slice(end))
    requestAnimationFrame(() => {
      el?.focus()
      el?.setSelectionRange(start + token.length, start + token.length)
    })
  }

  async function save() {
    setSaving(true)
    const request = { name: name.trim(), body }
    const { data, error } = draft.id
      ? await api.PUT('/pitch-templates/{id}', { params: { path: { id: draft.id } }, body: request })
      : await api.POST('/pitch-templates', { body: request })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Şablon kaydedilemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: ['pitch-templates'] })
    await queryClient.invalidateQueries({ queryKey: ['projects'] })
    toast.success('Şablon kaydedildi')
    onDone?.()
  }

  async function remove() {
    if (!draft.id) return
    const { error } = await api.DELETE('/pitch-templates/{id}', { params: { path: { id: draft.id } } })
    if (error) {
      toast.error(problemMessage(error, 'Şablon silinemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: ['pitch-templates'] })
    toast.success('Şablon silindi')
  }

  return (
    <Card>
      <CardContent>
        <FieldGroup>
          <Field>
            <FieldLabel htmlFor={`name-${draft.id ?? 'new'}`}>Şablon adı</FieldLabel>
            <Input
              id={`name-${draft.id ?? 'new'}`}
              value={name}
              maxLength={60}
              placeholder="Örn. Kısa WhatsApp mesajı"
              onChange={(e) => setName(e.target.value)}
            />
          </Field>
          <Field>
            <FieldLabel htmlFor={bodyId}>Metin</FieldLabel>
            <Textarea
              id={bodyId}
              ref={area}
              rows={10}
              maxLength={4000}
              value={body}
              onChange={(e) => setBody(e.target.value)}
              className="font-mono text-sm"
            />
            <FieldDescription>Alan eklemek için dokunun:</FieldDescription>
            <div className="flex flex-wrap gap-1.5">
              {PLACEHOLDERS.map((p) => (
                <Button key={p.key} type="button" variant="secondary" size="xs" onClick={() => insert(p.key)}>
                  {p.label}
                </Button>
              ))}
            </div>
          </Field>
        </FieldGroup>
      </CardContent>
      {(dirty || canDelete || onDone) && (
        <CardFooter className="flex flex-wrap justify-between gap-2">
          <div className="flex gap-2">
            {(dirty || !draft.id) && (
              <Button onClick={() => void save()} disabled={saving || !name.trim() || !body.trim()}>
                {saving && <Spinner data-icon="inline-start" />}
                Şablonu kaydet
              </Button>
            )}
            {(dirty || onDone) && (
              <Button
                variant="ghost"
                onClick={() => {
                  setName(draft.name)
                  setBody(draft.body)
                  onDone?.()
                }}
              >
                Vazgeç
              </Button>
            )}
          </div>
          {canDelete && draft.id && (
            <Button variant="ghost" className="text-destructive" onClick={() => void remove()}>
              <Trash2Icon data-icon="inline-start" />
              Sil
            </Button>
          )}
        </CardFooter>
      )}
    </Card>
  )
}
