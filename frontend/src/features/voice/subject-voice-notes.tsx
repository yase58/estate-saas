import { useEffect, useRef } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { RotateCcwIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Alert, AlertAction, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Spinner } from '@/components/ui/spinner'
import { formatDateTime } from '@/features/customers/format'
import { voiceNotesQuery, type VoiceNote, type VoiceSubject } from './api'
import { audioForm } from './audio-form'
import { VoiceNoteRecorder } from './voice-note-recorder'

/**
 * Record a spoken description of a project, listing or inquiry. The transcript is appended to the record's
 * description; the list shows the recordings and their state.
 */
export function SubjectVoiceNotes({ subject, subjectId }: { subject: VoiceSubject; subjectId: string }) {
  const queryClient = useQueryClient()
  const { data: notes = [] } = useQuery(voiceNotesQuery(subject, subjectId))
  const pending = notes.filter((n) => n.transcriptStatus === 'PENDING').length
  const refreshSubject = () => queryClient.invalidateQueries({ queryKey: [subject, 'detail', subjectId] })

  // when a transcript lands, the record's description changed too
  const lastPending = useRef(pending)
  useEffect(() => {
    if (pending < lastPending.current) void queryClient.invalidateQueries({ queryKey: [subject, 'detail', subjectId], exact: true })
    lastPending.current = pending
  }, [pending, queryClient, subject, subjectId])

  async function upload(blob: Blob) {
    const { data, error } = await api.POST('/{subject}/{subjectId}/voice-notes', {
      params: { path: { subject, subjectId } },
      body: audioForm(blob) as unknown as { audio: string },
      bodySerializer: (body) => body as unknown as FormData,
    })
    if (!data) {
      toast.error(problemMessage(error, 'Ses kaydı yüklenemedi. Tekrar deneyin.'))
      return false
    }
    toast.success('Anlatım kaydedildi, yazıya çevriliyor')
    await refreshSubject()
    return true
  }

  return (
    <section className="flex flex-col gap-3" aria-label="Sesli anlatım">
      <div className="flex flex-col gap-3 rounded-xl border bg-card p-4">
        <VoiceNoteRecorder onRecorded={upload} idleHint="Anlatmak için dokunun; metin açıklamaya eklenir" />
      </div>
      {notes.length > 0 && (
        <ul className="flex flex-col gap-2">
          {notes.map((n) => (
            <VoiceNoteRow
              key={n.id}
              note={n}
              subject={subject}
              subjectId={subjectId}
              onChanged={refreshSubject}
            />
          ))}
        </ul>
      )}
    </section>
  )
}

function VoiceNoteRow({
  note,
  subject,
  subjectId,
  onChanged,
}: {
  note: VoiceNote
  subject: VoiceSubject
  subjectId: string
  onChanged: () => Promise<void>
}) {
  async function retry() {
    const { data, error } = await api.POST('/{subject}/{subjectId}/voice-notes/{id}/retry', {
      params: { path: { subject, subjectId, id: note.id } },
    })
    if (!data) {
      toast.error(problemMessage(error, 'Yeniden denenemedi.'))
      return
    }
    await onChanged()
  }

  return (
    <li className="flex flex-col gap-2 rounded-lg border p-3">
      <p className="text-sm text-muted-foreground">Sesli anlatım, {formatDateTime(note.createdAt)}</p>
      {note.hasAudio && (
        <audio
          controls
          preload="none"
          src={`/api/${subject}/${subjectId}/voice-notes/${note.id}/audio`}
          className="h-10 w-full max-w-sm"
        >
          <track kind="captions" />
        </audio>
      )}
      {note.transcriptStatus === 'PENDING' ? (
        <Badge variant="secondary" className="self-start">
          <Spinner data-icon="inline-start" />
          Yazıya çevriliyor
        </Badge>
      ) : note.transcriptStatus === 'FAILED' ? (
        <Alert variant="destructive">
          <AlertTitle>Yazıya çevrilemedi</AlertTitle>
          <AlertDescription>{note.transcriptError ?? 'Kayıt duruyor; tekrar deneyebilirsiniz.'}</AlertDescription>
          {note.hasAudio && (
            <AlertAction>
              <Button size="sm" variant="outline" onClick={() => void retry()}>
                <RotateCcwIcon data-icon="inline-start" />
                Tekrar dene
              </Button>
            </AlertAction>
          )}
        </Alert>
      ) : (
        <p className="text-sm whitespace-pre-line">{note.transcript || 'Kayıtta konuşma bulunamadı.'}</p>
      )}
    </li>
  )
}
