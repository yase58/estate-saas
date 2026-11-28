import { useState } from 'react'
import { useQueries, useQuery, useQueryClient } from '@tanstack/react-query'
import { PlusIcon, XIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Field, FieldDescription, FieldLabel } from '@/components/ui/field'
import { InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput } from '@/components/ui/input-group'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { districtsQuery, neighbourhoodsQuery, provincesQuery } from './api'

const NONE = 'none'

export function ProvinceSelect({
  value,
  onChange,
  id = 'province',
}: {
  value: number | undefined
  onChange: (id: number | undefined) => void
  id?: string
}) {
  const { data: provinces = [] } = useQuery(provincesQuery)
  return (
    <Field>
      <FieldLabel htmlFor={id}>İl</FieldLabel>
      <Select value={value != null ? String(value) : NONE} onValueChange={(v) => onChange(v === NONE ? undefined : Number(v))}>
        <SelectTrigger id={id} className="w-full">
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          <SelectGroup>
            <SelectItem value={NONE}>Seçilmedi</SelectItem>
            {provinces.map((p) => (
              <SelectItem key={p.id} value={String(p.id)}>
                {p.name}
              </SelectItem>
            ))}
          </SelectGroup>
        </SelectContent>
      </Select>
    </Field>
  )
}

/** Province, one district and one neighbourhood (listings). */
export function SingleLocationFields({
  provinceId,
  districtId,
  neighbourhoodId,
  onChange,
}: {
  provinceId?: number
  districtId?: number
  neighbourhoodId?: string
  onChange: (v: { provinceId?: number; districtId?: number; neighbourhoodId?: string }) => void
}) {
  const { data: districts = [] } = useQuery(districtsQuery(provinceId))
  return (
    <div className="flex flex-col gap-4">
      <div className="grid grid-cols-2 gap-3">
        <ProvinceSelect value={provinceId} onChange={(p) => onChange({ provinceId: p })} />
        <Field data-disabled={provinceId == null || undefined}>
          <FieldLabel htmlFor="district">İlçe</FieldLabel>
          <Select
            disabled={provinceId == null}
            value={districtId != null ? String(districtId) : NONE}
            onValueChange={(v) => onChange({ provinceId, districtId: v === NONE ? undefined : Number(v) })}
          >
            <SelectTrigger id="district" className="w-full">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectGroup>
                <SelectItem value={NONE}>Seçilmedi</SelectItem>
                {districts.map((d) => (
                  <SelectItem key={d.id} value={String(d.id)}>
                    {d.name}
                  </SelectItem>
                ))}
              </SelectGroup>
            </SelectContent>
          </Select>
        </Field>
      </div>
      {districtId != null && (
        <NeighbourhoodPicker
          districtIds={[districtId]}
          value={neighbourhoodId ? [neighbourhoodId] : []}
          onChange={(ids) => onChange({ provinceId, districtId, neighbourhoodId: ids.at(-1) })}
          single
        />
      )}
    </div>
  )
}

/** Province, several districts and neighbourhoods (inquiries: "Çankaya or Yenimahalle"). */
export function MultiLocationFields({
  provinceId,
  districtIds,
  neighbourhoodIds,
  onChange,
}: {
  provinceId?: number
  districtIds: number[]
  neighbourhoodIds: string[]
  onChange: (v: { provinceId?: number; districtIds: number[]; neighbourhoodIds: string[] }) => void
}) {
  const { data: districts = [] } = useQuery(districtsQuery(provinceId))
  const nameOf = (id: number) => districts.find((d) => d.id === id)?.name ?? '…'
  return (
    <div className="flex flex-col gap-4">
      <ProvinceSelect
        value={provinceId}
        onChange={(p) => onChange({ provinceId: p, districtIds: [], neighbourhoodIds: [] })}
      />
      {provinceId != null && (
        <Field>
          <FieldLabel htmlFor="districts">İlçeler</FieldLabel>
          <Select
            value=""
            onValueChange={(v) =>
              onChange({ provinceId, districtIds: [...districtIds, Number(v)], neighbourhoodIds })
            }
          >
            <SelectTrigger id="districts" className="w-full">
              <SelectValue placeholder={districtIds.length ? 'Başka ilçe ekle' : 'Tüm ilçeler (ilçe ekleyin)'} />
            </SelectTrigger>
            <SelectContent>
              <SelectGroup>
                {districts
                  .filter((d) => !districtIds.includes(d.id))
                  .map((d) => (
                    <SelectItem key={d.id} value={String(d.id)}>
                      {d.name}
                    </SelectItem>
                  ))}
              </SelectGroup>
            </SelectContent>
          </Select>
          {districtIds.length > 0 && (
            <Chips
              items={districtIds.map((id) => ({ id: String(id), label: nameOf(id) }))}
              onRemove={(id) =>
                onChange({ provinceId, districtIds: districtIds.filter((d) => String(d) !== id), neighbourhoodIds: [] })
              }
            />
          )}
        </Field>
      )}
      {districtIds.length > 0 && (
        <NeighbourhoodPicker
          districtIds={districtIds}
          value={neighbourhoodIds}
          onChange={(ids) => onChange({ provinceId, districtIds, neighbourhoodIds: ids })}
        />
      )}
    </div>
  )
}

