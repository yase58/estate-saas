import { createFileRoute, notFound, useNavigate } from '@tanstack/react-router'
import { useQueryClient, useSuspenseQuery } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { projectQuery } from '@/features/projects/api'
import { ProjectForm } from '@/features/projects/project-form'

export const Route = createFileRoute('/_app/projects/$projectId/edit')({
  loader: async ({ context, params }) => {
    const project = await context.queryClient.ensureQueryData(projectQuery(params.projectId))
    if (!project) throw notFound()
  },
  component: EditProjectPage,
})

function EditProjectPage() {
  const { projectId } = Route.useParams()
  const { data: project } = useSuspenseQuery(projectQuery(projectId))
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  if (!project) return null
  return (
    <Page title="Projeyi düzenle">
      <ProjectForm
        project={project}
        submitLabel="Değişiklikleri kaydet"
        onSubmit={async (body) => {
          const { data, error } = await api.PUT('/projects/{id}', { params: { path: { id: projectId } }, body })
          if (!data) {
            toast.error(problemMessage(error, 'Değişiklikler kaydedilemedi.'))
            return
          }
          // a rename also renames the customers' tag
          await queryClient.invalidateQueries({ queryKey: ['projects'] })
          await queryClient.invalidateQueries({ queryKey: ['customers'] })
          toast.success('Değişiklikler kaydedildi')
          await navigate({ to: '/projects/$projectId', params: { projectId }, replace: true })
        }}
      />
    </Page>
  )
}
