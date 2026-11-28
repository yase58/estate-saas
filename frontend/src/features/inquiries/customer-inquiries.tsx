import { Link } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { PlusIcon } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { inquiryListQuery } from './api'
import { InquiryRow } from './inquiry-row'

/** The customer's inquiries on the customer page. */
export function CustomerInquiries({ customerId }: { customerId: string }) {
  const { data: inquiries = [] } = useQuery(inquiryListQuery({ customerId }))
  return (
    <section className="flex flex-col gap-2">
      <div className="flex items-center justify-between">
        <h2 className="text-lg font-semibold">Talepler</h2>
        <Button asChild variant="outline" size="sm">
          <Link to="/inquiries/new" search={{ customer: customerId }}>
            <PlusIcon data-icon="inline-start" />
            Talep ekle
          </Link>
        </Button>
      </div>
      {inquiries.length === 0 ? (
        <p className="text-sm text-muted-foreground">Ne aradığını talep olarak kaydedin; uygun ilanlarla eşleşir.</p>
      ) : (
        <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
          {inquiries.map((i) => (
            <InquiryRow key={i.id} inquiry={i} showCustomer={false} />
          ))}
        </ul>
      )}
    </section>
  )
}
