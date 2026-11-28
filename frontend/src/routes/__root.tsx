import type { QueryClient } from '@tanstack/react-query'
import { Outlet, createRootRouteWithContext } from '@tanstack/react-router'

export const Route = createRootRouteWithContext<{ queryClient: QueryClient }>()({
  component: () => <Outlet />,
  notFoundComponent: () => (
    <main className="grid min-h-dvh place-items-center p-6 text-center">
      <div className="flex flex-col gap-2">
        <h1 className="text-2xl font-semibold">Sayfa bulunamadı</h1>
        <p className="text-muted-foreground">Adres yanlış ya da sayfa kaldırılmış.</p>
      </div>
    </main>
  ),
})
