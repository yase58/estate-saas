import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { CustomerForm } from '@/features/customers/customer-form'
import { toRequest } from '@/features/customers/customer-form-values'

export const Route = createFileRoute('/_app/customers/new')({
  component: NewCustomerPage,
})

function NewCustomerPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()

  return (
    <Page title="Yeni müşteri">
      <CustomerForm
        submitLabel="Müşteriyi kaydet"
        onSubmit={async (values, allowDuplicatePhone) => {
          const { data, error, response } = await api.POST('/customers', {
            params: { query: { allowDuplicatePhone } },
            body: toRequest(values),
          })
          if (response.status === 409) return 'duplicate-phone'
          if (!data) {
            toast.error(problemMessage(error, 'Müşteri kaydedilemedi.'))
            return
          }
          await queryClient.invalidateQueries({ queryKey: ['customers'] })
          toast.success(`${data.fullName} kaydedildi`)
          await navigate({ to: '/customers/$customerId', params: { customerId: data.id }, replace: true })
        }}
      />
    </Page>
  )
}
