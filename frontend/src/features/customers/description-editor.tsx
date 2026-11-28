import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Field, FieldLabel } from '@/components/ui/field'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'
import type { Customer } from './format'

/** The free-form description. Voice transcripts will be appended to it (#4); here the agent edits it by hand. */
export function DescriptionEditor({ customer }: { customer: Customer }) {
  const queryClient = useQueryClient()
  const [text, setText] = useState(customer.description)
  const [saving, setSaving] = useState(false)
  const dirty = text !== customer.description

  async function save() {
    setSaving(true)
    const { data, error } = await api.PUT('/customers/{id}/description', {
      params: { path: { id: customer.id } },
      body: { description: text },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Açıklama kaydedilemedi.'))
      return
    }
    queryClient.setQueryData(['customers', 'detail', customer.id], data)
    toast.success('Açıklama kaydedildi')
  }

  return (
    <Field>
      <FieldLabel htmlFor="description">Açıklama</FieldLabel>
      <Textarea
        id="description"
        rows={6}
        value={text}
        placeholder="Ne arıyor, nelere dikkat etmeli?"
        onChange={(e) => setText(e.target.value)}
        className="min-h-32"
      />
      {dirty && (
        <div className="flex gap-2">
          <Button size="sm" onClick={() => void save()} disabled={saving}>
            {saving && <Spinner data-icon="inline-start" />}
            Açıklamayı kaydet
          </Button>
          <Button size="sm" variant="ghost" onClick={() => setText(customer.description)} disabled={saving}>
            Vazgeç
          </Button>
        </div>
      )}
    </Field>
  )
}
