import { queryOptions, type QueryClient } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type Task = components['schemas']['TaskResponse']

export const agendaQuery = queryOptions({
  queryKey: ['tasks', 'agenda'],
  queryFn: async () => {
    const { data } = await api.GET('/tasks/agenda')
    if (!data) throw new Error('Görevler yüklenemedi')
    return data
  },
  refetchInterval: 60_000,
})

export const customerTasksQuery = (customerId: string) =>
  queryOptions({
    queryKey: ['tasks', 'customer', customerId],
    queryFn: async () => {
      const { data } = await api.GET('/customers/{customerId}/tasks', { params: { path: { customerId } } })
      if (!data) throw new Error('Görevler yüklenemedi')
      return data
    },
  })

export const refreshTasks = (queryClient: QueryClient) => queryClient.invalidateQueries({ queryKey: ['tasks'] })
