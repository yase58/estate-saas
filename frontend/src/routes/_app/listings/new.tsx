import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { ListingForm } from '@/features/listings/listing-form'

export const Route = createFileRoute('/_app/listings/new')({
  component: NewListingPage,
})

function NewListingPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  return (
    <Page title="Yeni ilan">
      <ListingForm
        submitLabel="İlanı kaydet"
        onSubmit={async (body) => {
          const { data, error } = await api.POST('/listings', { body })
          if (!data) {
            toast.error(problemMessage(error, 'İlan kaydedilemedi.'))
            return
          }
          await queryClient.invalidateQueries({ queryKey: ['listings'] })
          toast.success('İlan kaydedildi')
          await navigate({ to: '/listings/$listingId', params: { listingId: data.id }, replace: true })
        }}
      />
    </Page>
  )
}
