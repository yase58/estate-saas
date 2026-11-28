import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { MicIcon, SquareIcon, XIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { cn } from '@/lib/utils'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Spinner } from '@/components/ui/spinner'
import { formatDuration, useRecorder } from './use-recorder'

/**
 * Tap to record, tap again to save. The recording is uploaded and transcribed on the server; the history shows it
 * as "being transcribed" until the text arrives.
 */
export function VoiceNoteRecorder({ customerId, size = 'md' }: { customerId: string; size?: 'md' | 'lg' }) {
  const recorder = useRecorder()
  const queryClient = useQueryClient()
  const [uploading, setUploading] = useState(false)
  const recording = recorder.state === 'recording'

  async function finish() {
    const blob = await recorder.stop()
    if (!blob) return
    setUploading(true)
    const form = new FormData()
    const ext = blob.type.includes('mp4') ? 'm4a' : blob.type.includes('ogg') ? 'ogg' : 'webm'
    form.append('audio', blob, `not.${ext}`)
    const { data, error } = await api.POST('/customers/{customerId}/interactions/voice', {
      params: { path: { customerId } },
      // openapi-fetch passes FormData through unchanged (multipart boundary set by the browser)
      body: form as unknown as { audio: string },
      bodySerializer: (body) => body as unknown as FormData,
    })
    setUploading(false)
    if (!data) {
      toast.error(problemMessage(error, 'Ses kaydı yüklenemedi. Tekrar deneyin.'))
      return
    }
    toast.success('Sesli not kaydedildi, yazıya çevriliyor')
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['customers', 'detail', customerId] }),
      queryClient.invalidateQueries({ queryKey: ['customers', 'list'] }),
    ])
  }

  if (recorder.state === 'unsupported') {
    return (
      <Alert>
        <AlertDescription>Bu tarayıcı ses kaydını desteklemiyor. Notu yazarak ekleyin.</AlertDescription>
      </Alert>
    )
  }

  return (
    <div className="flex flex-col items-center gap-3">
      {recorder.state === 'denied' && (
        <Alert variant="destructive">
          <AlertDescription>Mikrofon izni verilmedi. Tarayıcı ayarlarından mikrofona izin verip tekrar deneyin.</AlertDescription>
        </Alert>
      )}
      <div className="flex items-center gap-3">
        <Button
          type="button"
          size="icon-lg"
          variant={recording ? 'destructive' : 'default'}
          className={cn('rounded-full', size === 'lg' ? 'size-24' : 'size-16', recording && 'animate-pulse motion-reduce:animate-none')}
          disabled={uploading}
          onClick={() => void (recording ? finish() : recorder.start())}
          aria-label={recording ? 'Kaydı bitir ve kaydet' : 'Sesli not kaydet'}
        >
          {uploading ? <Spinner /> : recording ? <SquareIcon className="fill-current" /> : <MicIcon />}
        </Button>
        {recording && (
          <Button type="button" variant="ghost" size="icon" onClick={recorder.cancel} aria-label="Kaydı iptal et">
            <XIcon />
          </Button>
        )}
      </div>
      <p className="text-sm text-muted-foreground tabular-nums" aria-live="polite">
        {uploading
          ? 'Yükleniyor…'
          : recording
            ? `Kaydediliyor ${formatDuration(recorder.seconds)}. Bitirmek için dokunun.`
            : 'Konuşmak için dokunun'}
      </p>
    </div>
  )
}
