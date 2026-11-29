import type { PoolListing } from './api'

export function listingFacts(l: PoolListing) {
  const area = l.areaNet ?? l.areaGross
  return [l.locationText, l.roomType, area != null ? `${area} m²` : null, l.floor ? `${l.floor}. kat` : null]
    .filter(Boolean)
    .join(', ')
}

const propertyLabel = { APARTMENT: 'daire', VILLA: 'villa', DETACHED: 'müstakil ev', LAND: 'arsa', COMMERCIAL: 'işyeri' }

export function inquiryTitle(i: { dealType: 'SALE' | 'RENT'; propertyType: keyof typeof propertyLabel }) {
  return `${i.dealType === 'RENT' ? 'Kiralık' : 'Satılık'} ${propertyLabel[i.propertyType]} arayışı`
}
