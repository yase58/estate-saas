import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type TeamMember = components['schemas']['UserResponse']

export const teamQuery = queryOptions({
  queryKey: ['users'],
  queryFn: async () => {
    const { data } = await api.GET('/users')
    if (!data) throw new Error('Ekip listesi yüklenemedi')
    return data
  },
})
