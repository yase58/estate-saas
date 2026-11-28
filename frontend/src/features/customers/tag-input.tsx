import { useId, useState } from 'react'
import { PlusIcon, XIcon } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput } from '@/components/ui/input-group'

/** Free-text tags (project names for now) with suggestions from tags already used in the office. */
export function TagInput({
  id,
  value,
  onChange,
  suggestions,
}: {
  id?: string
  value: string[]
  onChange: (tags: string[]) => void
  suggestions: string[]
}) {
  const [draft, setDraft] = useState('')
  const listId = useId()
  const has = (tag: string) => value.some((t) => t.toLocaleLowerCase('tr-TR') === tag.toLocaleLowerCase('tr-TR'))

  function add(raw: string) {
    const tag = raw.trim().replace(/\s+/g, ' ')
    if (tag && !has(tag) && value.length < 20) onChange([...value, tag])
    setDraft('')
  }

  return (
    <div className="flex flex-col gap-2">
      <InputGroup>
        <InputGroupInput
          id={id}
          list={listId}
          value={draft}
          placeholder="Örn. Deniz Konutları"
          maxLength={60}
          onChange={(e) => setDraft(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' || e.key === ',') {
              e.preventDefault()
              add(draft)
            }
          }}
        />
        <InputGroupAddon align="inline-end">
          <InputGroupButton size="icon-xs" aria-label="Etiketi ekle" onClick={() => add(draft)}>
            <PlusIcon />
          </InputGroupButton>
        </InputGroupAddon>
      </InputGroup>
      <datalist id={listId}>
        {suggestions
          .filter((s) => !has(s))
          .map((s) => (
            <option key={s} value={s} />
          ))}
      </datalist>
      {value.length > 0 && (
        <div className="flex flex-wrap gap-1.5">
          {value.map((tag) => (
            <Badge key={tag} variant="secondary" className="gap-1 pr-1">
              {tag}
              <button
                type="button"
                className="rounded-full p-0.5 hover:bg-background/60"
                aria-label={`${tag} etiketini kaldır`}
                onClick={() => onChange(value.filter((t) => t !== tag))}
              >
                <XIcon className="size-3" />
              </button>
            </Badge>
          ))}
        </div>
      )}
    </div>
  )
}
