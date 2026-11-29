import { Controller, useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { z } from 'zod'
import { isOfficeAdmin, useMe } from '@/features/auth/session'
import { teamQuery } from '@/features/team/api'
import { formatAmount, parseAmount } from '@/features/customers/format'
import { SingleLocationFields } from '@/features/locations/location-fields'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { VisibilityField } from '@/features/pool/visibility-field'
import { Field, FieldError, FieldGroup, FieldLabel, FieldLegend, FieldSet } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from '@/components/ui/input-group'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Spinner } from '@/components/ui/spinner'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import {
  DEAL_TYPES,
  DEED_STATUSES,
  FACADES,
  LISTING_STATUSES,
  PROPERTY_TYPES,
  dealTypeLabel,
  deedStatusLabel,
  facadeLabel,
  listingStatusLabel,
  propertyTypeLabel,
  type Listing,
  type ListingInput,
} from './format'

const ROOM_TYPES = ['1+0', '1+1', '2+1', '3+1', '4+1', '5+1']
const NONE = 'none'
const whole = z.string().regex(/^\d{0,7}$/, 'Sayı girin')

const schema = z.object({
  dealType: z.enum(['SALE', 'RENT']),
  propertyType: z.enum(['APARTMENT', 'VILLA', 'DETACHED', 'LAND', 'COMMERCIAL']),
  title: z.string().trim().min(1, 'Başlık girin').max(160),
  status: z.enum(['ACTIVE', 'PASSIVE', 'CLOSED']),
  contactName: z.string().max(160),
  contactPhone: z.string().max(32),
  source: z.string().max(120),
  provinceId: z.number().optional(),
  districtId: z.number().optional(),
  neighbourhoodId: z.string().optional(),
  address: z.string().max(500),
  price: z.string().refine((s) => s.trim() === '' || (parseAmount(s) ?? 0) < 1e13, 'Tutar çok büyük'),
  areaGross: whole,
  areaNet: whole,
  roomType: z.string().max(20),
  floor: z.string().max(40),
  buildingAge: z.string().regex(/^\d{0,3}$/, 'Sayı girin'),
  deedStatus: z.string(),
  facades: z.array(z.enum(['NORTH', 'SOUTH', 'EAST', 'WEST'])),
  mortgageEligible: z.boolean(),
  ownerUserId: z.string(),
  visibility: z.enum(['PRIVATE', 'POOL_MASKED', 'POOL_OPEN']),
})
type Values = z.infer<typeof schema>

const num = (s: string) => (s.trim() === '' ? undefined : Number(s))

function toValues(l?: Listing): Values {
  return {
    dealType: l?.dealType ?? 'SALE',
    propertyType: l?.propertyType ?? 'APARTMENT',
    title: l?.title ?? '',
    status: l?.status ?? 'ACTIVE',
    contactName: l?.contactName ?? '',
    contactPhone: l?.contactPhone ?? '',
    source: l?.source ?? '',
    provinceId: l?.provinceId ?? undefined,
    districtId: l?.districtId ?? undefined,
    neighbourhoodId: l?.neighbourhoodId ?? undefined,
    address: l?.address ?? '',
    price: formatAmount(l?.price),
    areaGross: l?.areaGross?.toString() ?? '',
    areaNet: l?.areaNet?.toString() ?? '',
    roomType: l?.roomType ?? '',
    floor: l?.floor ?? '',
    buildingAge: l?.buildingAge?.toString() ?? '',
    deedStatus: l?.deedStatus ?? NONE,
    facades: l?.facades ?? [],
    mortgageEligible: l?.mortgageEligible ?? false,
    ownerUserId: l?.ownerUserId ?? '',
    visibility: l?.visibility ?? 'PRIVATE',
  }
}

function toRequest(v: Values): ListingInput {
  return {
    dealType: v.dealType,
    propertyType: v.propertyType,
    title: v.title.trim(),
    status: v.status,
    contactName: v.contactName.trim() || undefined,
    contactPhone: v.contactPhone.trim() || undefined,
    source: v.source.trim() || undefined,
    provinceId: v.provinceId,
    districtId: v.districtId,
    neighbourhoodId: v.neighbourhoodId,
    address: v.address.trim() || undefined,
    price: parseAmount(v.price),
    areaGross: num(v.areaGross),
    areaNet: num(v.areaNet),
    roomType: v.roomType || undefined,
    floor: v.floor.trim() || undefined,
    buildingAge: num(v.buildingAge),
    deedStatus: v.deedStatus === NONE ? undefined : (v.deedStatus as ListingInput['deedStatus']),
    facades: v.facades,
    mortgageEligible: v.mortgageEligible,
    ownerUserId: v.ownerUserId || undefined,
    visibility: v.visibility,
  }
}

