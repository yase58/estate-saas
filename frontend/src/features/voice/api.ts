import { queryOptions } from '@tanstack/react-query'
import { api } from '@/api/client'
import type { components } from '@/api/schema'

export type VoiceSubject = 'projects' | 'listings' | 'inquiries'
export type VoiceNote = components['schemas']['VoiceNoteResponse']

export const voiceNotesQuery = (subject: VoiceSubject, subjectId: string) =>
  queryOptions({
    queryKey: [subject, 'detail', subjectId, 'voice-notes'],
    // poll while a recording is being transcribed
    refetchInterval: (query) => (query.state.data?.some((n) => n.transcriptStatus === 'PENDING') ? 3000 : false),
    queryFn: async () => {
      const { data } = await api.GET('/{subject}/{subjectId}/voice-notes', {
        params: { path: { subject, subjectId } },
      })
      if (!data) throw new Error('Sesli anlatımlar yüklenemedi')
      return data
    },
  })
