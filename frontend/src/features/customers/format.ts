import type { components } from '@/api/schema'

export type Customer = components['schemas']['CustomerResponse']
export type CustomerInput = components['schemas']['CustomerRequest']
export type Temperature = Customer['temperature']
export type Interaction = components['schemas']['InteractionResponse']
export type InteractionSource = Interaction['source']

export const TEMPERATURES: Temperature[] = ['HOT', 'WARM', 'POSITIVE', 'COLD', 'PASSIVE']

export const temperatureLabel: Record<Temperature, string> = {
  COLD: 'Soğuk',
  WARM: 'Ilık',
  HOT: 'Sıcak',
  POSITIVE: 'Olumlu',
  PASSIVE: 'Pasif',
}

/** Background / text classes from the temperature tokens (docs/design.md). */
export const temperatureBg: Record<Temperature, string> = {
  COLD: 'bg-temp-cold',
  WARM: 'bg-temp-warm',
  HOT: 'bg-temp-hot',
  POSITIVE: 'bg-temp-positive',
  PASSIVE: 'bg-temp-passive',
}

export const temperatureText: Record<Temperature, string> = {
  COLD: 'text-temp-cold',
  WARM: 'text-temp-warm',
  HOT: 'text-temp-hot',
  POSITIVE: 'text-temp-positive',
  PASSIVE: 'text-temp-passive',
}

export const sourceLabel: Record<InteractionSource, string> = {
  TEXT: 'Not',
  VOICE: 'Sesli not',
  CALL: 'Arama',
  MEETING: 'Görüşme',
  WHATSAPP: 'WhatsApp',
  IMPORT: 'İçe aktarım',
}

const TIME_ZONE = 'Europe/Istanbul'

const money = new Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY', maximumFractionDigits: 0 })
const plain = new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 0 })

export function formatTRY(value: number | null | undefined): string {
  return value == null ? '' : money.format(value)
}

/** Thousands-separated number without currency, for inputs ("3.500.000"). */
export function formatAmount(value: number | null | undefined): string {
  return value == null ? '' : plain.format(value)
}

/** "3.500.000", "3500000 TL" -> 3500000; empty -> undefined. */
export function parseAmount(text: string): number | undefined {
  const digits = text.replace(/[^\d]/g, '')
  return digits ? Number(digits) : undefined
}

export function formatBudget(min: number | null, max: number | null): string {
  if (min != null && max != null) return min === max ? formatTRY(min) : `${formatTRY(min)} – ${formatTRY(max)}`
  if (min != null) return `${formatTRY(min)} ve üzeri`
  if (max != null) return `${formatTRY(max)}'ye kadar`
  return ''
}

/** +905321234567 -> "0532 123 45 67"; other countries stay in E.164. */
export function formatPhone(e164: string | null | undefined): string {
  if (!e164) return ''
  const m = /^\+90(\d{3})(\d{3})(\d{2})(\d{2})$/.exec(e164)
  return m ? `0${m[1]} ${m[2]} ${m[3]} ${m[4]}` : e164
}

/** wa.me link for a phone number in E.164. */
export function whatsappLink(e164: string): string {
  return `https://wa.me/${e164.replace(/^\+/, '')}`
}

const dateTime = new Intl.DateTimeFormat('tr-TR', {
  timeZone: TIME_ZONE,
  day: 'numeric',
  month: 'long',
  hour: '2-digit',
  minute: '2-digit',
})
const dateTimeWithYear = new Intl.DateTimeFormat('tr-TR', {
  timeZone: TIME_ZONE,
  day: 'numeric',
  month: 'long',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})
const dayKey = new Intl.DateTimeFormat('en-CA', { timeZone: TIME_ZONE })

export function formatDateTime(iso: string): string {
  const date = new Date(iso)
  const sameYear = dayKey.format(date).slice(0, 4) === dayKey.format(new Date()).slice(0, 4)
  return (sameYear ? dateTime : dateTimeWithYear).format(date)
}

/** "bugün", "dün", "3 gün önce" … relative to Istanbul calendar days. */
export function formatLastContact(iso: string | null): string {
  if (!iso) return 'Henüz görüşülmedi'
  const days = Math.round(
    (Date.parse(dayKey.format(new Date())) - Date.parse(dayKey.format(new Date(iso)))) / 86_400_000,
  )
  if (days <= 0) return 'Bugün görüşüldü'
  if (days === 1) return 'Dün görüşüldü'
  if (days < 30) return `${days} gün önce görüşüldü`
  return `${formatDateTime(iso)} tarihinde görüşüldü`
}
