/**
 * Business time is Europe/Istanbul (UTC+03:00 all year since 2016, no DST), independent of the device's time zone.
 */
const OFFSET = '+03:00'
const ZONE = 'Europe/Istanbul'

const partsFormat = new Intl.DateTimeFormat('en-CA', {
  timeZone: ZONE,
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})

type Parts = { year: number; month: number; day: number; hour: number; minute: number }

function istanbulParts(date: Date): Parts {
  const p = Object.fromEntries(partsFormat.formatToParts(date).map((x) => [x.type, x.value]))
  return { year: +p.year, month: +p.month, day: +p.day, hour: +p.hour, minute: +p.minute }
}

const pad = (n: number) => String(n).padStart(2, '0')

/** The instant of a wall-clock time in Istanbul; day overflow (32 Ocak) rolls over correctly. */
function atIstanbul(year: number, month: number, day: number, hour: number, minute: number): Date {
  const base = new Date(Date.UTC(year, month - 1, day, hour, minute) - 3 * 3600_000)
  return base
}

export function addDaysAt(days: number, hour: number, minute = 0, from = new Date()): Date {
  const p = istanbulParts(from)
  return atIstanbul(p.year, p.month, p.day + days, hour, minute)
}

/** Quick due-date choices for a follow-up (#5). */
export function quickDue(option: 'tomorrow' | 'tomorrow10' | 'nextWeek' | 'inOneHour', from = new Date()): Date {
  const p = istanbulParts(from)
  switch (option) {
    case 'tomorrow': {
      // same time of day tomorrow, rounded up to the next half hour
      const minutes = Math.ceil((p.hour * 60 + p.minute) / 30) * 30
      return atIstanbul(p.year, p.month, p.day + 1, Math.floor(minutes / 60), minutes % 60)
    }
    case 'tomorrow10':
      return atIstanbul(p.year, p.month, p.day + 1, 10, 0)
    case 'nextWeek':
      return atIstanbul(p.year, p.month, p.day + 7, 10, 0)
    case 'inOneHour':
      return new Date(from.getTime() + 3600_000)
  }
}

/** Value for <input type="datetime-local"> showing Istanbul wall-clock time. */
export function toLocalInput(date: Date): string {
  const p = istanbulParts(date)
  return `${p.year}-${pad(p.month)}-${pad(p.day)}T${pad(p.hour)}:${pad(p.minute)}`
}

/** Parses a datetime-local value as Istanbul time. */
export function fromLocalInput(value: string): Date | null {
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(value)) return null
  const date = new Date(`${value}:00${OFFSET}`)
  return Number.isNaN(date.getTime()) ? null : date
}

const timeFormat = new Intl.DateTimeFormat('tr-TR', { timeZone: ZONE, hour: '2-digit', minute: '2-digit' })
const dayTimeFormat = new Intl.DateTimeFormat('tr-TR', {
  timeZone: ZONE,
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
})

export const formatTime = (iso: string) => timeFormat.format(new Date(iso))
export const formatDayTime = (iso: string) => dayTimeFormat.format(new Date(iso))
