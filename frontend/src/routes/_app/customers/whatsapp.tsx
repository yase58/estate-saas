import { useRef, useState } from 'react'
import { Link, createFileRoute } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2Icon, FileUpIcon, MessageCircleIcon } from 'lucide-react'
import { toast } from 'sonner'
import { z } from 'zod'
import { api, problemMessage } from '@/api/client'
import type { components } from '@/api/schema'
import { Page } from '@/components/page'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Field, FieldDescription, FieldLabel } from '@/components/ui/field'
import { Spinner } from '@/components/ui/spinner'
import { customerQuery } from '@/features/customers/api'
import { CustomerPicker } from '@/features/customers/customer-picker'
import { formatDateTime, formatPhone } from '@/features/customers/format'

export const Route = createFileRoute('/_app/customers/whatsapp')({
  validateSearch: z.object({ customer: z.string().uuid().optional().catch(undefined) }),
  component: WhatsAppImportPage,
})

type Preview = components['schemas']['WhatsAppPreviewResponse']
type Result = components['schemas']['WhatsAppImportResponse']

/**
 * WhatsApp "Sohbeti dışa aktar" file (.txt or .zip with media) into one customer's history. The agent confirms the
 * customer: the export only carries names as saved on the phone.
 */
function WhatsAppImportPage() {
  const { customer: presetId } = Route.useSearch()
  const queryClient = useQueryClient()
  const input = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)
  const [preview, setPreview] = useState<Preview | null>(null)
  const [chosen, setChosen] = useState<string | undefined>(presetId)
  const [picking, setPicking] = useState(false)
  const [transcribe, setTranscribe] = useState(true)
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState<Result | null>(null)
  const { data: customer } = useQuery({ ...customerQuery(chosen ?? ''), enabled: !!chosen })

  function form(f: File) {
    const body = new FormData()
    body.append('file', f, f.name)
    return { body: body as unknown as { file: string }, bodySerializer: (b: unknown) => b as FormData }
  }

  async function read(f: File) {
    setBusy(true)
    setResult(null)
    const { data, error } = await api.POST('/imports/whatsapp/preview', form(f))
    setBusy(false)
    if (!data) {
      toast.error(problemMessage(error, 'Sohbet dosyası okunamadı.'))
      return
    }
    setFile(f)
    setPreview(data)
    if (!presetId && data.candidates.length === 1) setChosen(data.candidates[0].customerId)
  }

  async function runImport() {
    if (!file || !chosen) return
    setBusy(true)
    const { data, error } = await api.POST('/imports/whatsapp', {
      params: { query: { customerId: chosen, transcribeVoice: transcribe } },
      ...form(file),
    })
    setBusy(false)
    if (!data) {
      toast.error(problemMessage(error, 'Sohbet aktarılamadı.'))
      return
    }
    setResult(data)
    // detail and its history (the history key sits under the detail key)
    await queryClient.invalidateQueries({ queryKey: ['customers', 'detail', chosen] })
  }

  const picker = (
    <input
      ref={input}
      type="file"
      accept=".txt,.zip,text/plain,application/zip"
      className="sr-only"
      tabIndex={-1}
      onChange={(e) => {
        const f = e.target.files?.[0]
        if (f) void read(f)
        e.target.value = ''
      }}
    />
  )

  if (result && customer) {
    return (
      <Page title="WhatsApp sohbeti">
        <Alert>
          <CheckCircle2Icon />
          <AlertTitle>{result.imported} mesaj {customer.fullName} geçmişine eklendi</AlertTitle>
          <AlertDescription>
            {result.alreadyThere > 0 && `${result.alreadyThere} mesaj daha önce aktarılmıştı, tekrar eklenmedi. `}
            {result.voiceMessages > 0 && `${result.voiceMessages} sesli mesaj yazıya çevriliyor.`}
          </AlertDescription>
        </Alert>
        <div className="flex flex-wrap gap-2">
          <Button asChild size="lg" className="h-11">
            <Link to="/customers/$customerId" params={{ customerId: customer.id }}>
              Müşteriye git
            </Link>
          </Button>
          <Button
            size="lg"
            variant="outline"
            className="h-11"
            onClick={() => {
              setResult(null)
              setPreview(null)
              setFile(null)
            }}
          >
            Başka sohbet aktar
          </Button>
        </div>
      </Page>
    )
  }

  if (!preview) {
    return (
      <Page title="WhatsApp sohbeti">
        {picker}
        <div className="flex flex-col gap-3 rounded-xl border bg-card p-4">
          <p>
            WhatsApp'ta sohbeti açın, <span className="font-medium">⋮ &gt; Diğer &gt; Sohbeti dışa aktar</span> deyin.
            Sesli mesajların da gelmesi için <span className="font-medium">Medya dahil et</span> seçin, çıkan dosyayı
            buraya yükleyin.
          </p>
          <Button size="lg" className="h-11 self-start" onClick={() => input.current?.click()} disabled={busy}>
            {busy ? <Spinner data-icon="inline-start" /> : <FileUpIcon data-icon="inline-start" />}
            Sohbet dosyasını seç
          </Button>
          <p className="text-sm text-muted-foreground">.txt ya da .zip, en fazla 50 MB. Aynı sohbeti tekrar yüklerseniz yalnızca yeni mesajlar eklenir.</p>
        </div>
      </Page>
    )
  }

  return (
    <Page title="WhatsApp sohbeti">
      <section className="flex flex-col gap-2 rounded-xl border bg-card p-4" aria-label="Dosya özeti">
        <div className="flex items-center gap-2">
          <MessageCircleIcon className="size-5 text-muted-foreground" aria-hidden="true" />
          <h2 className="font-semibold">{preview.title ?? file?.name}</h2>
        </div>
        <p className="text-sm text-muted-foreground">
          {preview.messageCount} mesaj
          {preview.voiceMessageCount > 0 && `, ${preview.voiceMessageCount} sesli mesaj`}
          {preview.firstAt && preview.lastAt && `. ${formatDateTime(preview.firstAt)} ile ${formatDateTime(preview.lastAt)} arası`}
        </p>
        <div className="flex flex-wrap gap-1.5">
          {preview.participants.map((p) => (
            <Badge key={p.name} variant="secondary">
              {p.name}: {p.messageCount}
            </Badge>
          ))}
        </div>
      </section>

      <section className="flex flex-col gap-3" aria-labelledby="customer-title">
        <h2 id="customer-title" className="text-lg font-semibold">
          Hangi müşterinin sohbeti?
        </h2>
        {customer && !picking ? (
          <div className="flex items-center justify-between gap-3 rounded-xl border bg-card px-4 py-3">
            <div className="flex flex-col">
              <span className="font-medium">{customer.fullName}</span>
              {customer.phone && <span className="text-sm text-muted-foreground">{formatPhone(customer.phone)}</span>}
            </div>
            <Button variant="outline" size="sm" onClick={() => setPicking(true)}>
              Değiştir
            </Button>
          </div>
        ) : (
          <>
            {preview.candidates.length > 0 && (
              <ul className="flex flex-col divide-y overflow-hidden rounded-xl border bg-card" aria-label="Önerilen müşteriler">
                {preview.candidates.map((c) => (
                  <li key={c.customerId}>
                    <button
                      type="button"
                      className="flex w-full items-center justify-between gap-2 px-4 py-3 text-left hover:bg-accent/50 focus-visible:bg-accent/50 focus-visible:outline-none"
                      onClick={() => {
                        setChosen(c.customerId)
                        setPicking(false)
                      }}
                    >
                      <span className="flex flex-col">
                        <span className="font-medium">{c.fullName}</span>
                        {c.phone && <span className="text-sm text-muted-foreground">{formatPhone(c.phone)}</span>}
                      </span>
                      <Badge variant="outline">{c.matchedBy === 'PHONE' ? 'Numara eşleşti' : 'İsim benziyor'}</Badge>
                    </button>
                  </li>
                ))}
              </ul>
            )}
            <CustomerPicker
              prompt={preview.candidates.length ? 'Listede yoksa arayın' : 'Eşleşen müşteri bulunamadı; arayıp seçin'}
              onPick={(id) => {
                setChosen(id)
                setPicking(false)
              }}
            />
          </>
        )}
      </section>

      {preview.voiceMessageCount > 0 && (
        <Field orientation="horizontal">
          <Checkbox id="transcribe" checked={transcribe} onCheckedChange={(v) => setTranscribe(v === true)} />
          <div className="flex flex-col gap-1">
            <FieldLabel htmlFor="transcribe">Sesli mesajları yazıya çevir</FieldLabel>
            <FieldDescription>Telefonda değil, sunucuda çevrilir; biraz sürebilir.</FieldDescription>
          </div>
        </Field>
      )}

      <div className="flex flex-wrap gap-2">
        <Button size="lg" className="h-11" onClick={() => void runImport()} disabled={busy || !customer || picking}>
          {busy && <Spinner data-icon="inline-start" />}
          {customer ? `${customer.fullName} geçmişine ekle` : 'Önce müşteri seçin'}
        </Button>
        <Button size="lg" variant="ghost" className="h-11" onClick={() => setPreview(null)} disabled={busy}>
          Vazgeç
        </Button>
      </div>
    </Page>
  )
}
