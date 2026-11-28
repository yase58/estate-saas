import { queryOptions, useQuery } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type Me = components['schemas']['MeResponse']
export type Role = Me['role']

/** The logged-in user, or null when there is no valid session. */
export const meQuery = queryOptions({
  queryKey: ['me'],
  queryFn: async (): Promise<Me | null> => {
    const { data, response } = await api.GET('/auth/me')
    if (response.status === 401) return null
    if (!data) throw new Error('Oturum bilgisi alınamadı')
    return data
  },
  staleTime: 5 * 60 * 1000,
})

export function useMe(): Me {
  const { data } = useQuery(meQuery)
  if (!data) throw new Error('useMe used outside an authenticated route')
  return data
}

export const isOfficeAdmin = (role: Role | undefined) => role === 'TENANT_ADMIN' || role === 'SUPER_ADMIN'

export const roleLabel: Record<Role, string> = {
  SUPER_ADMIN: 'Platform yöneticisi',
  TENANT_ADMIN: 'Ofis yöneticisi',
  AGENT: 'Danışman',
}
