import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type Office = components['schemas']['OfficeResponse']
export type OfficeInput = components['schemas']['OfficeRequest']
export type Plan = OfficeInput['plan']

export const PLANS: Plan[] = ['TRIAL', 'STANDARD', 'PRO']

export const planLabel: Record<Plan, string> = {
  TRIAL: 'Deneme',
  STANDARD: 'Standart',
  PRO: 'Pro',
}

export const officesQuery = queryOptions({
  queryKey: ['platform', 'offices'],
  queryFn: async () => {
    const { data } = await api.GET('/platform/offices')
    if (!data) throw new Error('Ofisler yüklenemedi')
    return data
  },
})

export const officeUsersQuery = (officeId: string) =>
  queryOptions({
    queryKey: ['platform', 'offices', officeId, 'users'],
    queryFn: async () => {
      const { data, response } = await api.GET('/platform/offices/{id}/users', { params: { path: { id: officeId } } })
      if (response.status === 404) return null
      if (!data) throw new Error('Kullanıcılar yüklenemedi')
      return data
    },
  })

export const officeUsageQuery = queryOptions({
  queryKey: ['office', 'usage'],
  queryFn: async () => {
    const { data } = await api.GET('/office/usage')
    if (!data) throw new Error('Kullanım yüklenemedi')
    return data
  },
})
