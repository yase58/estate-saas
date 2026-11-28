import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'

export const pitchTemplatesQuery = queryOptions({
  queryKey: ['pitch-templates'],
  queryFn: async () => {
    const { data } = await api.GET('/pitch-templates')
    if (!data) throw new Error('Şablonlar yüklenemedi')
    return data
  },
})

export const pitchQuery = (projectId: string, templateId?: string) =>
  queryOptions({
    queryKey: ['projects', 'detail', projectId, 'pitch', templateId ?? 'default'],
    queryFn: async () => {
      const { data } = await api.GET('/projects/{id}/pitch', {
        params: { path: { id: projectId }, query: { templateId } },
      })
      if (!data) throw new Error('Tanıtım metni oluşturulamadı')
      return data
    },
  })

/** Placeholders a template may use, with what they become (shown in the template editor). */
export const PLACEHOLDERS: { key: string; label: string }[] = [
  { key: 'project_name', label: 'Proje adı' },
  { key: 'location', label: 'Konum' },
  { key: 'price_range', label: 'Fiyat aralığı' },
  { key: 'room_types', label: 'Oda tipleri' },
  { key: 'payment_plan', label: 'Ödeme planı' },
  { key: 'delivery', label: 'Teslim tarihi' },
  { key: 'highlights', label: 'Öne çıkanlar (madde madde)' },
  { key: 'agent_name', label: 'Sizin adınız' },
]
