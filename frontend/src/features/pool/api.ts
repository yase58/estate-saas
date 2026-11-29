import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type PoolListing = components['schemas']['PoolListingResponse']
export type PoolInquiry = components['schemas']['PoolInquiryResponse']
export type ContactRequest = components['schemas']['ContactRequestResponse']
export type PoolMatch = components['schemas']['PoolMatchResponse']
export type PoolFilter = { dealType?: 'SALE' | 'RENT' }

export const poolListingsQuery = (filter: PoolFilter) =>
  queryOptions({
    queryKey: ['pool', 'listings', filter],
    queryFn: async () => {
      const { data } = await api.GET('/pool/listings', { params: { query: filter } })
      if (!data) throw new Error('Havuz yüklenemedi')
      return data
    },
  })

export const poolInquiriesQuery = (filter: PoolFilter) =>
  queryOptions({
    queryKey: ['pool', 'inquiries', filter],
    queryFn: async () => {
      const { data } = await api.GET('/pool/inquiries', { params: { query: filter } })
      if (!data) throw new Error('Havuz yüklenemedi')
      return data
    },
  })

export const contactRequestsQuery = queryOptions({
  queryKey: ['pool', 'contact-requests'],
  queryFn: async () => {
    const { data } = await api.GET('/pool/contact-requests')
    if (!data) throw new Error('İstekler yüklenemedi')
    return data
  },
})

export const poolMatchesQuery = (inquiryId?: string) =>
  queryOptions({
    queryKey: ['pool', 'matches', inquiryId ?? 'all'],
    queryFn: async () => {
      const { data } = await api.GET('/pool/matches', { params: { query: { inquiryId } } })
      if (!data) throw new Error('Eşleşmeler yüklenemedi')
      return data
    },
  })
