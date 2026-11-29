import { Link } from '@tanstack/react-router'

const TABS = [
  { to: '/listings', label: 'İlanlar' },
  { to: '/inquiries', label: 'Talepler' },
  { to: '/projects', label: 'Projeler' },
  { to: '/pool', label: 'Havuz' },
] as const

/** Switches between the stock lists and the shared pool; on phones they share one tab ("Portföy"). */
export function PortfolioTabs() {
  return (
    <nav aria-label="Portföy" className="flex gap-1 rounded-lg bg-muted p-1 md:hidden">
      {TABS.map((t) => (
        <Link
          key={t.to}
          to={t.to}
          className="flex-1 rounded-md px-3 py-1.5 text-center text-sm text-muted-foreground data-[status=active]:bg-background data-[status=active]:font-medium data-[status=active]:text-foreground data-[status=active]:shadow-sm"
        >
          {t.label}
        </Link>
      ))}
    </nav>
  )
}
