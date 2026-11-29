import { useState } from 'react'
import { useInfiniteQuery } from '@tanstack/react-query'
import { SearchIcon } from 'lucide-react'
import { InputGroup, InputGroupAddon, InputGroupInput } from '@/components/ui/input-group'
import { customerListQuery } from './api'
import { formatPhone } from './format'

/** Search-as-you-type list of the customers the caller sees. */
export function CustomerPicker({ prompt, onPick }: { prompt: string; onPick: (id: string) => void }) {
  const [q, setQ] = useState('')
  const list = useInfiniteQuery(customerListQuery({ q: q.trim() || undefined }))
  const customers = list.data?.pages.flatMap((p) => p.items) ?? []
  return (
    <div className="flex flex-col gap-3">
      <p className="text-muted-foreground">{prompt}</p>
      <InputGroup className="h-11">
        <InputGroupAddon>
          <SearchIcon />
        </InputGroupAddon>
        <InputGroupInput type="search" placeholder="İsim ya da telefon" aria-label="Müşteri ara" value={q} onChange={(e) => setQ(e.target.value)} autoFocus />
      </InputGroup>
      <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
        {customers.slice(0, 20).map((c) => (
          <li key={c.id}>
            <button
              type="button"
              className="flex w-full flex-col items-start gap-0.5 px-4 py-3 text-left hover:bg-accent/50 focus-visible:bg-accent/50 focus-visible:outline-none"
              onClick={() => onPick(c.id)}
            >
              <span className="font-medium">{c.fullName}</span>
              {c.phone && <span className="text-sm text-muted-foreground">{formatPhone(c.phone)}</span>}
            </button>
          </li>
        ))}
      </ul>
    </div>
  )
}
