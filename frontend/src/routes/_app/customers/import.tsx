import { useRef, useState } from 'react'
import { Link, createFileRoute } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { BookUserIcon, CheckCircle2Icon, FileUpIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import type { components } from '@/api/schema'
import { Page } from '@/components/page'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Field, FieldDescription, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Spinner } from '@/components/ui/spinner'
import { tagsQuery } from '@/features/customers/api'
import { formatPhone } from '@/features/customers/format'
import { TagInput } from '@/features/customers/tag-input'
import { contactPickerSupported, pickContacts } from '@/features/importing/contact-picker'

export const Route = createFileRoute('/_app/customers/import')({
  component: ImportPage,
})

type Preview = components['schemas']['ContactPreviewResponse']
type Action = components['schemas']['ImportRow']['action']
type Result = components['schemas']['ContactImportResponse']

const statusText: Record<Preview['status'], string> = {
  NEW: 'Yeni',
  EXISTS: 'Kayıtlı',
  DUPLICATE: 'Listede tekrar',
  INVALID: 'Geçersiz',
}

function defaultAction(p: Preview): Action {
  if (p.status === 'NEW') return 'CREATE'
  if (p.status === 'EXISTS' && p.existingCustomerId) return 'MERGE'
  return 'SKIP'
}

function ImportPage() {
  const queryClient = useQueryClient()
  const { data: usedTags = [] } = useQuery(tagsQuery)
  const file = useRef<HTMLInputElement>(null)
  const [rows, setRows] = useState<Preview[] | null>(null)
  const [actions, setActions] = useState<Record<number, Action>>({})
  const [tags, setTags] = useState<string[]>([])
  const [source, setSource] = useState('Rehber')
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState<Result | null>(null)

  function show(preview: Preview[]) {
    setRows(preview)
    setActions(Object.fromEntries(preview.map((p) => [p.index, defaultAction(p)])))
    setResult(null)
    if (!preview.length) toast.info('Dosyada kişi bulunamadı')
  }

  async function fromFile(f: File) {
    setBusy(true)
    const form = new FormData()
    form.append('file', f, f.name)
    const { data, error } = await api.POST('/imports/contacts/preview-file', {
      body: form as unknown as { file: string },
      bodySerializer: (b) => b as unknown as FormData,
    })
    setBusy(false)
    if (!data) {
      toast.error(problemMessage(error, 'Dosya okunamadı.'))
      return
    }
    show(data)
  }

  async function fromPhone() {
    let contacts
    try {
      contacts = await pickContacts()
    } catch {
      return
    }
    if (!contacts.length) return
    setBusy(true)
    const { data, error } = await api.POST('/imports/contacts/preview', { body: { contacts } })
    setBusy(false)
    if (!data) {
      toast.error(problemMessage(error, 'Kişiler okunamadı.'))
      return
    }
    show(data)
  }

  async function runImport() {
    if (!rows) return
    setBusy(true)
    const { data, error } = await api.POST('/imports/contacts', {
      body: {
        tags,
        source: source.trim() || undefined,
        rows: rows.map((p) => ({
          name: p.name ?? undefined,
          phone: p.phone ?? p.rawPhone ?? undefined,
          email: p.email ?? undefined,
          action: actions[p.index] ?? 'SKIP',
          mergeIntoCustomerId: p.existingCustomerId ?? undefined,
        })),
      },
    })
    setBusy(false)
    if (!data) {
      toast.error(problemMessage(error, 'Aktarılamadı.'))
      return
    }
    setResult(data)
    setRows(null)
    await queryClient.invalidateQueries({ queryKey: ['customers'] })
  }

  const counts = rows
    ? { create: rows.filter((p) => actions[p.index] === 'CREATE').length, merge: rows.filter((p) => actions[p.index] === 'MERGE').length }
    : null

  return (
    <Page title="Kişileri içe aktar">
      {result && (
        <Alert>
          <CheckCircle2Icon />
          <AlertTitle>
            {result.created} yeni müşteri, {result.merged} birleştirme, {result.skipped} atlandı
          </AlertTitle>
          {result.problems.length > 0 && (
            <AlertDescription>
              <ul className="list-disc pl-4">
                {result.problems.slice(0, 10).map((p) => (
                  <li key={p}>{p}</li>
                ))}
              </ul>
            </AlertDescription>
          )}
        </Alert>
      )}

      {!rows && (
        <div className="grid gap-3 sm:grid-cols-2">
          {contactPickerSupported() && (
            <Button size="lg" className="h-auto flex-col gap-1 py-5" onClick={() => void fromPhone()} disabled={busy}>
              <BookUserIcon data-icon="inline-start" />
              Telefon rehberinden seç
            </Button>
          )}
          <Button
            size="lg"
            variant="outline"
            className="h-auto flex-col gap-1 py-5"
            onClick={() => file.current?.click()}
            disabled={busy}
          >
            {busy ? <Spinner data-icon="inline-start" /> : <FileUpIcon data-icon="inline-start" />}
            Dosya yükle (.vcf, .csv, .xlsx)
          </Button>
          <input
            ref={file}
            type="file"
            accept=".vcf,.vcard,.csv,.txt,.xlsx,text/vcard,text/csv"
            className="sr-only"
            tabIndex={-1}
            onChange={(e) => {
              const f = e.target.files?.[0]
              if (f) void fromFile(f)
              e.target.value = ''
            }}
          />
          <p className="text-sm text-muted-foreground sm:col-span-2">
            Telefon rehberini .vcf olarak dışa aktarabilir ya da Google Kişiler / Excel listesini yükleyebilirsiniz.
            Numaralar +90 biçimine çevrilir; ofiste kayıtlı numaralar ayrıca gösterilir.
          </p>
        </div>
      )}

      {rows && (
        <>
          <FieldGroup>
            <Field>
              <FieldLabel htmlFor="import-tags">Etiketler</FieldLabel>
              <TagInput id="import-tags" value={tags} onChange={setTags} suggestions={usedTags} />
              <FieldDescription>Aktarılan ve birleştirilen herkese eklenir.</FieldDescription>
            </Field>
            <Field>
              <FieldLabel htmlFor="import-source">Kaynak</FieldLabel>
              <Input id="import-source" value={source} maxLength={120} onChange={(e) => setSource(e.target.value)} />
            </Field>
          </FieldGroup>

          <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card">
            {rows.map((p) => (
              <li key={p.index} className="flex items-center gap-3 px-4 py-3">
                <div className="flex min-w-0 flex-1 flex-col gap-0.5">
                  <span className="truncate font-medium">{p.name ?? 'İsimsiz'}</span>
                  <span className="truncate text-sm text-muted-foreground">
                    {p.phone ? formatPhone(p.phone) : (p.rawPhone ?? '—')}
                    {p.status === 'EXISTS' &&
                      (p.existingName ? `, kayıtlı: ${p.existingName}` : `, ${p.existingOwnerName ?? 'başka danışman'}ın müşterisi`)}
                    {p.problem && `, ${p.problem}`}
                  </span>
                </div>
                <Badge variant={p.status === 'NEW' ? 'secondary' : 'outline'}>{statusText[p.status]}</Badge>
                <Select
                  value={actions[p.index]}
                  onValueChange={(v) => setActions((a) => ({ ...a, [p.index]: v as Action }))}
                  disabled={p.status === 'INVALID'}
                >
                  <SelectTrigger className="w-32" aria-label={`${p.name ?? 'Kişi'} için işlem`}>
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectGroup>
                      {p.status === 'NEW' && <SelectItem value="CREATE">Ekle</SelectItem>}
                      {p.existingCustomerId && <SelectItem value="MERGE">Birleştir</SelectItem>}
                      <SelectItem value="SKIP">Atla</SelectItem>
                    </SelectGroup>
                  </SelectContent>
                </Select>
              </li>
            ))}
          </ul>

          <div className="flex flex-wrap gap-2">
            <Button size="lg" className="h-11" onClick={() => void runImport()} disabled={busy || !counts || counts.create + counts.merge === 0}>
              {busy && <Spinner data-icon="inline-start" />}
              {counts?.create ?? 0} kişiyi ekle{counts?.merge ? `, ${counts.merge} birleştir` : ''}
            </Button>
            <Button size="lg" variant="ghost" className="h-11" onClick={() => setRows(null)} disabled={busy}>
              Vazgeç
            </Button>
          </div>
        </>
      )}

      <div className="flex flex-col items-start">
        <Button asChild variant="link" className="px-0">
          <Link to="/customers/duplicates">Aynı numaralı müşterileri birleştir</Link>
        </Button>
        <Button asChild variant="link" className="px-0">
          <Link to="/customers/whatsapp">WhatsApp sohbeti aktar</Link>
        </Button>
      </div>
    </Page>
  )
}
