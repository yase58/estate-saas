import { Link, Outlet, createFileRoute, redirect, useNavigate, useRouterState } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import {
  Building2Icon,
  CableIcon,
  BuildingIcon,
  CalendarCheckIcon,
  ChartColumnIcon,
  ContactIcon,
  FileTextIcon,
  HandshakeIcon,
  HomeIcon,
  LayersIcon,
  SearchCheckIcon,
  LogOutIcon,
  MicIcon,
  NetworkIcon,
  ScrollTextIcon,
  UsersIcon,
} from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { api } from '@/api/client'
import { disablePush, pushSupported } from '@/features/briefing/push'
import { isOfficeAdmin, meQuery, roleLabel, useMe } from '@/features/auth/session'
import { Wordmark } from '@/components/brand'
import { Avatar, AvatarFallback } from '@/components/ui/avatar'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'

export const Route = createFileRoute('/_app')({
  beforeLoad: async ({ context, location }) => {
    const me = await context.queryClient.ensureQueryData(meQuery)
    if (!me) throw redirect({ to: '/login', search: { redirect: location.href } })
    // the platform operator administers offices only; the office screens are not for it
    if (me.role === 'SUPER_ADMIN' && !location.pathname.startsWith('/platform')) throw redirect({ to: '/platform' })
    return { me }
  },
  component: AppLayout,
})

type NavItem = {
  to: '/customers' | '/note' | '/tasks' | '/matches' | '/listings' | '/inquiries' | '/projects' | '/pool' | '/reports' | '/connections' | '/team' | '/templates' | '/audit' | '/platform'
  label: string
  icon: LucideIcon
  adminOnly?: boolean
  /** platform operator only */
  operatorOnly?: boolean
  /** shown in the phone tab bar; the rest is in the account menu there */
  tab?: boolean
  /** behind the single "Portföy" tab on phones */
  portfolio?: boolean
}

const NAV: NavItem[] = [
  { to: '/customers', label: 'Müşteriler', icon: ContactIcon, tab: true },
  { to: '/note', label: 'Not', icon: MicIcon, tab: true },
  { to: '/tasks', label: 'Görevler', icon: CalendarCheckIcon, tab: true },
  { to: '/matches', label: 'Eşleşmeler', icon: HandshakeIcon, tab: true },
  { to: '/listings', label: 'İlanlar', icon: HomeIcon, portfolio: true },
  { to: '/inquiries', label: 'Talepler', icon: SearchCheckIcon, portfolio: true },
  { to: '/projects', label: 'Projeler', icon: Building2Icon, portfolio: true },
  { to: '/pool', label: 'Ortak havuz', icon: NetworkIcon, portfolio: true },
  { to: '/reports', label: 'Raporlar', icon: ChartColumnIcon },
  { to: '/connections', label: 'Bağlantılar', icon: CableIcon },
  { to: '/team', label: 'Ekip', icon: UsersIcon, adminOnly: true },
  { to: '/templates', label: 'Şablonlar', icon: FileTextIcon, adminOnly: true },
  { to: '/audit', label: 'Erişim kayıtları', icon: ScrollTextIcon, adminOnly: true },
  { to: '/platform', label: 'Ofisler', icon: BuildingIcon, operatorOnly: true },
]

const allowed = (item: NavItem, role: string) =>
  (role !== 'SUPER_ADMIN' || !!item.operatorOnly) &&
  (!item.adminOnly || isOfficeAdmin(role as Parameters<typeof isOfficeAdmin>[0])) &&
  (!item.operatorOnly || role === 'SUPER_ADMIN')

/** One phone tab for listings, inquiries and projects; the pages switch between them with PortfolioTabs. */
const PORTFOLIO_TAB = { to: '/listings', label: 'Portföy', icon: LayersIcon } as const

const TAB_CLASS =
  'flex h-16 flex-1 flex-col items-center justify-center gap-1 text-xs text-muted-foreground data-[status=active]:font-semibold data-[status=active]:text-primary'

function initials(name: string) {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toLocaleUpperCase('tr-TR'))
    .join('')
}

