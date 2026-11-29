import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type Briefing = components['schemas']['BriefingResponse']

export const briefingQuery = queryOptions({
  queryKey: ['briefing'],
  queryFn: async () => {
    const { data } = await api.GET('/briefing')
    if (!data) throw new Error('Özet yüklenemedi')
    return data
  },
})
