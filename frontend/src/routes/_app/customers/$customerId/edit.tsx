import { createFileRoute, notFound, useNavigate } from '@tanstack/react-router'
import { useQueryClient, useSuspenseQuery } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { customerQuery } from '@/features/customers/api'
import { CustomerForm } from '@/features/customers/customer-form'
import { toRequest } from '@/features/customers/customer-form-values'

export const Route = createFileRoute('/_app/customers/$customerId/edit')({
  loader: async ({ context, params }) => {
    const customer = await context.queryClient.ensureQueryData(customerQuery(params.customerId))
    if (!customer) throw notFound()
  },
  component: EditCustomerPage,
})

function EditCustomerPage() {
  const { customerId } = Route.useParams()
  const { data: customer } = useSuspenseQuery(customerQuery(customerId))
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  if (!customer) return null

  return (
    <Page title="Müşteriyi düzenle">
      <CustomerForm
        customer={customer}
        submitLabel="Değişiklikleri kaydet"
        onSubmit={async (values, allowDuplicatePhone) => {
          const { data, error, response } = await api.PUT('/customers/{id}', {
            params: { path: { id: customer.id }, query: { allowDuplicatePhone } },
            body: { ...toRequest(values), description: customer.description },
          })
          if (response.status === 409) return 'duplicate-phone'
          if (!data) {
            toast.error(problemMessage(error, 'Değişiklikler kaydedilemedi.'))
            return
          }
          await queryClient.invalidateQueries({ queryKey: ['customers'] })
          toast.success('Değişiklikler kaydedildi')
          if (data.ownerUserId !== customer.ownerUserId) {
            toast.info(`Müşteri ${data.ownerName ?? 'yeni danışmana'} atandı`)
          }
          await navigate({ to: '/customers/$customerId', params: { customerId }, replace: true })
        }}
      />
    </Page>
  )
}