function AppLayout() {
  const me = useMe()
  const pathname = useRouterState({ select: (s) => s.location.pathname })
  const items = NAV.filter((item) => allowed(item, me.role))

  return (
    <div className="flex min-h-dvh flex-col md:flex-row">
      {/* desktop rail */}
      <aside className="hidden w-60 shrink-0 flex-col gap-8 border-r bg-sidebar p-5 md:flex">
        <Wordmark className="text-2xl" />
        <nav className="flex flex-col gap-1" aria-label="Ana menü">
          {items.map((item) => (
            <Link
              key={item.to}
              to={item.to}
              className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-sidebar-foreground hover:bg-sidebar-accent data-[status=active]:bg-sidebar-accent data-[status=active]:font-semibold"
            >
              <item.icon className="size-4" aria-hidden="true" />
              {item.label}
            </Link>
          ))}
        </nav>
        <div className="mt-auto">
          <UserMenu />
        </div>
      </aside>

      {/* phone top bar */}
      <header className="sticky top-0 z-10 flex items-center justify-between border-b bg-background/95 px-4 pt-[env(safe-area-inset-top)] backdrop-blur md:hidden">
        <div className="flex h-14 items-center">
          <Wordmark className="text-xl" />
        </div>
        <UserMenu compact />
      </header>

      <main className="flex-1 pb-[calc(4.5rem+env(safe-area-inset-bottom))] md:pb-0">
        <Outlet />
      </main>

      {/* phone tab bar; the platform operator has one screen, reached from the account menu */}
      <nav
        aria-label="Ana menü"
        hidden={me.role === 'SUPER_ADMIN'}
        className="fixed inset-x-0 bottom-0 z-10 flex border-t bg-background/95 pb-[env(safe-area-inset-bottom)] backdrop-blur md:hidden"
      >
        {items
          .filter((item) => item.tab)
          .map((item) => (
            <Link key={item.to} to={item.to} className={TAB_CLASS}>
              <item.icon className="size-5" aria-hidden="true" />
              {item.label}
            </Link>
          ))}
        <Link
          to={PORTFOLIO_TAB.to}
          className={TAB_CLASS}
          data-status={/^\/(listings|inquiries|projects|pool)(\/|$)/.test(pathname) ? 'active' : undefined}
        >
          <PORTFOLIO_TAB.icon className="size-5" aria-hidden="true" />
          {PORTFOLIO_TAB.label}
        </Link>
      </nav>
    </div>
  )
}

function UserMenu({ compact = false }: { compact?: boolean }) {
  const me = useMe()
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const menuItems = NAV.filter((item) => !item.tab && !item.portfolio && allowed(item, me.role))

  async function logout() {
    // the next person on this device must not get this user's notices
    if (pushSupported()) await disablePush().catch(() => undefined)
    await api.POST('/auth/logout')
    queryClient.clear()
    queryClient.setQueryData(meQuery.queryKey, null)
    await navigate({ to: '/login' })
  }

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" className={compact ? 'size-10 rounded-full p-0' : 'h-auto w-full justify-start gap-3 px-2 py-2'}>
          <Avatar className="size-8">
            <AvatarFallback>{initials(me.fullName)}</AvatarFallback>
          </Avatar>
          {!compact && (
            <span className="flex min-w-0 flex-col items-start text-left">
              <span className="w-full truncate text-sm font-medium">{me.fullName}</span>
              <span className="w-full truncate text-xs text-muted-foreground">{me.officeName}</span>
            </span>
          )}
          <span className="sr-only">Hesap menüsü</span>
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-60">
        <DropdownMenuLabel className="flex flex-col gap-0.5">
          <span className="truncate">{me.fullName}</span>
          <span className="truncate text-xs font-normal text-muted-foreground">
            {roleLabel[me.role]}, {me.officeName}
          </span>
        </DropdownMenuLabel>
        <DropdownMenuSeparator />
        {compact && menuItems.length > 0 && (
          <>
            <DropdownMenuGroup>
              {menuItems.map((item) => (
                <DropdownMenuItem key={item.to} asChild>
                  <Link to={item.to}>
                    <item.icon />
                    {item.label}
                  </Link>
                </DropdownMenuItem>
              ))}
            </DropdownMenuGroup>
            <DropdownMenuSeparator />
          </>
        )}
        <DropdownMenuGroup>
          <DropdownMenuItem onSelect={() => void logout()}>
            <LogOutIcon />
            Çıkış yap
          </DropdownMenuItem>
        </DropdownMenuGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
