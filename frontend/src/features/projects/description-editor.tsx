import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Field, FieldDescription, FieldLabel } from '@/components/ui/field'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'
import type { Project } from './format'

/** The project's free-form description; spoken descriptions are appended to it. */
export function ProjectDescriptionEditor({ project }: { project: Project }) {
  const queryClient = useQueryClient()
  const [text, setText] = useState(project.description)
  const [saving, setSaving] = useState(false)
  const dirty = text !== project.description

  async function save() {
    setSaving(true)
    const { data, error } = await api.PUT('/projects/{id}/description', {
      params: { path: { id: project.id } },
      body: { description: text },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Açıklama kaydedilemedi.'))
      return
    }
    queryClient.setQueryData(['projects', 'detail', project.id], data)
    toast.success('Açıklama kaydedildi')
  }

  return (
    <Field>
      <FieldLabel htmlFor="project-description">Açıklama</FieldLabel>
      <Textarea
        id="project-description"
        rows={6}
        value={text}
        placeholder="Proje hakkında bilinmesi gerekenler"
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
          <Button size="sm" variant="ghost" onClick={() => setText(project.description)} disabled={saving}>
            Vazgeç
          </Button>
        </div>
      )}
    </Field>
  )
}
