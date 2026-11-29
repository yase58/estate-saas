import { Field, FieldDescription, FieldGroup, FieldLabel, FieldLegend, FieldSet } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { PLANS, planLabel, type OfficeInput, type Plan } from './api'

/** Office name, plan and quotas; an empty quota means unlimited. */
export function OfficeFields({ value, onChange }: { value: OfficeInput; onChange: (v: OfficeInput) => void }) {
  const quota = (key: 'maxUsers' | 'maxStorageMb' | 'maxSttMinutes', label: string, unit: string) => (
    <Field>
      <FieldLabel htmlFor={`office-${key}`}>{label}</FieldLabel>
      <Input
        id={`office-${key}`}
        type="number"
        inputMode="numeric"
        min={key === 'maxSttMinutes' ? 0 : 1}
        placeholder="Sınırsız"
        value={value[key] ?? ''}
        onChange={(e) => onChange({ ...value, [key]: e.target.value === '' ? undefined : Number(e.target.value) })}
      />
      <FieldDescription>{unit}</FieldDescription>
    </Field>
  )
  return (
    <FieldGroup>
      <Field>
        <FieldLabel htmlFor="office-name">Ofis adı</FieldLabel>
        <Input id="office-name" maxLength={120} value={value.name} onChange={(e) => onChange({ ...value, name: e.target.value })} />
      </Field>
      <Field>
        <FieldLabel>Paket</FieldLabel>
        <ToggleGroup
          type="single"
          variant="outline"
          value={value.plan}
          onValueChange={(v) => v && onChange({ ...value, plan: v as Plan })}
          className="w-full"
        >
          {PLANS.map((p) => (
            <ToggleGroupItem key={p} value={p} className="flex-1">
              {planLabel[p]}
            </ToggleGroupItem>
          ))}
        </ToggleGroup>
      </Field>
      <FieldSet>
        <FieldLegend variant="label">Kotalar</FieldLegend>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          {quota('maxUsers', 'Kullanıcı', 'aktif kişi')}
          {quota('maxStorageMb', 'Depolama', 'MB, görsel ve ses dosyaları')}
          {quota('maxSttMinutes', 'Ses çevirme', 'dakika, her ay')}
        </div>
      </FieldSet>
    </FieldGroup>
  )
}
