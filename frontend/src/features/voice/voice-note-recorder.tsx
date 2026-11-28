import { useState } from 'react'
import { MicIcon, SquareIcon, XIcon } from 'lucide-react'
import { cn } from '@/lib/utils'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Spinner } from '@/components/ui/spinner'
import { formatDuration, useRecorder } from './use-recorder'

/**
 * Tap to record, tap again to save. `onRecorded` uploads the recording (the server transcribes it in the
 * background) and returns whether that worked.
 */
export function VoiceNoteRecorder({
  onRecorded,
  size = 'md',
  idleHint = 'Konuşmak için dokunun',
}: {
  onRecorded: (blob: Blob) => Promise<boolean>
  size?: 'md' | 'lg'
  idleHint?: string
}) {
  const recorder = useRecorder()
  const [uploading, setUploading] = useState(false)
  const recording = recorder.state === 'recording'

  async function finish() {
    const blob = await recorder.stop()
    if (!blob) return
    setUploading(true)
    try {
      await onRecorded(blob)
    } finally {
      setUploading(false)
    }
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
            : idleHint}
      </p>
    </div>
  )
}
