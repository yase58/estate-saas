import { infiniteQueryOptions, queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { DealType, ListingStatus, PropertyType } from './format'

export type ListingSearch = {
  q?: string
  dealType?: DealType
  propertyType?: PropertyType
  status?: ListingStatus
  mine?: boolean
}

const PAGE_SIZE = 20

export const listingListQuery = (search: ListingSearch) =>
  infiniteQueryOptions({
    queryKey: ['listings', 'list', search],
    initialPageParam: 0,
    queryFn: async ({ pageParam }) => {
      const { data } = await api.GET('/listings', {
        params: { query: { ...search, q: search.q || undefined, page: pageParam, size: PAGE_SIZE } },
      })
      if (!data) throw new Error('İlanlar yüklenemedi')
      return data
    },
    getNextPageParam: (last) => ((last.page + 1) * last.size < last.total ? last.page + 1 : undefined),
  })

export const listingQuery = (id: string) =>
  queryOptions({
    queryKey: ['listings', 'detail', id],
    queryFn: async () => {
      const { data, response } = await api.GET('/listings/{id}', { params: { path: { id } } })
      if (response.status === 404) return null
      if (!data) throw new Error('İlan yüklenemedi')
      return data
    },
  })
