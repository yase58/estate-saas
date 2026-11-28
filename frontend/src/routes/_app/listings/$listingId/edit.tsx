import { createFileRoute, notFound, useNavigate } from '@tanstack/react-router'
import { useQueryClient, useSuspenseQuery } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { listingQuery } from '@/features/listings/api'
import { ListingForm } from '@/features/listings/listing-form'

export const Route = createFileRoute('/_app/listings/$listingId/edit')({
  loader: async ({ context, params }) => {
    const listing = await context.queryClient.ensureQueryData(listingQuery(params.listingId))
    if (!listing) throw notFound()
  },
  component: EditListingPage,
})

function EditListingPage() {
  const { listingId } = Route.useParams()
  const { data: listing } = useSuspenseQuery(listingQuery(listingId))
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  if (!listing) return null
  return (
    <Page title="İlanı düzenle">
      <ListingForm
        listing={listing}
        submitLabel="Değişiklikleri kaydet"
        onSubmit={async (body) => {
          const { data, error } = await api.PUT('/listings/{id}', { params: { path: { id: listingId } }, body })
          if (!data) {
            toast.error(problemMessage(error, 'Değişiklikler kaydedilemedi.'))
            return
          }
          await queryClient.invalidateQueries({ queryKey: ['listings'] })
          toast.success('Değişiklikler kaydedildi')
          await navigate({ to: '/listings/$listingId', params: { listingId }, replace: true })
        }}
      />
    </Page>
  )
}
