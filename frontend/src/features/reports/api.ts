import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type Analytics = components['schemas']['AnalyticsResponse']
export type AuditEvent = components['schemas']['AuditEventResponse']

export const analyticsQuery = (agentUserId?: string) =>
  queryOptions({
    queryKey: ['analytics', agentUserId ?? 'all'],
    queryFn: async () => {
      const { data } = await api.GET('/analytics', { params: { query: { agentUserId } } })
      if (!data) throw new Error('Raporlar yüklenemedi')
      return data
    },
  })

export const budgetLabel: Record<string, string> = {
  '0-2M': '2 milyona kadar',
  '2-5M': '2–5 milyon',
  '5-10M': '5–10 milyon',
  '10-20M': '10–20 milyon',
  '20M+': '20 milyon üstü',
  NONE: 'Belirtilmemiş',
}

export const auditLabel: Record<AuditEvent['action'], string> = {
  EXPORT: 'Dışa aktarma',
  CUSTOMER_DELETED: 'Müşteri silme',
  CUSTOMERS_MERGED: 'Müşteri birleştirme',
  CONTACTS_IMPORTED: 'Rehber aktarımı',
  CHAT_IMPORTED: 'WhatsApp aktarımı',
  CONTACT_SHARED: 'İletişim paylaşımı',
  USER_CREATED: 'Kullanıcı ekleme',
  USER_CHANGED: 'Kullanıcı değişikliği',
  PASSWORD_RESET: 'Parola sıfırlama',
  OFFICE_CHANGED: 'Ofis ayarı',
}
