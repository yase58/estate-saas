import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { cn } from '@/lib/utils'
import { Button } from '@/components/ui/button'
import { Field, FieldLabel } from '@/components/ui/field'
import { Slider } from '@/components/ui/slider'
import { Spinner } from '@/components/ui/spinner'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { TEMPERATURES, temperatureBg, temperatureLabel, temperatureText, type Customer, type Temperature } from './format'

/** Temperature + score in one tap after a call (#5); saves only when something changed. */
export function StatusQuickEdit({ customer }: { customer: Customer }) {
  const queryClient = useQueryClient()
  const [temperature, setTemperature] = useState<Temperature>(customer.temperature)
  const [score, setScore] = useState(customer.score)
  const [saving, setSaving] = useState(false)
  const dirty = temperature !== customer.temperature || score !== customer.score

  async function save() {
    setSaving(true)
    const { data, error } = await api.PUT('/customers/{id}/status', {
      params: { path: { id: customer.id } },
      body: { temperature, score },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Durum kaydedilemedi.'))
      return
    }
    queryClient.setQueryData(['customers', 'detail', customer.id], data)
    await queryClient.invalidateQueries({ queryKey: ['customers', 'list'] })
    await queryClient.invalidateQueries({ queryKey: ['tasks'] })
    toast.success('Durum güncellendi')
  }

  return (
    <section className="flex flex-col gap-3 rounded-xl border bg-card p-3" aria-labelledby="status-title">
      <h3 id="status-title" className="font-semibold">
        Durum
      </h3>
      <ToggleGroup
        type="single"
        variant="outline"
        size="sm"
        value={temperature}
        onValueChange={(v) => v && setTemperature(v as Temperature)}
        className="flex-wrap justify-start"
        aria-label="Müşteri durumu"
      >
        {TEMPERATURES.map((t) => (
          <ToggleGroupItem key={t} value={t} className="gap-1.5">
            <span className={cn('size-2 rounded-full', temperatureBg[t])} aria-hidden="true" />
            {temperatureLabel[t]}
          </ToggleGroupItem>
        ))}
      </ToggleGroup>
      <Field>
        <div className="flex items-baseline justify-between">
          <FieldLabel htmlFor={`score-${customer.id}`}>Puan</FieldLabel>
          <span className={cn('font-heading text-2xl font-bold tabular-nums', temperatureText[temperature])}>{score}</span>
        </div>
        <Slider
          id={`score-${customer.id}`}
          min={0}
          max={100}
          step={5}
          value={[score]}
          onValueChange={([v]) => setScore(v ?? score)}
          aria-label="Puan"
        />
      </Field>
      {dirty && (
        <Button size="sm" onClick={() => void save()} disabled={saving} className="self-end">
          {saving && <Spinner data-icon="inline-start" />}
          Durumu kaydet
        </Button>
      )}
    </section>
  )
}
