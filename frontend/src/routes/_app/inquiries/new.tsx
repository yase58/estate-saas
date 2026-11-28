import { useState } from 'react'
import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useInfiniteQuery, useQuery, useQueryClient } from '@tanstack/react-query'
import { SearchIcon } from 'lucide-react'
import { toast } from 'sonner'
import { z } from 'zod'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { InputGroup, InputGroupAddon, InputGroupInput } from '@/components/ui/input-group'
import { customerListQuery, customerQuery } from '@/features/customers/api'
import { formatPhone } from '@/features/customers/format'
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
        <CustomerPicker onPick={(id) => void navigate({ search: { customer: id }, replace: true })} />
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

function CustomerPicker({ onPick }: { onPick: (id: string) => void }) {
  const [q, setQ] = useState('')
  const list = useInfiniteQuery(customerListQuery({ q: q.trim() || undefined }))
  const customers = list.data?.pages.flatMap((p) => p.items) ?? []
  return (
    <div className="flex flex-col gap-3">
      <p className="text-muted-foreground">Talep hangi müşterinin?</p>
      <InputGroup className="h-11">
        <InputGroupAddon>
          <SearchIcon />
        </InputGroupAddon>
        <InputGroupInput type="search" placeholder="İsim ya da telefon" aria-label="Müşteri ara" value={q} onChange={(e) => setQ(e.target.value)} autoFocus />
      </InputGroup>
      <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
        {customers.slice(0, 20).map((c) => (
          <li key={c.id}>
            <button
              type="button"
              className="flex w-full flex-col items-start gap-0.5 px-4 py-3 text-left hover:bg-accent/50 focus-visible:bg-accent/50 focus-visible:outline-none"
              onClick={() => onPick(c.id)}
            >
              <span className="font-medium">{c.fullName}</span>
              {c.phone && <span className="text-sm text-muted-foreground">{formatPhone(c.phone)}</span>}
            </button>
          </li>
        ))}
      </ul>
    </div>
  )
}