export function ListingForm({
  listing,
  submitLabel,
  onSubmit,
}: {
  listing?: Listing
  submitLabel: string
  onSubmit: (request: ListingInput) => Promise<void>
}) {
  const me = useMe()
  const admin = isOfficeAdmin(me.role)
  const { data: team = [] } = useQuery({ ...teamQuery, enabled: admin })
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: toValues(listing) })
  const { errors, isSubmitting } = form.formState
  const [provinceId, districtId, neighbourhoodId, dealType] = useWatch({
    control: form.control,
    name: ['provinceId', 'districtId', 'neighbourhoodId', 'dealType'],
  })

  return (
    <form onSubmit={form.handleSubmit((v) => onSubmit(toRequest(v)))} noValidate className="flex flex-col gap-8">
      <FieldGroup>
        <div className="flex flex-wrap gap-3">
          <Controller
            control={form.control}
            name="dealType"
            render={({ field }) => (
              <ToggleGroup
                type="single"
                variant="outline"
                value={field.value}
                onValueChange={(v) => v && field.onChange(v)}
                aria-label="İlan türü"
              >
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
              <ToggleGroup
                type="single"
                variant="outline"
                value={field.value}
                onValueChange={(v) => v && field.onChange(v)}
                className="flex-wrap justify-start"
                aria-label="Emlak tipi"
              >
                {PROPERTY_TYPES.map((t) => (
                  <ToggleGroupItem key={t} value={t}>
                    {propertyTypeLabel[t]}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            )}
          />
        </div>
        <Field data-invalid={!!errors.title || undefined}>
          <FieldLabel htmlFor="title">Başlık</FieldLabel>
          <Input id="title" placeholder="Çukurambar'da site içi 3+1" aria-invalid={!!errors.title} {...form.register('title')} />
          <FieldError errors={[errors.title]} />
        </Field>
        <Field data-invalid={!!errors.price || undefined}>
          <FieldLabel htmlFor="price">{dealType === 'RENT' ? 'Aylık kira' : 'Fiyat'}</FieldLabel>
          <Controller
            control={form.control}
            name="price"
            render={({ field }) => (
              <InputGroup>
                <InputGroupInput
                  id="price"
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
          <FieldError errors={[errors.price]} />
        </Field>
      </FieldGroup>

      <FieldSet>
        <FieldLegend>Konum</FieldLegend>
        <SingleLocationFields
          provinceId={provinceId}
          districtId={districtId}
          neighbourhoodId={neighbourhoodId}
          onChange={(v) => {
            form.setValue('provinceId', v.provinceId)
            form.setValue('districtId', v.districtId)
            form.setValue('neighbourhoodId', v.neighbourhoodId)
          }}
        />
        <Field>
          <FieldLabel htmlFor="address">Adres</FieldLabel>
          <Input id="address" placeholder="Sokak, site adı" {...form.register('address')} />
        </Field>
      </FieldSet>

      <FieldSet>
        <FieldLegend>Özellikler</FieldLegend>
        <Controller
          control={form.control}
          name="roomType"
          render={({ field }) => (
            <Field>
              <FieldLabel>Oda sayısı</FieldLabel>
              <ToggleGroup
                type="single"
                variant="outline"
                value={field.value}
                onValueChange={field.onChange}
                className="flex-wrap justify-start"
                aria-label="Oda sayısı"
              >
                {[...ROOM_TYPES, ...(field.value && !ROOM_TYPES.includes(field.value) ? [field.value] : [])].map((t) => (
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
              ['areaGross', 'Brüt m²'],
              ['areaNet', 'Net m²'],
              ['buildingAge', 'Bina yaşı'],
            ] as const
          ).map(([name, label]) => (
            <Field key={name} data-invalid={!!errors[name] || undefined}>
              <FieldLabel htmlFor={name}>{label}</FieldLabel>
              <Input id={name} inputMode="numeric" aria-invalid={!!errors[name]} {...form.register(name)} />
              <FieldError errors={[errors[name]]} />
            </Field>
          ))}
          <Field>
            <FieldLabel htmlFor="floor">Kat</FieldLabel>
            <Input id="floor" placeholder="3 / 8" {...form.register('floor')} />
          </Field>
        </div>
        <Controller
          control={form.control}
          name="deedStatus"
          render={({ field }) => (
            <Field>
              <FieldLabel htmlFor="deed">Tapu durumu</FieldLabel>
              <Select value={field.value} onValueChange={field.onChange}>
                <SelectTrigger id="deed" className="w-full">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectGroup>
                    <SelectItem value={NONE}>Belirtilmedi</SelectItem>
                    {DEED_STATUSES.map((d) => (
                      <SelectItem key={d} value={d}>
                        {deedStatusLabel[d]}
                      </SelectItem>
                    ))}
                  </SelectGroup>
                </SelectContent>
              </Select>
            </Field>
          )}
        />
        <Controller
          control={form.control}
          name="facades"
          render={({ field }) => (
            <Field>
              <FieldLabel>Cephe</FieldLabel>
              <ToggleGroup
                type="multiple"
                variant="outline"
                value={field.value}
                onValueChange={field.onChange}
                className="flex-wrap justify-start"
                aria-label="Cephe"
              >
                {FACADES.map((f) => (
                  <ToggleGroupItem key={f} value={f}>
                    {facadeLabel[f]}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            </Field>
          )}
        />
        <Controller
          control={form.control}
          name="mortgageEligible"
          render={({ field }) => (
            <Field orientation="horizontal">
              <Checkbox id="mortgage" checked={field.value} onCheckedChange={(c) => field.onChange(c === true)} />
              <FieldLabel htmlFor="mortgage">Krediye uygun</FieldLabel>
            </Field>
          )}
        />
      </FieldSet>

      <FieldSet>
        <FieldLegend>Mal sahibi / kaynak</FieldLegend>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field>
            <FieldLabel htmlFor="contactName">Ad soyad</FieldLabel>
            <Input id="contactName" autoComplete="off" {...form.register('contactName')} />
          </Field>
          <Field>
            <FieldLabel htmlFor="contactPhone">Telefon</FieldLabel>
            <Input id="contactPhone" type="tel" inputMode="tel" placeholder="0532 123 45 67" {...form.register('contactPhone')} />
          </Field>
        </div>
        <Field>
          <FieldLabel htmlFor="source">Kaynak</FieldLabel>
          <Input id="source" placeholder="Tabela, referans, portal…" {...form.register('source')} />
        </Field>
      </FieldSet>

      <FieldGroup>
        <Controller
          control={form.control}
          name="status"
          render={({ field }) => (
            <Field>
              <FieldLabel>Durum</FieldLabel>
              <ToggleGroup
                type="single"
                variant="outline"
                value={field.value}
                onValueChange={(v) => v && field.onChange(v)}
                className="flex-wrap justify-start"
                aria-label="Durum"
              >
                {LISTING_STATUSES.map((s) => (
                  <ToggleGroupItem key={s} value={s}>
                    {listingStatusLabel[s]}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            </Field>
          )}
        />
        {admin && team.length > 0 && (
          <Controller
            control={form.control}
            name="ownerUserId"
            render={({ field }) => (
              <Field>
                <FieldLabel htmlFor="owner">Sorumlu danışman</FieldLabel>
                <Select value={field.value || me.id} onValueChange={field.onChange}>
                  <SelectTrigger id="owner" className="w-full">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectGroup>
                      {team
                        .filter((u) => u.active || u.id === field.value)
                        .map((u) => (
                          <SelectItem key={u.id} value={u.id}>
                            {u.fullName}
                          </SelectItem>
                        ))}
                    </SelectGroup>
                  </SelectContent>
                </Select>
              </Field>
            )}
          />
        )}
      </FieldGroup>

      <Controller
        control={form.control}
        name="visibility"
        render={({ field }) => <VisibilityField kind="listing" value={field.value} onChange={field.onChange} />}
      />

      <Button type="submit" size="lg" className="h-11" disabled={isSubmitting}>
        {isSubmitting && <Spinner data-icon="inline-start" />}
        {submitLabel}
      </Button>
    </form>
  )
}
