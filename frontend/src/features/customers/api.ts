import { infiniteQueryOptions, queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { ProjectCategory } from '@/features/projects/format'
import type { Temperature } from './format'

export type CustomerSearch = {
  q?: string
  temperature?: Temperature[]
  tag?: string
  projectCategory?: ProjectCategory
  minScore?: number
}

const PAGE_SIZE = 30

export const customerListQuery = (search: CustomerSearch) =>
  infiniteQueryOptions({
    queryKey: ['customers', 'list', search],
    initialPageParam: 0,
    queryFn: async ({ pageParam }) => {
      const { data } = await api.GET('/customers', {
        params: {
          query: {
            q: search.q || undefined,
            temperature: search.temperature?.length ? search.temperature : undefined,
            tag: search.tag || undefined,
            projectCategory: search.projectCategory,
            minScore: search.minScore,
            page: pageParam,
            size: PAGE_SIZE,
          },
        },
      })
      if (!data) throw new Error('Müşteriler yüklenemedi')
      return data
    },
    getNextPageParam: (last) => ((last.page + 1) * last.size < last.total ? last.page + 1 : undefined),
  })

export const customerQuery = (id: string) =>
  queryOptions({
    queryKey: ['customers', 'detail', id],
    queryFn: async () => {
      const { data, response } = await api.GET('/customers/{id}', { params: { path: { id } } })
      if (response.status === 404) return null
      if (!data) throw new Error('Müşteri yüklenemedi')
      return data
    },
  })

export const interactionsQuery = (customerId: string) =>
  queryOptions({
    queryKey: ['customers', 'detail', customerId, 'interactions'],
    // poll while a voice note is being transcribed
    refetchInterval: (query) =>
      query.state.data?.some((i) => i.transcriptStatus === 'PENDING') ? 3000 : false,
    queryFn: async () => {
      const { data } = await api.GET('/customers/{customerId}/interactions', {
        params: { path: { customerId } },
      })
      if (!data) throw new Error('Geçmiş yüklenemedi')
      return data
    },
  })

export const tagsQuery = queryOptions({
  queryKey: ['customers', 'tags'],
  queryFn: async () => {
    const { data } = await api.GET('/customers/tags')
    return data ?? []
  },
  staleTime: 60_000,
})
