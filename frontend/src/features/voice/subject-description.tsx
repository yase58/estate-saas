import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Field, FieldDescription, FieldLabel } from '@/components/ui/field'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'

/** Free-form description of a listing or inquiry; spoken descriptions are appended to it. */
export function SubjectDescription({
  subject,
  id,
  description,
  canEdit,
  placeholder,
}: {
  subject: 'listings' | 'inquiries'
  id: string
  description: string
  canEdit: boolean
  placeholder: string
}) {
  const queryClient = useQueryClient()
  const [text, setText] = useState(description)
  const [saving, setSaving] = useState(false)
  const dirty = text !== description
  const fieldId = `${subject}-description`

  async function save() {
    setSaving(true)
    const { data, error } =
      subject === 'listings'
        ? await api.PUT('/listings/{id}/description', { params: { path: { id } }, body: { description: text } })
        : await api.PUT('/inquiries/{id}/description', { params: { path: { id } }, body: { description: text } })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Açıklama kaydedilemedi.'))
      return
    }
    queryClient.setQueryData([subject, 'detail', id], data)
    await queryClient.invalidateQueries({ queryKey: [subject, 'list'] })
    toast.success('Açıklama kaydedildi')
  }

  if (!canEdit) {
    return (
      <section className="flex flex-col gap-1">
        <h2 className="text-sm text-muted-foreground">Açıklama</h2>
        <p className="whitespace-pre-line">{description || 'Açıklama yok.'}</p>
      </section>
    )
  }

  return (
    <Field>
      <FieldLabel htmlFor={fieldId}>Açıklama</FieldLabel>
      <Textarea
        id={fieldId}
        rows={6}
        value={text}
        placeholder={placeholder}
        onChange={(e) => setText(e.target.value)}
        className="min-h-32"
      />
      {!dirty && <FieldDescription>Sesli anlatımlar tarihleriyle birlikte sona eklenir.</FieldDescription>}
      {dirty && (
        <div className="flex gap-2">
          <Button size="sm" onClick={() => void save()} disabled={saving}>
            {saving && <Spinner data-icon="inline-start" />}
            Açıklamayı kaydet
          </Button>
          <Button size="sm" variant="ghost" onClick={() => setText(description)} disabled={saving}>
            Vazgeç
          </Button>
        </div>
      )}
    </Field>
  )
}
