import { Progress } from '@/components/ui/progress'
import type { Office } from './api'

function Meter({ label, used, max, unit }: { label: string; used: number; max: number | null; unit: string }) {
  const percent = max ? Math.min(100, Math.round((used / max) * 100)) : 0
  return (
    <div className="flex flex-col gap-1.5">
      <div className="flex items-baseline justify-between gap-2 text-sm">
        <span className="text-muted-foreground">{label}</span>
        <span className="tabular-nums">
          {used.toLocaleString('tr-TR')}
          {max ? ` / ${max.toLocaleString('tr-TR')}` : ''} {unit}
          {!max && <span className="text-muted-foreground"> (sınırsız)</span>}
        </span>
      </div>
      {max ? <Progress value={percent} aria-label={`${label}: yüzde ${percent}`} /> : null}
    </div>
  )
}

/** Users, storage and this month's speech-to-text against the office's plan. */
export function UsageMeters({ office }: { office: Office }) {
  return (
    <div className="flex flex-col gap-3">
      <Meter label="Aktif kullanıcı" used={office.activeUsers} max={office.maxUsers} unit="kişi" />
      <Meter label="Depolama" used={office.storageMb} max={office.maxStorageMb} unit="MB" />
      <Meter label="Bu ay ses çevirme" used={office.sttMinutesThisMonth} max={office.maxSttMinutes} unit="dk" />
    </div>
  )
}
