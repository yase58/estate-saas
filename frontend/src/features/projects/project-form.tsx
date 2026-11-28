import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel, FieldLegend, FieldSet } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from '@/components/ui/input-group'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { formatAmount, parseAmount } from '@/features/customers/format'
import { CATEGORIES, categoryLabel, type Project, type ProjectInput } from './format'

const ROOM_TYPES = ['1+0', '1+1', '2+1', '3+1', '4+1', '5+1', '6+1']

const amount = z.string().refine((s) => s.trim() === '' || (parseAmount(s) ?? 0) < 1e13, 'Tutar çok büyük')

const schema = z
  .object({
    name: z.string().trim().min(1, 'Proje adını girin').max(60, 'En fazla 60 karakter'),
    category: z.enum(['RESIDENTIAL', 'COMMERCIAL', 'MIXED', 'VILLA', 'LAND']),
    location: z.string().max(300),
    roomTypes: z.array(z.string()).max(20),
    priceMin: amount,
    priceMax: amount,
    paymentPlan: z.string().max(2000),
    deliveryDate: z.string(),
    highlights: z.string().max(5000),
  })
  .refine(
    (v) => {
      const min = parseAmount(v.priceMin)
      const max = parseAmount(v.priceMax)
      return min == null || max == null || min <= max
    },
    { path: ['priceMax'], message: 'En yüksek fiyat en düşükten küçük olamaz' },
  )

type Values = z.infer<typeof schema>

function toValues(p?: Project): Values {
  return {
    name: p?.name ?? '',
    category: p?.category ?? 'RESIDENTIAL',
    location: p?.location ?? '',
    roomTypes: p?.roomTypes ?? [],
    priceMin: formatAmount(p?.priceMin),
    priceMax: formatAmount(p?.priceMax),
    paymentPlan: p?.paymentPlan ?? '',
    deliveryDate: p?.deliveryDate ?? '',
    highlights: p?.highlights ?? '',
  }
}

function toRequest(v: Values): ProjectInput {
  return {
    name: v.name.trim(),
    category: v.category,
    location: v.location.trim() || undefined,
    roomTypes: v.roomTypes,
    priceMin: parseAmount(v.priceMin),
    priceMax: parseAmount(v.priceMax),
    paymentPlan: v.paymentPlan.trim() || undefined,
    deliveryDate: v.deliveryDate || undefined,
    highlights: v.highlights.trim() || undefined,
  }
}

/** Create/edit form of a project; the description and the gallery are edited on the project page. */
export function ProjectForm({
  project,
  submitLabel,
  onSubmit,
}: {
  project?: Project
  submitLabel: string
  onSubmit: (request: ProjectInput) => Promise<void>
}) {
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: toValues(project) })
  const { errors, isSubmitting } = form.formState
  const roomOptions = [...ROOM_TYPES, ...(project?.roomTypes ?? []).filter((t) => !ROOM_TYPES.includes(t))]

  return (
    <form onSubmit={form.handleSubmit((v) => onSubmit(toRequest(v)))} noValidate className="flex flex-col gap-8">
      <FieldGroup>
        <Field data-invalid={!!errors.name || undefined}>
          <FieldLabel htmlFor="name">Proje adı</FieldLabel>
          <Input id="name" autoComplete="off" aria-invalid={!!errors.name} {...form.register('name')} />
          <FieldDescription>Müşteri kartlarında etiket olarak da bu ad kullanılır.</FieldDescription>
          <FieldError errors={[errors.name]} />
        </Field>
        <Controller
          control={form.control}
          name="category"
          render={({ field }) => (
            <Field>
              <FieldLabel>Kategori</FieldLabel>
              <ToggleGroup
                type="single"
                variant="outline"
                value={field.value}
                onValueChange={(v) => v && field.onChange(v)}
                className="flex-wrap justify-start"
                aria-label="Kategori"
              >
                {CATEGORIES.map((c) => (
                  <ToggleGroupItem key={c} value={c}>
                    {categoryLabel[c]}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            </Field>
          )}
        />
        <Field>
          <FieldLabel htmlFor="location">Konum</FieldLabel>
          <Input id="location" placeholder="İncek, Gölbaşı / Ankara" {...form.register('location')} />
        </Field>
      </FieldGroup>

      <FieldSet>
        <FieldLegend>Daireler ve fiyat</FieldLegend>
        <Controller
          control={form.control}
          name="roomTypes"
          render={({ field }) => (
            <Field>
              <FieldLabel>Oda tipleri</FieldLabel>
              <ToggleGroup
                type="multiple"
                variant="outline"
                value={field.value}
                onValueChange={field.onChange}
                className="flex-wrap justify-start"
                aria-label="Oda tipleri"
              >
                {roomOptions.map((t) => (
                  <ToggleGroupItem key={t} value={t} className="tabular-nums">
                    {t}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            </Field>
          )}
        />
        <div className="grid grid-cols-2 gap-3">
          {(['priceMin', 'priceMax'] as const).map((name) => (
            <Field key={name} data-invalid={!!errors[name] || undefined}>
              <FieldLabel htmlFor={name}>{name === 'priceMin' ? 'En düşük fiyat' : 'En yüksek fiyat'}</FieldLabel>
              <Controller
                control={form.control}
                name={name}
                render={({ field }) => (
                  <InputGroup>
                    <InputGroupInput
                      id={name}
                      inputMode="numeric"
                      autoComplete="off"
                      aria-invalid={!!errors[name]}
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
        <Field>
          <FieldLabel htmlFor="paymentPlan">Ödeme planı</FieldLabel>
          <Textarea
            id="paymentPlan"
            rows={3}
            placeholder="%30 peşin, kalanı 24 ay faizsiz"
            {...form.register('paymentPlan')}
          />
        </Field>
        <Field>
          <FieldLabel htmlFor="deliveryDate">Teslim tarihi</FieldLabel>
          <Input id="deliveryDate" type="date" className="w-auto" {...form.register('deliveryDate')} />
        </Field>
      </FieldSet>

      <Field>
        <FieldLabel htmlFor="highlights">Öne çıkanlar</FieldLabel>
        <Textarea
          id="highlights"
          rows={5}
          placeholder={'Her satıra bir özellik:\nKapalı otopark\nAçık ve kapalı havuz'}
          {...form.register('highlights')}
        />
      </Field>

      <Button type="submit" size="lg" className="h-11" disabled={isSubmitting}>
        {isSubmitting && <Spinner data-icon="inline-start" />}
        {submitLabel}
      </Button>
    </form>
  )
}
