import type { components } from '@/api/schema'
import { formatTRY } from '@/features/customers/format'

export type Listing = components['schemas']['ListingResponse']
export type ListingInput = components['schemas']['ListingRequest']
export type DealType = Listing['dealType']
export type PropertyType = Listing['propertyType']
export type ListingStatus = Listing['status']
export type DeedStatus = NonNullable<Listing['deedStatus']>
export type Facade = Listing['facades'][number]

export const DEAL_TYPES: DealType[] = ['SALE', 'RENT']
export const dealTypeLabel: Record<DealType, string> = { SALE: 'Satılık', RENT: 'Kiralık' }

export const PROPERTY_TYPES: PropertyType[] = ['APARTMENT', 'VILLA', 'DETACHED', 'LAND', 'COMMERCIAL']
export const propertyTypeLabel: Record<PropertyType, string> = {
  APARTMENT: 'Daire',
  VILLA: 'Villa',
  DETACHED: 'Müstakil ev',
  LAND: 'Arsa',
  COMMERCIAL: 'İşyeri',
}

export const LISTING_STATUSES: ListingStatus[] = ['ACTIVE', 'PASSIVE', 'CLOSED']
export const listingStatusLabel: Record<ListingStatus, string> = {
  ACTIVE: 'Yayında',
  PASSIVE: 'Beklemede',
  CLOSED: 'Satıldı / kiralandı',
}

export const DEED_STATUSES: DeedStatus[] = [
  'CONDOMINIUM',
  'CONSTRUCTION_SERVITUDE',
  'SHARED',
  'DETACHED_DEED',
  'LAND_DEED',
  'COOPERATIVE',
]
export const deedStatusLabel: Record<DeedStatus, string> = {
  CONDOMINIUM: 'Kat mülkiyeti',
  CONSTRUCTION_SERVITUDE: 'Kat irtifakı',
  SHARED: 'Hisseli tapu',
  DETACHED_DEED: 'Müstakil tapu',
  LAND_DEED: 'Arsa tapusu',
  COOPERATIVE: 'Kooperatif',
}

export const FACADES: Facade[] = ['NORTH', 'SOUTH', 'EAST', 'WEST']
export const facadeLabel: Record<Facade, string> = { NORTH: 'Kuzey', SOUTH: 'Güney', EAST: 'Doğu', WEST: 'Batı' }

export function formatListingLocation(l: Pick<Listing, 'location'>): string {
  const { province, district, neighbourhood } = l.location
  const local = [neighbourhood, district].filter(Boolean).join(', ')
  return [local, province].filter(Boolean).join(' / ')
}

export function formatPrice(l: Pick<Listing, 'price' | 'dealType'>): string {
  if (l.price == null) return 'Fiyat belirtilmedi'
  return l.dealType === 'RENT' ? `${formatTRY(l.price)} / ay` : formatTRY(l.price)
}

export function formatArea(gross: number | null, net: number | null): string {
  if (gross != null && net != null) return `${gross} m² brüt, ${net} m² net`
  if (gross != null) return `${gross} m² brüt`
  if (net != null) return `${net} m² net`
  return ''
}
