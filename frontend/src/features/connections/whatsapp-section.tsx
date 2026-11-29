import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { MessageCircleIcon, PlugZapIcon, Unplug } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardAction, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Field, FieldDescription, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { Spinner } from '@/components/ui/spinner'
import { formatDateTime } from '@/features/customers/format'
import { absoluteUrl, whatsAppConnectionQuery, type WhatsAppConnection } from './api'
import { CopyField } from './copy-field'

/** The user's WhatsApp Business number, synced live through Meta's Cloud API (#25). */
export function WhatsAppSection() {
  const { data, isPending } = useQuery(whatsAppConnectionQuery)
  const [editing, setEditing] = useState(false)

  return (
    <Card>
      <CardHeader>
        <CardTitle>WhatsApp Business</CardTitle>
        <CardDescription>
          Numaranıza gelen mesajlar anında ilgili müşterinin geçmişine eklenir; sesli mesajlar yazıya çevrilir. Tanınmayan bir
          numara yazarsa sizin müşteriniz olarak kaydedilir.
        </CardDescription>
        {data?.connected && (
          <CardAction>
            <Badge>Bağlı</Badge>
          </CardAction>
        )}
      </CardHeader>
      <CardContent className="flex flex-col gap-6">
        {isPending ? (
          <Skeleton className="h-32" />
        ) : data?.connected && !editing ? (
          <Connected connection={data} onEdit={() => setEditing(true)} />
        ) : (
          <ConnectForm connection={data} onDone={() => setEditing(false)} />
        )}
      </CardContent>
    </Card>
  )
}

function Connected({ connection, onEdit }: { connection: WhatsAppConnection; onEdit: () => void }) {
  const queryClient = useQueryClient()
  const [busy, setBusy] = useState(false)

  async function disconnect() {
    setBusy(true)
    const { error } = await api.DELETE('/whatsapp/connection')
    setBusy(false)
    if (error) {
      toast.error(problemMessage(error, 'Bağlantı kesilemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: whatsAppConnectionQuery.queryKey })
    toast.success('WhatsApp bağlantısı kesildi')
  }

  return (
    <>
      <div className="flex flex-col gap-1">
        <span className="flex items-center gap-2 font-medium">
          <MessageCircleIcon className="size-4" aria-hidden="true" />
          {connection.displayPhone ?? connection.phoneNumberId}
        </span>
        <span className="text-sm text-muted-foreground">
          {connection.lastEventAt ? `Son mesaj: ${formatDateTime(connection.lastEventAt)}` : 'Henüz mesaj gelmedi.'}
        </span>
      </div>
      {connection.lastError && (
        <Alert variant="destructive">
          <AlertTitle>Son mesaj işlenemedi</AlertTitle>
          <AlertDescription>{connection.lastError}</AlertDescription>
        </Alert>
      )}
      {connection.webhookPath && connection.verifyToken && (
        <FieldGroup>
          <p className="text-sm">
            Meta uygulamanızda <strong>WhatsApp → Yapılandırma → Webhook</strong> bölümüne bu iki değeri girin, sonra{' '}
            <strong>messages</strong> alanına abone olun. Numaranızı WhatsApp Business uygulamasında da kullanıyorsanız
            telefondan yazdıklarınız için <strong>smb_message_echoes</strong> alanına da abone olun.
          </p>
          <CopyField id="wa-callback" label="Geri çağırma URL'si (Callback URL)" value={absoluteUrl(connection.webhookPath)} />
          <CopyField id="wa-verify" label="Doğrulama belirteci (Verify token)" value={connection.verifyToken} />
        </FieldGroup>
      )}
      <CardFooter className="flex flex-wrap gap-2 px-0">
        <Button variant="outline" size="sm" onClick={onEdit}>
          <PlugZapIcon data-icon="inline-start" />
          Erişim bilgilerini güncelle
        </Button>
        <Button variant="ghost" size="sm" onClick={() => void disconnect()} disabled={busy}>
          <Unplug data-icon="inline-start" />
          Bağlantıyı kes
        </Button>
      </CardFooter>
    </>
  )
}

function ConnectForm({ connection, onDone }: { connection?: WhatsAppConnection; onDone: () => void }) {
  const queryClient = useQueryClient()
  const [phoneNumberId, setPhoneNumberId] = useState(connection?.phoneNumberId ?? '')
  const [accessToken, setAccessToken] = useState('')
  const [appSecret, setAppSecret] = useState('')
  const [busy, setBusy] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)

  async function submit(e: React.FormEvent) {
    e.preventDefault()
    setBusy(true)
    setProblem(null)
    const { data, error } = await api.PUT('/whatsapp/connection', { body: { phoneNumberId, accessToken, appSecret } })
    setBusy(false)
    if (!data) {
      setProblem(problemMessage(error, 'Bağlanamadı.'))
      return
    }
    queryClient.setQueryData(whatsAppConnectionQuery.queryKey, data)
    toast.success('WhatsApp numaranız bağlandı')
    onDone()
  }

  return (
    <form onSubmit={(e) => void submit(e)} className="flex flex-col gap-4">
      <p className="text-sm text-muted-foreground">
        Bilgileri <a className="text-primary hover:underline" href="https://developers.facebook.com/apps" target="_blank" rel="noreferrer noopener">Meta for Developers</a>{' '}
        üzerindeki uygulamanızdan alın. Kalıcı bir erişim belirteci için Business Manager'da bir sistem kullanıcısı oluşturup
        <em> whatsapp_business_messaging</em> iznini verin.
      </p>
      {problem && (
        <Alert variant="destructive">
          <AlertDescription>{problem}</AlertDescription>
        </Alert>
      )}
      <FieldGroup>
        <Field>
          <FieldLabel htmlFor="wa-number">Telefon numarası kimliği (Phone number ID)</FieldLabel>
          <Input id="wa-number" inputMode="numeric" autoComplete="off" required value={phoneNumberId} onChange={(e) => setPhoneNumberId(e.target.value)} />
          <FieldDescription>WhatsApp → API Kurulumu sayfasında, numaranızın altında.</FieldDescription>
        </Field>
        <Field>
          <FieldLabel htmlFor="wa-token">Erişim belirteci (Access token)</FieldLabel>
          <Input id="wa-token" type="password" autoComplete="off" required value={accessToken} onChange={(e) => setAccessToken(e.target.value)} />
        </Field>
        <Field>
          <FieldLabel htmlFor="wa-secret">Uygulama gizli anahtarı (App secret)</FieldLabel>
          <Input id="wa-secret" type="password" autoComplete="off" required value={appSecret} onChange={(e) => setAppSecret(e.target.value)} />
          <FieldDescription>Uygulama Ayarları → Temel. Gelen mesajların gerçekten Meta'dan geldiğini doğrulamak için kullanılır.</FieldDescription>
        </Field>
      </FieldGroup>
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={busy}>
          {busy ? <Spinner data-icon="inline-start" /> : <PlugZapIcon data-icon="inline-start" />}
          {connection?.connected ? 'Kaydet' : 'Numarayı bağla'}
        </Button>
        {connection?.connected && (
          <Button type="button" variant="ghost" onClick={onDone}>
            Vazgeç
          </Button>
        )}
      </div>
    </form>
  )
}
