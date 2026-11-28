import { cn } from '@/lib/utils'

/** Working product name (placeholder until the owner picks one). */
export const APP_NAME = 'Portföy'

/** Wordmark: the name set in the display face, with a roof-pitch mark over the "ö". */
export function Wordmark({ className }: { className?: string }) {
  return (
    <span className={cn('inline-flex items-end gap-1.5 font-heading font-semibold tracking-tight', className)}>
      <svg viewBox="0 0 24 24" aria-hidden="true" className="size-[1em] shrink-0 text-primary">
        <path d="M3 11.5 12 4l9 7.5V20a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z" fill="currentColor" />
      </svg>
      <span>{APP_NAME}</span>
    </span>
  )
}
