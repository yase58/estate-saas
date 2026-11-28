import { createFileRoute, notFound, useNavigate } from '@tanstack/react-router'
import { useQueryClient, useSuspenseQuery } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { inquiryQuery } from '@/features/inquiries/api'
import { InquiryForm } from '@/features/inquiries/inquiry-form'

export const Route = createFileRoute('/_app/inquiries/$inquiryId/edit')({
  loader: async ({ context, params }) => {
    const inquiry = await context.queryClient.ensureQueryData(inquiryQuery(params.inquiryId))
    if (!inquiry) throw notFound()
  },
  component: EditInquiryPage,
})

function EditInquiryPage() {
  const { inquiryId } = Route.useParams()
  const { data: inquiry } = useSuspenseQuery(inquiryQuery(inquiryId))
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  if (!inquiry) return null
  return (
    <Page title={`${inquiry.customerName} talebini düzenle`}>
      <InquiryForm
        customerId={inquiry.customerId}
        inquiry={inquiry}
        submitLabel="Değişiklikleri kaydet"
        onSubmit={async (body) => {
          const { data, error } = await api.PUT('/inquiries/{id}', { params: { path: { id: inquiryId } }, body })
          if (!data) {
            toast.error(problemMessage(error, 'Değişiklikler kaydedilemedi.'))
            return
          }
          await queryClient.invalidateQueries({ queryKey: ['inquiries'] })
          toast.success('Değişiklikler kaydedildi')
          await navigate({ to: '/inquiries/$inquiryId', params: { inquiryId }, replace: true })
        }}
      />
    </Page>
  )
}
