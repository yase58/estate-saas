import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { InquiryStatus } from './format'

export const inquiryListQuery = (filter: { customerId?: string; status?: InquiryStatus }) =>
  queryOptions({
    queryKey: ['inquiries', 'list', filter],
    queryFn: async () => {
      const { data } = await api.GET('/inquiries', { params: { query: filter } })
      if (!data) throw new Error('Talepler yüklenemedi')
      return data
    },
  })

export const inquiryQuery = (id: string) =>
  queryOptions({
    queryKey: ['inquiries', 'detail', id],
    queryFn: async () => {
      const { data, response } = await api.GET('/inquiries/{id}', { params: { path: { id } } })
      if (response.status === 404) return null
      if (!data) throw new Error('Talep yüklenemedi')
      return data
    },
  })
