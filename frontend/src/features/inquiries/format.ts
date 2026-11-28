import type { components } from '@/api/schema'
import { formatBudget } from '@/features/customers/format'

export type Inquiry = components['schemas']['InquiryResponse']
export type InquiryInput = components['schemas']['InquiryRequest']
export type InquiryStatus = Inquiry['status']

export const inquiryStatusLabel: Record<InquiryStatus, string> = { OPEN: 'Açık', CLOSED: 'Kapandı' }

export function formatAreaRange(min: number | null, max: number | null): string {
  if (min != null && max != null) return `${min}–${max} m²`
  if (min != null) return `${min} m² ve üzeri`
  if (max != null) return `${max} m²'ye kadar`
  return ''
}

/** One line summary: "Satılık daire, 2+1 / 3+1, 110–170 m², ₺5.000.000 – ₺9.000.000". */
export function inquirySummary(i: Inquiry, labels: { deal: string; property: string }): string {
  return [
    `${labels.deal} ${labels.property.toLocaleLowerCase('tr-TR')}`,
    i.roomTypes.join(' / '),
    formatAreaRange(i.areaMin, i.areaMax),
    formatBudget(i.budgetMin, i.budgetMax),
  ]
    .filter(Boolean)
    .join(', ')
}
