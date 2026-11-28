import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { ProjectCategory } from './format'

export const projectListQuery = (category?: ProjectCategory) =>
  queryOptions({
    queryKey: ['projects', 'list', category ?? 'all'],
    queryFn: async () => {
      const { data } = await api.GET('/projects', { params: { query: { category } } })
      if (!data) throw new Error('Projeler yüklenemedi')
      return data
    },
  })

export const projectQuery = (id: string) =>
  queryOptions({
    queryKey: ['projects', 'detail', id],
    queryFn: async () => {
      const { data, response } = await api.GET('/projects/{id}', { params: { path: { id } } })
      if (response.status === 404) return null
      if (!data) throw new Error('Proje yüklenemedi')
      return data
    },
  })
