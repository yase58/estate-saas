import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { z } from 'zod'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { customerQuery } from '@/features/customers/api'
import { CustomerPicker } from '@/features/customers/customer-picker'
import { InquiryForm } from '@/features/inquiries/inquiry-form'
import { Skeleton } from '@/components/ui/skeleton'

export const Route = createFileRoute('/_app/inquiries/new')({
  validateSearch: z.object({ customer: z.string().uuid().optional().catch(undefined) }),
  component: NewInquiryPage,
})

function NewInquiryPage() {
  const { customer: customerId } = Route.useSearch()
  const navigate = useNavigate({ from: Route.fullPath })
  const queryClient = useQueryClient()
  const { data: customer, isPending } = useQuery({ ...customerQuery(customerId ?? ''), enabled: !!customerId })

  if (!customerId) {
    return (
      <Page title="Yeni talep">
        <CustomerPicker prompt="Talep hangi müşterinin?" onPick={(id) => void navigate({ search: { customer: id }, replace: true })} />
      </Page>
    )
  }
  if (isPending) return <Page title="Yeni talep"><Skeleton className="h-96" /></Page>
  if (!customer) return <Page title="Yeni talep"><p>Müşteri bulunamadı.</p></Page>

  return (
    <Page title={`${customer.fullName} için talep`}>
      <InquiryForm
        customerId={customer.id}
        budgetDefaults={{ budgetMin: customer.budgetMin, budgetMax: customer.budgetMax }}
        submitLabel="Talebi kaydet"
        onSubmit={async (body) => {
          const { data, error } = await api.POST('/inquiries', { body })
          if (!data) {
            toast.error(problemMessage(error, 'Talep kaydedilemedi.'))
            return
          }
          await queryClient.invalidateQueries({ queryKey: ['inquiries'] })
          toast.success('Talep kaydedildi')
          await navigate({ to: '/inquiries/$inquiryId', params: { inquiryId: data.id }, replace: true })
        }}
      />
    </Page>
  )
}
