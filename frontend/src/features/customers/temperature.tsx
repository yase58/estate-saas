import { cn } from '@/lib/utils'
import { temperatureBg, temperatureLabel, temperatureText, type Temperature } from './format'

/** Small dot + label, e.g. in lists and the detail header. */
export function TemperatureLabel({ value, className }: { value: Temperature; className?: string }) {
  return (
    <span className={cn('inline-flex items-center gap-1.5 text-sm font-medium', temperatureText[value], className)}>
      <span className={cn('size-2 rounded-full', temperatureBg[value])} aria-hidden="true" />
      {temperatureLabel[value]}
    </span>
  )
}

/**
 * The heat score: the one loud element of a customer (docs/design.md). The number is set in the display face and
 * tinted with the temperature; the bar shows it on the 0–100 scale.
 */
export function HeatScore({
  score,
  temperature,
  size = 'md',
}: {
  score: number
  temperature: Temperature
  size?: 'md' | 'lg'
}) {
  return (
    <span className="flex flex-col items-end gap-1" aria-label={`Puan ${score} / 100`}>
      <span
        className={cn(
          'font-heading leading-none font-bold tabular-nums',
          temperatureText[temperature],
          size === 'lg' ? 'text-5xl' : 'text-2xl',
        )}
      >
        {score}
      </span>
      <span className={cn('h-1 overflow-hidden rounded-full bg-muted', size === 'lg' ? 'w-20' : 'w-10')} aria-hidden="true">
        <span className={cn('block h-full rounded-full', temperatureBg[temperature])} style={{ width: `${score}%` }} />
      </span>
    </span>
  )
}
