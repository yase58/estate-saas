import { Field, FieldDescription, FieldLabel } from '@/components/ui/field'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { VISIBILITIES, visibilityLabel, type Visibility } from './visibility'

const explain: Record<'listing' | 'inquiry', Record<Visibility, string>> = {
  listing: {
    PRIVATE: 'Yalnızca ofisiniz görür.',
    POOL_MASKED:
      'Diğer ofisler ilanı görür ama ofisinizi ve sizi görmez; iletişim için istek gönderirler, siz onaylarsınız. Mal sahibi, telefon ve adres hiçbir zaman paylaşılmaz.',
    POOL_OPEN: 'Diğer ofisler ilanı, ofisinizi ve e-postanızı görür. Mal sahibi, telefon ve adres paylaşılmaz.',
  },
  inquiry: {
    PRIVATE: 'Yalnızca ofisiniz görür.',
    POOL_MASKED:
      'Diğer ofisler aranan özellikleri görür ama ofisinizi görmez; uygun ilanı olan iletişim isteği gönderir. Müşteri hiçbir zaman paylaşılmaz.',
    POOL_OPEN: 'Diğer ofisler aranan özellikleri, ofisinizi ve e-postanızı görür. Müşteri paylaşılmaz.',
  },
}

/** Who outside the office sees a listing or inquiry (shared pool). */
export function VisibilityField({
  kind,
  value,
  onChange,
}: {
  kind: 'listing' | 'inquiry'
  value: Visibility
  onChange: (v: Visibility) => void
}) {
  return (
    <Field>
      <FieldLabel>Ortak havuz</FieldLabel>
      <ToggleGroup
        type="single"
        variant="outline"
        value={value}
        onValueChange={(v) => v && onChange(v as Visibility)}
        className="w-full flex-wrap"
        aria-label="Ortak havuz"
      >
        {VISIBILITIES.map((v) => (
          <ToggleGroupItem key={v} value={v} className="flex-1">
            {visibilityLabel[v]}
          </ToggleGroupItem>
        ))}
      </ToggleGroup>
      <FieldDescription>{explain[kind][value]}</FieldDescription>
    </Field>
  )
}
