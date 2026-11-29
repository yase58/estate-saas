import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Building2Icon, EyeOffIcon, MailIcon, SendIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog'
import { Field, FieldLabel } from '@/components/ui/field'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'

type Holder = {
  id: string
  officeName?: string | null
  agentName?: string | null
  agentEmail?: string | null
  contactRequest?: string | null
}

/**
 * Who holds a pooled record: the office and agent when it is open (or the holder accepted a request), otherwise
 * a way to ask for contact.
 */
export function HolderBlock({ record, kind, title }: { record: Holder; kind: 'LISTING' | 'INQUIRY'; title: string }) {
  if (record.officeName) {
    return (
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
        <span className="flex items-center gap-1.5">
          <Building2Icon className="size-4 text-muted-foreground" aria-hidden="true" />
          {record.officeName}
          {record.agentName && `, ${record.agentName}`}
        </span>
        {record.agentEmail && (
          <a href={`mailto:${record.agentEmail}`} className="flex items-center gap-1.5 text-primary hover:underline">
            <MailIcon className="size-4" aria-hidden="true" />
            {record.agentEmail}
          </a>
        )}
      </div>
    )
  }
  return (
    <div className="flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
      <EyeOffIcon className="size-4" aria-hidden="true" />
      <span>Ofis gizli</span>
      {record.contactRequest === 'PENDING' ? (
        <Badge variant="secondary">İstek gönderildi</Badge>
      ) : record.contactRequest === 'DECLINED' ? (
        <Badge variant="outline">İstek reddedildi</Badge>
      ) : (
        <ContactRequestDialog kind={kind} subjectId={record.id} title={title} />
      )}
    </div>
  )
}

function ContactRequestDialog({ kind, subjectId, title }: { kind: 'LISTING' | 'INQUIRY'; subjectId: string; title: string }) {
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const [message, setMessage] = useState('')
  const [sending, setSending] = useState(false)

  async function send() {
    setSending(true)
    const { data, error } = await api.POST('/pool/contact-requests', {
      body: { subjectType: kind, subjectId, message: message.trim() || undefined },
    })
    setSending(false)
    if (!data) {
      toast.error(problemMessage(error, 'İstek gönderilemedi.'))
      return
    }
    setOpen(false)
    setMessage('')
    await queryClient.invalidateQueries({ queryKey: ['pool'] })
    toast.success('İstek gönderildi; ofis onaylarsa iletişim bilgileri burada görünür')
  }

  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger asChild>
        <Button size="sm" variant="outline">
          <SendIcon data-icon="inline-start" />
          İletişim iste
        </Button>
      </DialogTrigger>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>İletişim isteği</DialogTitle>
          <DialogDescription>
            {title}. Adınız, e-postanız ve ofisiniz karşı ofise iletilir; onaylarlarsa onların bilgilerini görürsünüz.
          </DialogDescription>
        </DialogHeader>
        <Field>
          <FieldLabel htmlFor="contact-message">Mesaj</FieldLabel>
          <Textarea
            id="contact-message"
            rows={3}
            maxLength={1000}
            placeholder={kind === 'LISTING' ? 'Bu ilana uygun bir alıcım var.' : 'Bu talebe uygun bir ilanım var.'}
            value={message}
            onChange={(e) => setMessage(e.target.value)}
          />
        </Field>
        <DialogFooter>
          <Button onClick={() => void send()} disabled={sending}>
            {sending && <Spinner data-icon="inline-start" />}
            İsteği gönder
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
