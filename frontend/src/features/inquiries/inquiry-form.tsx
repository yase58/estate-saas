import { Controller, useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { formatAmount, parseAmount } from '@/features/customers/format'
import { DEAL_TYPES, PROPERTY_TYPES, dealTypeLabel, propertyTypeLabel } from '@/features/listings/format'
import { MultiLocationFields } from '@/features/locations/location-fields'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { VisibilityField } from '@/features/pool/visibility-field'
import { Field, FieldError, FieldGroup, FieldLabel, FieldLegend, FieldSet } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from '@/components/ui/input-group'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import type { Inquiry, InquiryInput } from './format'

const ROOM_TYPES = ['1+0', '1+1', '2+1', '3+1', '4+1', '5+1']
const whole = z.string().regex(/^\d{0,7}$/, 'Sayı girin')
const amount = z.string().refine((s) => s.trim() === '' || (parseAmount(s) ?? 0) < 1e13, 'Tutar çok büyük')

const schema = z
  .object({
    dealType: z.enum(['SALE', 'RENT']),
    propertyType: z.enum(['APARTMENT', 'VILLA', 'DETACHED', 'LAND', 'COMMERCIAL']),
    provinceId: z.number().optional(),
    districtIds: z.array(z.number()),
    neighbourhoodIds: z.array(z.string()),
    areaMin: whole,
    areaMax: whole,
    roomTypes: z.array(z.string()),
    budgetMin: amount,
    budgetMax: amount,
    mortgage: z.boolean(),
    tradeIn: z.boolean(),
    urgencyNote: z.string().max(1000),
    status: z.enum(['OPEN', 'CLOSED']),
    visibility: z.enum(['PRIVATE', 'POOL_MASKED', 'POOL_OPEN']),
  })
  .refine((v) => !v.areaMin || !v.areaMax || Number(v.areaMin) <= Number(v.areaMax), {
    path: ['areaMax'],
    message: 'En büyük alan en küçükten küçük olamaz',
  })
  .refine(
    (v) => {
      const min = parseAmount(v.budgetMin)
      const max = parseAmount(v.budgetMax)
      return min == null || max == null || min <= max
    },
    { path: ['budgetMax'], message: 'En yüksek bütçe en düşükten küçük olamaz' },
  )
type Values = z.infer<typeof schema>

const num = (s: string) => (s.trim() === '' ? undefined : Number(s))

function toValues(i?: Inquiry, defaults?: { budgetMin: number | null; budgetMax: number | null }): Values {
  return {
    dealType: i?.dealType ?? 'SALE',
    propertyType: i?.propertyType ?? 'APARTMENT',
    provinceId: i?.provinceId ?? undefined,
    districtIds: i?.districtIds ?? [],
    neighbourhoodIds: i?.neighbourhoodIds ?? [],
    areaMin: i?.areaMin?.toString() ?? '',
    areaMax: i?.areaMax?.toString() ?? '',
    roomTypes: i?.roomTypes ?? [],
    budgetMin: formatAmount(i ? i.budgetMin : defaults?.budgetMin),
    budgetMax: formatAmount(i ? i.budgetMax : defaults?.budgetMax),
    mortgage: i?.mortgage ?? false,
    tradeIn: i?.tradeIn ?? false,
    urgencyNote: i?.urgencyNote ?? '',
    status: i?.status ?? 'OPEN',
    visibility: i?.visibility ?? 'PRIVATE',
  }
}

/** Inquiry form; a new inquiry starts from the customer's budget. */
export function InquiryForm({
  customerId,
  inquiry,
  budgetDefaults,
  submitLabel,
  onSubmit,
}: {
  customerId: string
  inquiry?: Inquiry
  budgetDefaults?: { budgetMin: number | null; budgetMax: number | null }
  submitLabel: string
  onSubmit: (request: InquiryInput) => Promise<void>
}) {
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: toValues(inquiry, budgetDefaults) })
  const { errors, isSubmitting } = form.formState
  const [provinceId, districtIds, neighbourhoodIds, dealType] = useWatch({
    control: form.control,
    name: ['provinceId', 'districtIds', 'neighbourhoodIds', 'dealType'],
  })

  function submit(v: Values) {
    return onSubmit({
      customerId,
      dealType: v.dealType,
      propertyType: v.propertyType,
      provinceId: v.provinceId,
      districtIds: v.districtIds,
      neighbourhoodIds: v.neighbourhoodIds,
      areaMin: num(v.areaMin),
      areaMax: num(v.areaMax),
      roomTypes: v.roomTypes,
      budgetMin: parseAmount(v.budgetMin),
      budgetMax: parseAmount(v.budgetMax),
      mortgage: v.mortgage,
      tradeIn: v.tradeIn,
      urgencyNote: v.urgencyNote.trim() || undefined,
      status: v.status,
      visibility: v.visibility,
    })
  }

  return (
    <form onSubmit={form.handleSubmit(submit)} noValidate className="flex flex-col gap-8">
      <FieldGroup>
        <div className="flex flex-wrap gap-3">
          <Controller
            control={form.control}
            name="dealType"
            render={({ field }) => (
              <ToggleGroup type="single" variant="outline" value={field.value} onValueChange={(v) => v && field.onChange(v)} aria-label="Satılık mı kiralık mı">
                {DEAL_TYPES.map((t) => (
                  <ToggleGroupItem key={t} value={t}>
                    {dealTypeLabel[t]}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            )}
          />
          <Controller
            control={form.control}
            name="propertyType"
            render={({ field }) => (
              <ToggleGroup type="single" variant="outline" value={field.value} onValueChange={(v) => v && field.onChange(v)} className="flex-wrap justify-start" aria-label="Emlak tipi">
                {PROPERTY_TYPES.map((t) => (
                  <ToggleGroupItem key={t} value={t}>
                    {propertyTypeLabel[t]}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            )}
          />
        </div>
      </FieldGroup>

      <FieldSet>
        <FieldLegend>Nerede arıyor?</FieldLegend>
        <MultiLocationFields
          provinceId={provinceId}
          districtIds={districtIds}
          neighbourhoodIds={neighbourhoodIds}
          onChange={(v) => {
            form.setValue('provinceId', v.provinceId)
            form.setValue('districtIds', v.districtIds)
            form.setValue('neighbourhoodIds', v.neighbourhoodIds)
          }}
        />
      </FieldSet>

      <FieldSet>
        <FieldLegend>Nasıl bir yer?</FieldLegend>
        <Controller
          control={form.control}
          name="roomTypes"
          render={({ field }) => (
            <Field>
              <FieldLabel>Oda sayısı</FieldLabel>
              <ToggleGroup type="multiple" variant="outline" value={field.value} onValueChange={field.onChange} className="flex-wrap justify-start" aria-label="Oda sayısı">
                {[...ROOM_TYPES, ...field.value.filter((t) => !ROOM_TYPES.includes(t))].map((t) => (
                  <ToggleGroupItem key={t} value={t} className="tabular-nums">
                    {t}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            </Field>
          )}
        />
        <div className="grid grid-cols-2 gap-3">
          {(
            [
              ['areaMin', 'En az m²'],
              ['areaMax', 'En çok m²'],
            ] as const
          ).map(([name, label]) => (
            <Field key={name} data-invalid={!!errors[name] || undefined}>
              <FieldLabel htmlFor={name}>{label}</FieldLabel>
              <Input id={name} inputMode="numeric" aria-invalid={!!errors[name]} {...form.register(name)} />
              <FieldError errors={[errors[name]]} />
            </Field>
          ))}
        </div>
      </FieldSet>

      <FieldSet>
        <FieldLegend>{dealType === 'RENT' ? 'Aylık kira bütçesi' : 'Bütçe'}</FieldLegend>
        <div className="grid grid-cols-2 gap-3">
          {(['budgetMin', 'budgetMax'] as const).map((name) => (
            <Field key={name} data-invalid={!!errors[name] || undefined}>
              <FieldLabel htmlFor={name}>{name === 'budgetMin' ? 'En az' : 'En çok'}</FieldLabel>
              <Controller
                control={form.control}
                name={name}
                render={({ field }) => (
                  <InputGroup>
                    <InputGroupInput
                      id={name}
                      inputMode="numeric"
                      autoComplete="off"
                      value={field.value}
                      onChange={(e) => field.onChange(formatAmount(parseAmount(e.target.value)))}
                      onBlur={field.onBlur}
                    />
                    <InputGroupAddon align="inline-end">
                      <InputGroupText>₺</InputGroupText>
                    </InputGroupAddon>
                  </InputGroup>
                )}
              />
              <FieldError errors={[errors[name]]} />
            </Field>
          ))}
        </div>
        {(
          [
            ['mortgage', 'Kredi kullanacak'],
            ['tradeIn', 'Takas teklif ediyor'],
          ] as const
        ).map(([name, label]) => (
          <Controller
            key={name}
            control={form.control}
            name={name}
            render={({ field }) => (
              <Field orientation="horizontal">
                <Checkbox id={name} checked={field.value} onCheckedChange={(c) => field.onChange(c === true)} />
                <FieldLabel htmlFor={name}>{label}</FieldLabel>
              </Field>
            )}
          />
        ))}
      </FieldSet>

      <FieldGroup>
        <Field>
          <FieldLabel htmlFor="urgencyNote">Aciliyet</FieldLabel>
          <Textarea id="urgencyNote" rows={2} placeholder="Okullar açılmadan taşınmak istiyor" {...form.register('urgencyNote')} />
        </Field>
        {inquiry && (
          <Controller
            control={form.control}
            name="status"
            render={({ field }) => (
              <Field>
                <FieldLabel>Durum</FieldLabel>
                <ToggleGroup type="single" variant="outline" value={field.value} onValueChange={(v) => v && field.onChange(v)} className="justify-start" aria-label="Durum">
                  <ToggleGroupItem value="OPEN">Açık</ToggleGroupItem>
                  <ToggleGroupItem value="CLOSED">Kapandı</ToggleGroupItem>
                </ToggleGroup>
              </Field>
            )}
          />
        )}
      </FieldGroup>

      <Controller
        control={form.control}
        name="visibility"
        render={({ field }) => <VisibilityField kind="inquiry" value={field.value} onChange={field.onChange} />}
      />

      <Button type="submit" size="lg" className="h-11" disabled={isSubmitting}>
        {isSubmitting && <Spinner data-icon="inline-start" />}
        {submitLabel}
      </Button>
    </form>
  )
}
