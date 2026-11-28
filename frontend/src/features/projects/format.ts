import type { components } from '@/api/schema'
import { formatBudget } from '@/features/customers/format'

export type Project = components['schemas']['ProjectResponse']
export type ProjectInput = components['schemas']['ProjectRequest']
export type ProjectImage = components['schemas']['ProjectImageResponse']
export type ProjectCategory = Project['category']

export const CATEGORIES: ProjectCategory[] = ['RESIDENTIAL', 'VILLA', 'COMMERCIAL', 'MIXED', 'LAND']

export const categoryLabel: Record<ProjectCategory, string> = {
  RESIDENTIAL: 'Konut',
  VILLA: 'Villa',
  COMMERCIAL: 'Ticari',
  MIXED: 'Karma',
  LAND: 'Arsa',
}

/** Image URLs in responses are relative to the API root. */
export function imageSrc(image: ProjectImage): string {
  return `/api${image.url}`
}

export function formatPriceRange(p: Pick<Project, 'priceMin' | 'priceMax'>): string {
  return formatBudget(p.priceMin, p.priceMax)
}

const monthYear = new Intl.DateTimeFormat('tr-TR', { month: 'long', year: 'numeric', timeZone: 'UTC' })

/** "2027-06-30" -> "Haziran 2027" (a calendar date, no time zone shift). */
export function formatDelivery(date: string | null): string {
  return date ? monthYear.format(new Date(`${date}T00:00:00Z`)) : ''
}

export function highlightLines(text: string | null): string[] {
  return (text ?? '')
    .split('\n')
    .map((l) => l.replace(/^[-•*]\s*/, '').trim())
    .filter(Boolean)
}
