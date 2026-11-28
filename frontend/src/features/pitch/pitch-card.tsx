import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { CopyIcon, MessageCircleIcon, Share2Icon } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Field, FieldLabel } from '@/components/ui/field'
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { Spinner } from '@/components/ui/spinner'
import { Textarea } from '@/components/ui/textarea'
import { imageSrc, type Project } from '@/features/projects/format'
import { pitchQuery, pitchTemplatesQuery } from './api'

const MAX_SHARED_IMAGES = 5

/**
 * Ready-to-send pitch text from the office's templates (no AI). The agent may touch up the text, then copy it,
 * share it with the project pictures (Web Share API on phones) or open WhatsApp with it.
 */
export function PitchCard({ project }: { project: Project }) {
  const { data: templates = [] } = useQuery(pitchTemplatesQuery)
  const [templateId, setTemplateId] = useState<string | undefined>()
  const pitch = useQuery(pitchQuery(project.id, templateId))
  // the editable copy starts from the rendered text and restarts when another template is picked
  const [edit, setEdit] = useState<{ source: string; text: string } | null>(null)
  const rendered = pitch.data?.text ?? ''
  const text = edit && edit.source === rendered ? edit.text : rendered
  const setText = (value: string) => setEdit({ source: rendered, text: value })
  const [sharing, setSharing] = useState(false)

  async function copy() {
    try {
      await navigator.clipboard.writeText(text)
      toast.success('Metin kopyalandı')
    } catch {
      toast.error('Kopyalanamadı; metni seçip elle kopyalayın.')
    }
  }

  async function share() {
    setSharing(true)
    try {
      const files = await Promise.all(
        project.images.slice(0, MAX_SHARED_IMAGES).map(async (image, i) => {
          const blob = await (await fetch(imageSrc(image))).blob()
          const ext = image.contentType.split('/')[1].replace('jpeg', 'jpg')
          return new File([blob], `${project.name}-${i + 1}.${ext}`, { type: image.contentType })
        }),
      )
      const withFiles = { text, files }
      if (files.length && navigator.canShare?.(withFiles)) {
        await navigator.share(withFiles)
      } else if (navigator.share) {
        await navigator.share({ text })
      } else {
        await copy()
      }
    } catch (e) {
      if (!(e instanceof DOMException && e.name === 'AbortError')) toast.error('Paylaşılamadı.')
    } finally {
      setSharing(false)
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>Tanıtım metni</CardTitle>
        <CardDescription>Şablondan hazırlanır; göndermeden önce düzenleyebilirsiniz.</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        {templates.length > 1 && (
          <Select value={templateId ?? pitch.data?.templateId} onValueChange={setTemplateId}>
            <SelectTrigger className="w-full" aria-label="Şablon">
              <SelectValue placeholder="Şablon" />
            </SelectTrigger>
            <SelectContent>
              <SelectGroup>
                {templates.map((t) => (
                  <SelectItem key={t.id} value={t.id}>
                    {t.name}
                  </SelectItem>
                ))}
              </SelectGroup>
            </SelectContent>
          </Select>
        )}
        {pitch.isPending ? (
          <Skeleton className="h-48" />
        ) : (
          <Field>
            <FieldLabel htmlFor="pitch-text" className="sr-only">
              Tanıtım metni
            </FieldLabel>
            <Textarea id="pitch-text" rows={12} value={text} onChange={(e) => setText(e.target.value)} />
          </Field>
        )}
      </CardContent>
      <CardFooter className="grid grid-cols-1 gap-2 sm:grid-cols-3">
        <Button onClick={() => void share()} disabled={sharing || !text}>
          {sharing ? <Spinner data-icon="inline-start" /> : <Share2Icon data-icon="inline-start" />}
          {project.images.length ? 'Görsellerle paylaş' : 'Paylaş'}
        </Button>
        <Button variant="outline" asChild>
          <a href={`https://wa.me/?text=${encodeURIComponent(text)}`} target="_blank" rel="noreferrer">
            <MessageCircleIcon data-icon="inline-start" />
            WhatsApp
          </a>
        </Button>
        <Button variant="outline" onClick={() => void copy()} disabled={!text}>
          <CopyIcon data-icon="inline-start" />
          Kopyala
        </Button>
      </CardFooter>
    </Card>
  )
}