function NeighbourhoodPicker({
  districtIds,
  value,
  onChange,
  single = false,
}: {
  districtIds: number[]
  value: string[]
  onChange: (ids: string[]) => void
  single?: boolean
}) {
  const queryClient = useQueryClient()
  const lists = useQueries({ queries: districtIds.map((id) => neighbourhoodsQuery(id)) })
  const all = lists.flatMap((q) => q.data ?? [])
  const [draft, setDraft] = useState('')
  const [target, setTarget] = useState(districtIds[0])
  const nameOf = (id: string) => all.find((n) => n.id === id)?.name ?? '…'

  async function add() {
    const name = draft.trim()
    if (!name) return
    const district = districtIds.includes(target) ? target : districtIds[0]
    const { data, error } = await api.POST('/locations/districts/{id}/neighbourhoods', {
      params: { path: { id: district } },
      body: { name },
    })
    if (!data) {
      toast.error(problemMessage(error, 'Mahalle eklenemedi.'))
      return
    }
    setDraft('')
    await queryClient.invalidateQueries({ queryKey: ['locations', 'neighbourhoods', district] })
    onChange(single ? [data.id] : [...new Set([...value, data.id])])
  }

  return (
    <Field>
      <FieldLabel htmlFor="neighbourhoods">{single ? 'Mahalle' : 'Mahalleler'}</FieldLabel>
      {all.length > 0 && (
        <Select value="" onValueChange={(v) => onChange(single ? [v] : [...value, v])}>
          <SelectTrigger id="neighbourhoods" className="w-full">
            <SelectValue placeholder={single ? (value[0] ? nameOf(value[0]) : 'Mahalle seçin') : 'Mahalle ekle'} />
          </SelectTrigger>
          <SelectContent>
            {lists.map((q, i) =>
              q.data?.length ? (
                <SelectGroup key={districtIds[i]}>
                  {q.data
                    .filter((n) => !value.includes(n.id))
                    .map((n) => (
                      <SelectItem key={n.id} value={n.id}>
                        {n.name}
                      </SelectItem>
                    ))}
                </SelectGroup>
              ) : null,
            )}
          </SelectContent>
        </Select>
      )}
      {value.length > 0 && (
        <Chips
          items={value.map((id) => ({ id, label: nameOf(id) }))}
          onRemove={(id) => onChange(value.filter((v) => v !== id))}
        />
      )}
      <div className="flex gap-2">
        {districtIds.length > 1 && (
          <Select value={String(target)} onValueChange={(v) => setTarget(Number(v))}>
            <SelectTrigger className="w-36 shrink-0" aria-label="Yeni mahallenin ilçesi">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectGroup>
                {districtIds.map((d) => (
                  <DistrictOption key={d} id={d} />
                ))}
              </SelectGroup>
            </SelectContent>
          </Select>
        )}
        <InputGroup>
          <InputGroupInput
            value={draft}
            maxLength={80}
            placeholder="Listede yoksa mahalle adı yazın"
            aria-label="Yeni mahalle"
            onChange={(e) => setDraft(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault()
                void add()
              }
            }}
          />
          <InputGroupAddon align="inline-end">
            <InputGroupButton size="icon-xs" aria-label="Mahalleyi ekle" onClick={() => void add()}>
              <PlusIcon />
            </InputGroupButton>
          </InputGroupAddon>
        </InputGroup>
      </div>
      <FieldDescription>Eklenen mahalle ofisin listesine girer; herkes aynı adı seçer.</FieldDescription>
    </Field>
  )
}

function DistrictOption({ id }: { id: number }) {
  const queryClient = useQueryClient()
  const name =
    queryClient
      .getQueriesData<{ id: number; name: string }[]>({ queryKey: ['locations', 'districts'] })
      .flatMap(([, d]) => d ?? [])
      .find((d) => d.id === id)?.name ?? String(id)
  return <SelectItem value={String(id)}>{name}</SelectItem>
}

function Chips({ items, onRemove }: { items: { id: string; label: string }[]; onRemove: (id: string) => void }) {
  return (
    <div className="flex flex-wrap gap-1.5">
      {items.map((item) => (
        <Badge key={item.id} variant="secondary" className="gap-1 pr-1">
          {item.label}
          <button
            type="button"
            className="rounded-full p-0.5 hover:bg-background/60"
            aria-label={`${item.label} kaldır`}
            onClick={() => onRemove(item.id)}
          >
            <XIcon className="size-3" />
          </button>
        </Badge>
      ))}
    </div>
  )
}
