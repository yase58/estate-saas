import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { ProjectForm } from '@/features/projects/project-form'

export const Route = createFileRoute('/_app/projects/new')({
  component: NewProjectPage,
})

function NewProjectPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  return (
    <Page title="Yeni proje">
      <ProjectForm
        submitLabel="Projeyi kaydet"
        onSubmit={async (body) => {
          const { data, error } = await api.POST('/projects', { body })
          if (!data) {
            toast.error(problemMessage(error, 'Proje kaydedilemedi.'))
            return
          }
          await queryClient.invalidateQueries({ queryKey: ['projects'] })
          toast.success(`${data.name} kaydedildi`)
          await navigate({ to: '/projects/$projectId', params: { projectId: data.id }, replace: true })
        }}
      />
    </Page>
  )
}
