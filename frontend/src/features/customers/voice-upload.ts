import type { QueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { audioForm } from '@/features/voice/audio-form'

export async function uploadCustomerVoiceNote(
  customerId: string,
  blob: Blob,
  queryClient: QueryClient,
): Promise<boolean> {
  const { data, error } = await api.POST('/customers/{customerId}/interactions/voice', {
    params: { path: { customerId } },
    body: audioForm(blob) as unknown as { audio: string },
    bodySerializer: (body) => body as unknown as FormData,
  })
  if (!data) {
    toast.error(problemMessage(error, 'Ses kaydı yüklenemedi. Tekrar deneyin.'))
    return false
  }
  toast.success('Sesli not kaydedildi, yazıya çevriliyor')
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: ['customers', 'detail', customerId] }),
    queryClient.invalidateQueries({ queryKey: ['customers', 'list'] }),
  ])
  return true
}
