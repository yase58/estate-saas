import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type Match = components['schemas']['MatchResponse']
export type MatchStatus = Match['status']

export type MatchFilter = {
  q?: string
  status?: MatchStatus
  inquiryId?: string
  listingId?: string
  customerId?: string
  agent?: string
  minScore?: number
}

export const matchListQuery = (filter: MatchFilter) =>
  queryOptions({
    queryKey: ['matches', filter],
    queryFn: async () => {
      const { data } = await api.GET('/matches', { params: { query: { ...filter, q: filter.q || undefined } } })
      if (!data) throw new Error('Eşleşmeler yüklenemedi')
      return data
    },
  })
