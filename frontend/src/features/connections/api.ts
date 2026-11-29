import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type CalendarFeed = components['schemas']['CalendarFeedResponse']
export type WhatsAppConnection = components['schemas']['WhatsAppConnectionResponse']

export const calendarFeedQuery = queryOptions({
  queryKey: ['connections', 'calendar'],
  queryFn: async () => {
    const { data } = await api.GET('/calendar/feed')
    if (!data) throw new Error('Takvim bağlantısı yüklenemedi')
    return data
  },
})

export const whatsAppConnectionQuery = queryOptions({
  queryKey: ['connections', 'whatsapp'],
  queryFn: async () => {
    const { data } = await api.GET('/whatsapp/connection')
    if (!data) throw new Error('WhatsApp bağlantısı yüklenemedi')
    return data
  },
})

/** Absolute URL of an API path, on the origin the user opened the app on. */
export const absoluteUrl = (path: string) => `${window.location.origin}${path}`
