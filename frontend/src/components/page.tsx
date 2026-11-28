import type { ReactNode } from 'react'

/** Page frame: title row with an optional primary action, then content. */
export function Page({ title, action, children }: { title: string; action?: ReactNode; children: ReactNode }) {
  return (
    <div className="mx-auto flex w-full max-w-4xl flex-col gap-6 px-4 py-6 md:px-8 md:py-10">
      <div className="flex items-center justify-between gap-4">
        <h1 className="text-2xl font-semibold md:text-3xl">{title}</h1>
        {action}
      </div>
      {children}
    </div>
  )
}
