import { Link, createFileRoute, useNavigate } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { Building2Icon, PlusIcon } from 'lucide-react'
import { z } from 'zod'
import { Page } from '@/components/page'
import { Button } from '@/components/ui/button'
import { Empty, EmptyContent, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Skeleton } from '@/components/ui/skeleton'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { projectListQuery } from '@/features/projects/api'
import {
  CATEGORIES,
  categoryLabel,
  formatDelivery,
  formatPriceRange,
  imageSrc,
  type Project,
} from '@/features/projects/format'

export const Route = createFileRoute('/_app/projects/')({
  validateSearch: z.object({
    category: z.enum(['RESIDENTIAL', 'COMMERCIAL', 'MIXED', 'VILLA', 'LAND']).optional().catch(undefined),
  }),
  component: ProjectsPage,
})

function ProjectsPage() {
  const { category } = Route.useSearch()
  const navigate = useNavigate({ from: Route.fullPath })
  const { data: projects, isPending } = useQuery(projectListQuery(category))

  return (
    <Page
      title="Projeler"
      action={
        <Button asChild>
          <Link to="/projects/new">
            <PlusIcon data-icon="inline-start" />
            Yeni proje
          </Link>
        </Button>
      }
    >
      <div className="-mx-4 overflow-x-auto px-4 md:mx-0 md:px-0">
        <ToggleGroup
          type="single"
          variant="outline"
          size="sm"
          value={category ?? ''}
          onValueChange={(v) =>
            void navigate({ search: { category: (v || undefined) as typeof category }, replace: true })
          }
          className="w-max"
          aria-label="Kategoriye göre süz"
        >
          {CATEGORIES.map((c) => (
            <ToggleGroupItem key={c} value={c}>
              {categoryLabel[c]}
            </ToggleGroupItem>
          ))}
        </ToggleGroup>
      </div>

      {isPending ? (
        <div className="grid gap-4 sm:grid-cols-2">
          <Skeleton className="aspect-[4/3]" />
          <Skeleton className="aspect-[4/3]" />
        </div>
      ) : !projects?.length ? (
        <Empty>
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <Building2Icon />
            </EmptyMedia>
            <EmptyTitle>{category ? `${categoryLabel[category]} projesi yok` : 'Henüz proje yok'}</EmptyTitle>
            <EmptyDescription>
              Sattığınız projeleri ekleyin; fiyatı, ödeme planını ve görselleri tek yerde tutun.
            </EmptyDescription>
          </EmptyHeader>
          <EmptyContent>
            <Button asChild>
              <Link to="/projects/new">
                <PlusIcon data-icon="inline-start" />
                Yeni proje
              </Link>
            </Button>
          </EmptyContent>
        </Empty>
      ) : (
        <ul className="grid gap-4 sm:grid-cols-2">
          {projects.map((p) => (
            <ProjectCard key={p.id} project={p} />
          ))}
        </ul>
      )}
    </Page>
  )
}

function ProjectCard({ project: p }: { project: Project }) {
  const cover = p.images[0]
  const price = formatPriceRange(p)
  const delivery = formatDelivery(p.deliveryDate)
  return (
    <li>
      <Link
        to="/projects/$projectId"
        params={{ projectId: p.id }}
        className="group flex h-full flex-col overflow-hidden rounded-xl border bg-card focus-visible:ring-3 focus-visible:ring-ring/50 focus-visible:outline-none"
      >
        <div className="relative aspect-[16/10] bg-muted">
          {cover ? (
            <img src={imageSrc(cover)} alt="" loading="lazy" className="size-full object-cover" />
          ) : (
            <div className="flex size-full items-center justify-center text-muted-foreground">
              <Building2Icon className="size-10" aria-hidden="true" />
            </div>
          )}
          <span className="absolute top-3 left-3 rounded-md bg-background/90 px-2 py-0.5 text-xs font-medium">
            {categoryLabel[p.category]}
          </span>
        </div>
        <div className="flex flex-1 flex-col gap-1 p-4">
          <h2 className="font-heading text-lg font-semibold group-hover:underline">{p.name}</h2>
          {p.location && <p className="text-sm text-muted-foreground">{p.location}</p>}
          <div className="mt-auto flex flex-wrap justify-between gap-x-4 gap-y-1 pt-2 text-sm">
            <span className="font-medium tabular-nums">{price || 'Fiyat belirtilmedi'}</span>
            {delivery && <span className="text-muted-foreground">Teslim {delivery}</span>}
          </div>
        </div>
      </Link>
    </li>
  )
}
