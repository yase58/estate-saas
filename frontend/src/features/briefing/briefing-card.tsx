import { useEffect, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { BellIcon, BellOffIcon, PhoneIcon, SunriseIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Spinner } from '@/components/ui/spinner'
import { formatPhone } from '@/features/customers/format'
import { TemperatureLabel } from '@/features/customers/temperature'
import { briefingQuery } from './api'
import { disablePush, enablePush, pushSupported, thisBrowserSubscribed } from './push'

/**
 * The morning summary on top of the tasks: hot customers going cold and new matches. Today's and overdue tasks
 * are the list right below, so they are only counted here.
 */
export function BriefingCard() {
  const { data } = useQuery(briefingQuery)
  if (!data) return null
  const matchCount = data.newMatchTotal
  if (!data.coolingTotal && !matchCount) return <PushToggle />

  return (
    <section className="flex flex-col gap-4 rounded-xl border bg-card p-4" aria-labelledby="briefing-title">
      <div className="flex items-center gap-2">
        <SunriseIcon className="size-5 text-muted-foreground" aria-hidden="true" />
        <h2 id="briefing-title" className="font-semibold">
          Sabah özeti
        </h2>
      </div>
      {data.cooling.length > 0 && (
        <div className="flex flex-col gap-2">
          <p className="text-sm text-muted-foreground">
            {data.coolingAfterDays} günden uzun süredir aranmayan {data.coolingTotal} sıcak müşteri
            {data.coolingTotal > data.cooling.length && `, ilk ${data.cooling.length} tanesi`}
          </p>
          <ul className="flex flex-col divide-y">
            {data.cooling.map((c) => (
              <li key={c.id} className="flex items-center gap-3 py-2">
                <div className="flex min-w-0 flex-1 flex-col">
                  <Link to="/customers/$customerId" params={{ customerId: c.id }} className="truncate font-medium hover:underline">
                    {c.fullName}
                  </Link>
                  <span className="flex items-center gap-2 text-sm text-muted-foreground">
                    <TemperatureLabel value={c.temperature} />
                    {c.days} gündür görüşülmedi
                  </span>
                </div>
                {c.phone && (
                  <Button asChild size="sm" variant="outline">
                    <a href={`tel:${c.phone}`} aria-label={`${c.fullName}: ${formatPhone(c.phone)} ara`}>
                      <PhoneIcon data-icon="inline-start" />
                      Ara
                    </a>
                  </Button>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}
      {matchCount > 0 && (
        <Button asChild variant="secondary" className="self-start">
          <Link to="/matches" search={{ status: 'NEW' }}>
            {matchCount} yeni eşleşme
          </Link>
        </Button>
      )}
      <PushToggle inline />
    </section>
  )
}

/** Turns the morning push on or off for this browser. */
function PushToggle({ inline = false }: { inline?: boolean }) {
  const queryClient = useQueryClient()
  const [on, setOn] = useState<boolean | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    void thisBrowserSubscribed().then(setOn)
  }, [])

  if (!pushSupported() || on === null) return null

  async function toggle() {
    setBusy(true)
    try {
      if (on) {
        await disablePush()
        setOn(false)
        toast.success('Bu cihazda bildirimler kapandı')
      } else {
        const { data } = await api.GET('/push')
        const problem = data ? await enablePush(data.publicKey) : 'Bildirim ayarı alınamadı.'
        if (problem) {
          toast.error(problem)
        } else {
          setOn(true)
          await api.POST('/push/test')
          toast.success('Bildirimler açık; sabah özeti her gün 08:00’de gelir')
        }
      }
    } finally {
      setBusy(false)
      void queryClient.invalidateQueries({ queryKey: ['briefing'] })
    }
  }

  return (
    <div className={inline ? 'flex flex-wrap items-center gap-2 border-t pt-3' : 'flex flex-wrap items-center gap-2'}>
      <p className="flex-1 text-sm text-muted-foreground">
        {on ? 'Sabah özeti bu cihaza bildirim olarak geliyor.' : 'Sabah özetini her gün 08:00’de bildirim olarak alın.'}
      </p>
      <Button size="sm" variant="outline" onClick={() => void toggle()} disabled={busy}>
        {busy ? <Spinner data-icon="inline-start" /> : on ? <BellOffIcon data-icon="inline-start" /> : <BellIcon data-icon="inline-start" />}
        {on ? 'Bildirimleri kapat' : 'Bildirimleri aç'}
      </Button>
    </div>
  )
}
