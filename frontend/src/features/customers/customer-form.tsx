import { useState } from 'react'
import { Controller, useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { TriangleAlertIcon } from 'lucide-react'
import { api } from '@/api/client'
import { isOfficeAdmin, useMe } from '@/features/auth/session'
import { teamQuery } from '@/features/team/api'
import { cn } from '@/lib/utils'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import {
  Field,
  FieldDescription,
  FieldError,
  FieldGroup,
  FieldLabel,
  FieldLegend,
  FieldSet,
} from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from '@/components/ui/input-group'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Slider } from '@/components/ui/slider'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { projectListQuery } from '@/features/projects/api'
import { tagsQuery } from './api'
import { schema, toFormValues, type CustomerFormValues } from './customer-form-values'
import {
  TEMPERATURES,
  formatAmount,
  parseAmount,
  temperatureBg,
  temperatureLabel,
  temperatureText,
  type Customer,
} from './format'
import { TagInput } from './tag-input'

type PhoneWarning = { customerId: string | null; customerName: string | null; ownerName: string | null }

/**
 * Create/edit form of a customer. The description is only part of the create form; on the detail page it has its
 * own editor next to the history.
 */
export function CustomerForm({
  customer,
  initialName,
  submitLabel,
  onSubmit,
}: {
  customer?: Customer
  initialName?: string
  submitLabel: string
  onSubmit: (values: CustomerFormValues, allowDuplicatePhone: boolean) => Promise<'duplicate-phone' | void>
}) {
  const me = useMe()
  const admin = isOfficeAdmin(me.role)
  const { data: usedTags = [] } = useQuery(tagsQuery)
  const { data: projects = [] } = useQuery(projectListQuery())
  const tagSuggestions = [...new Set([...projects.map((p) => p.name), ...usedTags])]
  const { data: team = [] } = useQuery({ ...teamQuery, enabled: admin })
  const [phoneWarning, setPhoneWarning] = useState<PhoneWarning | null>(null)
  const [confirmDuplicate, setConfirmDuplicate] = useState(false)
  const form = useForm<CustomerFormValues>({
    resolver: zodResolver(schema),
    defaultValues: { ...toFormValues(customer), ...(initialName && !customer ? { fullName: initialName } : {}) },
  })
  const { errors, isSubmitting } = form.formState
  const temperature = useWatch({ control: form.control, name: 'temperature' })

  async function checkPhone(raw: string) {
    setConfirmDuplicate(false)
    if (raw.replace(/\D/g, '').length < 7) {
      setPhoneWarning(null)
      return
    }
    const { data } = await api.GET('/customers/phone-check', {
      params: { query: { phone: raw, exclude: customer?.id } },
    })
    setPhoneWarning(data?.exists ? data : null)
  }

  async function submit(values: CustomerFormValues) {
    const result = await onSubmit(values, confirmDuplicate)
    if (result === 'duplicate-phone') {
      await checkPhone(values.phone)
      setConfirmDuplicate(true)
    }
  }

  return (
    <form onSubmit={form.handleSubmit(submit)} noValidate className="flex flex-col gap-8">
      <FieldGroup>
        <Field data-invalid={!!errors.fullName || undefined}>
          <FieldLabel htmlFor="fullName">Ad soyad</FieldLabel>
          <Input id="fullName" autoComplete="off" aria-invalid={!!errors.fullName} {...form.register('fullName')} />
          <FieldError errors={[errors.fullName]} />
        </Field>
        <Field data-invalid={!!errors.phone || undefined}>
          <FieldLabel htmlFor="phone">Telefon</FieldLabel>
          <Input
            id="phone"
            type="tel"
            inputMode="tel"
            autoComplete="off"
            placeholder="0532 123 45 67"
            aria-invalid={!!errors.phone}
            {...form.register('phone', { onBlur: (e) => void checkPhone(e.target.value) })}
          />
          <FieldError errors={[errors.phone]} />
        </Field>
        {phoneWarning && (
          <Alert>
            <TriangleAlertIcon />
            <AlertTitle>Bu numara ofiste kayıtlı</AlertTitle>
            <AlertDescription>
              {phoneWarning.customerName
                ? `${phoneWarning.customerName} adlı müşteride kayıtlı${phoneWarning.ownerName ? ` (danışman: ${phoneWarning.ownerName})` : ''}.`
                : `Başka bir danışmanın müşterisi${phoneWarning.ownerName ? ` (${phoneWarning.ownerName})` : ''}.`}{' '}
              {confirmDuplicate
                ? 'Yine de kaydetmek için tekrar kaydedin.'
                : 'Aynı kişiyse yeni kayıt açmak yerine mevcut kaydı kullanın.'}
            </AlertDescription>
          </Alert>
        )}
        <Field data-invalid={!!errors.email || undefined}>
          <FieldLabel htmlFor="email">E-posta</FieldLabel>
          <Input
            id="email"
            type="email"
            inputMode="email"
            autoCapitalize="none"
            autoComplete="off"
            aria-invalid={!!errors.email}
            {...form.register('email')}
          />
          <FieldError errors={[errors.email]} />
        </Field>
      </FieldGroup>

      <FieldSet>
        <FieldLegend>Durum</FieldLegend>
        <Controller
          control={form.control}
          name="temperature"
          render={({ field }) => (
            <ToggleGroup
              type="single"
              variant="outline"
              value={field.value}
              onValueChange={(v) => v && field.onChange(v)}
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
          )}
        />
        <Controller
          control={form.control}
          name="score"
          render={({ field }) => (
            <Field>
              <div className="flex items-baseline justify-between">
                <FieldLabel htmlFor="score">Puan</FieldLabel>
                <span className={cn('font-heading text-2xl font-bold tabular-nums', temperatureText[temperature])}>
                  {field.value}
                </span>
              </div>
              <Slider
                id="score"
                min={0}
                max={100}
                step={5}
                value={[field.value]}
                onValueChange={([v]) => field.onChange(v)}
                aria-label="Puan"
              />
              <FieldDescription>Alım ihtimali: 0 hiç, 100 kesin.</FieldDescription>
            </Field>
          )}
        />
      </FieldSet>

      <FieldSet>
        <FieldLegend>Bütçe</FieldLegend>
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
          <FieldLabel htmlFor="budgetNote">Ödeme notu</FieldLabel>
          <Input id="budgetNote" placeholder="Takas, kredi, peşinat…" {...form.register('budgetNote')} />
        </Field>
      </FieldSet>

      <FieldGroup>
        <Controller
          control={form.control}
          name="tags"
          render={({ field }) => (
            <Field>
              <FieldLabel htmlFor="tags">İlgilendiği projeler</FieldLabel>
              <TagInput id="tags" value={field.value} onChange={field.onChange} suggestions={tagSuggestions} />
              <FieldDescription>Proje adını yazıp listeden seçin ya da Enter’a basın.</FieldDescription>
            </Field>
          )}
        />
        <Field>
          <FieldLabel htmlFor="source">Kaynak</FieldLabel>
          <Input id="source" placeholder="Referans, tabela, portal…" {...form.register('source')} />
        </Field>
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
        {!customer && (
          <Field>
            <FieldLabel htmlFor="description">Açıklama</FieldLabel>
            <Textarea
              id="description"
              rows={5}
              placeholder="Ne arıyor, ne konuşuldu?"
              {...form.register('description')}
            />
          </Field>
        )}
      </FieldGroup>

      <Button type="submit" size="lg" className="h-11" disabled={isSubmitting}>
        {isSubmitting && <Spinner data-icon="inline-start" />}
        {confirmDuplicate ? 'Yine de kaydet' : submitLabel}
      </Button>
    </form>
  )
}
