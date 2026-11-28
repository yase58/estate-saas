import { useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { ChevronLeftIcon, ChevronRightIcon, ImagePlusIcon, ImagesIcon, Trash2Icon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Spinner } from '@/components/ui/spinner'
import { imageSrc, type GalleryImage } from './image-src'

type Kind = 'projects' | 'listings'

/**
 * Pictures of a project or listing: a large cover and a strip to open, reorder and remove them. The first picture
 * is the cover everywhere (list, shared pitch).
 */
export function Gallery({
  kind,
  ownerId,
  name,
  images,
  canEdit = true,
  emptyHint,
}: {
  kind: Kind
  ownerId: string
  name: string
  images: GalleryImage[]
  canEdit?: boolean
  emptyHint: string
}) {
  const queryClient = useQueryClient()
  const input = useRef<HTMLInputElement>(null)
  const [uploading, setUploading] = useState(0)
  const [open, setOpen] = useState<number | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: [kind] })

  async function upload(files: FileList) {
    const list = Array.from(files)
    setUploading(list.length)
    let failed = 0
    // one at a time keeps the order the agent picked and avoids huge requests on mobile data
    for (const file of list) {
      const form = new FormData()
      form.append('image', file, file.name)
      const { data, error } = await api.POST(kind === 'projects' ? '/projects/{id}/images' : '/listings/{id}/images', {
        params: { path: { id: ownerId } },
        body: form as unknown as { image: string },
        bodySerializer: (body) => body as unknown as FormData,
      })
      if (!data) {
        failed++
        toast.error(problemMessage(error, `${file.name} yüklenemedi.`))
      }
      setUploading((n) => n - 1)
    }
    await refresh()
    if (failed < list.length) toast.success(`${list.length - failed} görsel eklendi`)
  }

  async function move(index: number, delta: number) {
    const ids = images.map((i) => i.id)
    const [moved] = ids.splice(index, 1)
    ids.splice(index + delta, 0, moved)
    const { error } = await api.PUT(kind === 'projects' ? '/projects/{id}/images/order' : '/listings/{id}/images/order', {
      params: { path: { id: ownerId } },
      body: { imageIds: ids },
    })
    if (error) toast.error(problemMessage(error, 'Sıralama kaydedilemedi.'))
    await refresh()
  }

  async function remove(imageId: string) {
    const { error } = await api.DELETE(
      kind === 'projects' ? '/projects/{id}/images/{imageId}' : '/listings/{id}/images/{imageId}',
      { params: { path: { id: ownerId, imageId } } },
    )
    if (error) {
      toast.error(problemMessage(error, 'Görsel silinemedi.'))
      return
    }
    setOpen(null)
    await refresh()
    toast.success('Görsel silindi')
  }

  const picker = (
    <input
      ref={input}
      type="file"
      accept="image/jpeg,image/png,image/webp"
      multiple
      className="sr-only"
      tabIndex={-1}
      onChange={(e) => {
        if (e.target.files?.length) void upload(e.target.files)
        e.target.value = ''
      }}
    />
  )
  const addButton = (
    <Button variant="outline" onClick={() => input.current?.click()} disabled={uploading > 0}>
      {uploading > 0 ? <Spinner data-icon="inline-start" /> : <ImagePlusIcon data-icon="inline-start" />}
      {uploading > 0 ? `${uploading} görsel yükleniyor` : 'Görsel ekle'}
    </Button>
  )

  if (images.length === 0) {
    return (
      <Empty className="border">
        {picker}
        <EmptyHeader>
          <EmptyMedia variant="icon">
            <ImagesIcon />
          </EmptyMedia>
          <EmptyTitle>Henüz görsel yok</EmptyTitle>
          <EmptyDescription>{emptyHint}</EmptyDescription>
        </EmptyHeader>
        {canEdit && <EmptyContent>{addButton}</EmptyContent>}
      </Empty>
    )
  }

  const current = open == null ? null : images[open]

  return (
    <section className="flex flex-col gap-3" aria-label="Görseller">
      {picker}
      <button
        type="button"
        className="overflow-hidden rounded-xl bg-muted focus-visible:ring-3 focus-visible:ring-ring/50 focus-visible:outline-none"
        onClick={() => setOpen(0)}
      >
        <img src={imageSrc(images[0])} alt={`${name} kapak görseli`} className="aspect-[16/10] w-full object-cover" />
      </button>
      <div className="-mx-4 flex gap-2 overflow-x-auto px-4 pb-1 md:mx-0 md:px-0">
        {images.map((image, index) => (
          <button
            key={image.id}
            type="button"
            className="shrink-0 overflow-hidden rounded-lg bg-muted focus-visible:ring-3 focus-visible:ring-ring/50 focus-visible:outline-none"
            onClick={() => setOpen(index)}
            aria-label={`${index + 1}. görseli aç`}
          >
            <img src={imageSrc(image)} alt="" loading="lazy" className="size-20 object-cover" />
          </button>
        ))}
      </div>
      {canEdit && <div>{addButton}</div>}

      <Dialog open={current != null} onOpenChange={(o) => !o && setOpen(null)}>
        <DialogContent className="max-w-3xl gap-3 p-3 sm:p-4">
          <DialogTitle className="sr-only">{name} görselleri</DialogTitle>
          <DialogDescription className="text-sm">
            {open != null && `${open + 1} / ${images.length}${open === 0 ? ', kapak görseli' : ''}`}
          </DialogDescription>
          {current && open != null && (
            <>
              <img src={imageSrc(current)} alt="" className="max-h-[70dvh] w-full rounded-lg bg-muted object-contain" />
              {canEdit && (
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex gap-2">
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={open === 0}
                    onClick={() => void move(open, -1).then(() => setOpen(open - 1))}
                  >
                    <ChevronLeftIcon data-icon="inline-start" />
                    Öne al
                  </Button>
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={open === images.length - 1}
                    onClick={() => void move(open, 1).then(() => setOpen(open + 1))}
                  >
                    Geriye al
                    <ChevronRightIcon data-icon="inline-end" />
                  </Button>
                </div>
                <Button variant="destructive" size="sm" onClick={() => void remove(current.id)}>
                  <Trash2Icon data-icon="inline-start" />
                  Sil
                </Button>
              </div>
              )}
            </>
          )}
        </DialogContent>
      </Dialog>
    </section>
  )
}
