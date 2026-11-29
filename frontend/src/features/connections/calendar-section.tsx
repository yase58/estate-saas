import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarPlusIcon, RefreshCwIcon, Trash2Icon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { absoluteUrl, calendarFeedQuery } from './api'
import { CopyField } from './copy-field'

/** Subscribe link for Google / Apple Calendar (#26): tasks appear in the phone's calendar. */
export function CalendarSection() {
  const queryClient = useQueryClient()
  const { data, isPending } = useQuery(calendarFeedQuery)
  const [busy, setBusy] = useState(false)
  const [confirm, setConfirm] = useState<'renew' | 'revoke' | null>(null)

  async function renew() {
    setBusy(true)
    const { data: feed, error } = await api.POST('/calendar/feed')
    setBusy(false)
    if (!feed) {
      toast.error(problemMessage(error, 'Bağlantı oluşturulamadı.'))
      return
    }
    queryClient.setQueryData(calendarFeedQuery.queryKey, feed)
    toast.success(data?.path ? 'Yeni bağlantı oluşturuldu; eskisi artık çalışmıyor' : 'Takvim bağlantısı oluşturuldu')
  }

  async function revoke() {
    setBusy(true)
    const { error } = await api.DELETE('/calendar/feed')
    setBusy(false)
    if (error) {
      toast.error(problemMessage(error, 'Bağlantı kaldırılamadı.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: calendarFeedQuery.queryKey })
    toast.success('Takvim bağlantısı kaldırıldı')
  }

  const url = data?.path ? absoluteUrl(data.path) : null
  const webcal = url?.replace(/^https?:/, 'webcal:')

  return (
    <Card>
      <CardHeader>
        <CardTitle>Telefon takvimi</CardTitle>
        <CardDescription>
          Açık görevleriniz Google Takvim'de veya iPhone takviminde görünür. Görev ekleyip değiştirdiğinizde takvim kendini
          yeniler: iPhone ve Mac yaklaşık 15 dakikada bir, Google Takvim birkaç saatte bir.
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        {isPending ? (
          <Skeleton className="h-16" />
        ) : url && webcal ? (
          <>
            <div className="flex flex-wrap gap-2">
              <Button asChild>
                <a href={webcal}>
                  <CalendarPlusIcon data-icon="inline-start" />
                  iPhone / Mac takvimine ekle
                </a>
              </Button>
              <Button asChild variant="outline">
                <a
                  href={`https://calendar.google.com/calendar/render?cid=${encodeURIComponent(webcal)}`}
                  target="_blank"
                  rel="noreferrer noopener"
                >
                  <CalendarPlusIcon data-icon="inline-start" />
                  Google Takvim'e ekle
                </a>
              </Button>
            </div>
            <CopyField
              id="calendar-url"
              label="Takvim adresi"
              value={url}
              description="Outlook veya başka bir takvim için: “İnternetten takvim ekle / URL ile abone ol” seçeneğine yapıştırın. Bu adres size özeldir; kimseyle paylaşmayın."
            />
          </>
        ) : (
          <p className="text-sm text-muted-foreground">Henüz bir takvim bağlantınız yok.</p>
        )}
      </CardContent>
      <CardFooter className="flex flex-wrap gap-2">
        {url ? (
          <>
            <Button variant="outline" size="sm" onClick={() => setConfirm('renew')} disabled={busy}>
              <RefreshCwIcon data-icon="inline-start" />
              Yeni bağlantı oluştur
            </Button>
            <Button variant="ghost" size="sm" onClick={() => setConfirm('revoke')} disabled={busy}>
              <Trash2Icon data-icon="inline-start" />
              Bağlantıyı kaldır
            </Button>
          </>
        ) : (
          !isPending && (
            <Button onClick={() => void renew()} disabled={busy}>
              <CalendarPlusIcon data-icon="inline-start" />
              Takvim bağlantısı oluştur
            </Button>
          )
        )}
      </CardFooter>
      <AlertDialog open={confirm !== null} onOpenChange={(open) => !open && setConfirm(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{confirm === 'renew' ? 'Yeni bağlantı oluşturulsun mu?' : 'Bağlantı kaldırılsın mı?'}</AlertDialogTitle>
            <AlertDialogDescription>
              {confirm === 'renew'
                ? 'Eski adres hemen çalışmaz olur; takvimi eklediğiniz her cihazda yeni adresle tekrar eklemeniz gerekir. Adres başkasının eline geçtiyse bunu yapın.'
                : 'Takviminize eklediğiniz görevler bir sonraki yenilemede kaybolur.'}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Vazgeç</AlertDialogCancel>
            <AlertDialogAction onClick={() => void (confirm === 'renew' ? renew() : revoke())}>
              {confirm === 'renew' ? 'Yeni bağlantı oluştur' : 'Bağlantıyı kaldır'}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </Card>
  )
}
