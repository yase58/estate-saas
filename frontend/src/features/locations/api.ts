import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'

export const provincesQuery = queryOptions({
  queryKey: ['locations', 'provinces'],
  staleTime: Infinity,
  queryFn: async () => {
    const { data } = await api.GET('/locations/provinces')
    if (!data) throw new Error('İller yüklenemedi')
    return data
  },
})

export const districtsQuery = (provinceId: number | undefined) =>
  queryOptions({
    queryKey: ['locations', 'districts', provinceId],
    enabled: provinceId != null,
    staleTime: Infinity,
    queryFn: async () => {
      const { data } = await api.GET('/locations/provinces/{id}/districts', { params: { path: { id: provinceId! } } })
      if (!data) throw new Error('İlçeler yüklenemedi')
      return data
    },
  })

export const neighbourhoodsQuery = (districtId: number) =>
  queryOptions({
    queryKey: ['locations', 'neighbourhoods', districtId],
    staleTime: 60_000,
    queryFn: async () => {
      const { data } = await api.GET('/locations/districts/{id}/neighbourhoods', { params: { path: { id: districtId } } })
      if (!data) throw new Error('Mahalleler yüklenemedi')
      return data
    },
  })
