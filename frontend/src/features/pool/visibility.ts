import type { components } from '@/api/schema'

export type Visibility = components['schemas']['ListingResponse']['visibility']

export const VISIBILITIES: Visibility[] = ['PRIVATE', 'POOL_MASKED', 'POOL_OPEN']

export const visibilityLabel: Record<Visibility, string> = {
  PRIVATE: 'Sadece ofis',
  POOL_MASKED: 'Havuzda, gizli',
  POOL_OPEN: 'Havuzda, açık',
}
