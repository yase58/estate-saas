import { Link } from '@tanstack/react-router'
import { Badge } from '@/components/ui/badge'
import { dealTypeLabel, propertyTypeLabel } from '@/features/listings/format'
import { inquirySummary, type Inquiry } from './format'

export function InquiryRow({ inquiry: i, showCustomer = true }: { inquiry: Inquiry; showCustomer?: boolean }) {
  return (
    <li>
      <Link
        to="/inquiries/$inquiryId"
        params={{ inquiryId: i.id }}
        className="flex flex-col gap-0.5 p-3 hover:bg-accent/50 focus-visible:bg-accent/50 focus-visible:outline-none"
      >
        <span className="flex items-center gap-2">
          {showCustomer && <span className="truncate font-medium">{i.customerName}</span>}
          {i.status === 'CLOSED' && <Badge variant="outline">Kapandı</Badge>}
        </span>
        <span className="text-sm">
          {inquirySummary(i, { deal: dealTypeLabel[i.dealType], property: propertyTypeLabel[i.propertyType] })}
        </span>
        {i.locationText && <span className="truncate text-sm text-muted-foreground">{i.locationText}</span>}
      </Link>
    </li>
  )
}
