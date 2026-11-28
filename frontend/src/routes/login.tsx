import { useState } from 'react'
import { createFileRoute, redirect, useNavigate } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { api } from '@/api/client'
import { meQuery } from '@/features/auth/session'
import { Wordmark } from '@/components/brand'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Field, FieldError, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Spinner } from '@/components/ui/spinner'

const searchSchema = z.object({ redirect: z.string().optional() })

export const Route = createFileRoute('/login')({
  validateSearch: searchSchema,
  beforeLoad: async ({ context, search }) => {
    const me = await context.queryClient.ensureQueryData(meQuery)
    if (me) throw redirect({ to: safeRedirect(search.redirect) })
  },
  component: LoginPage,
})

/** Only same-app paths are allowed as a post-login target. */
function safeRedirect(target: string | undefined): string {
  return target && target.startsWith('/') && !target.startsWith('//') ? target : '/'
}

const formSchema = z.object({
  email: z.email('Geçerli bir e-posta adresi girin'),
  password: z.string().min(1, 'Parolanızı girin'),
})
type FormValues = z.infer<typeof formSchema>

function LoginPage() {
  const search = Route.useSearch()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [failed, setFailed] = useState<string | null>(null)
  const form = useForm<FormValues>({ resolver: zodResolver(formSchema), defaultValues: { email: '', password: '' } })
  const { errors, isSubmitting } = form.formState

  async function onSubmit(values: FormValues) {
    setFailed(null)
    const { data, response } = await api.POST('/auth/login', { body: values })
    if (!data) {
      setFailed(
        response.status === 401
          ? 'E-posta ya da parola hatalı.'
          : 'Giriş yapılamadı. Bağlantınızı kontrol edip tekrar deneyin.',
      )
      return
    }
    queryClient.setQueryData(meQuery.queryKey, data)
    await navigate({ to: safeRedirect(search.redirect) })
  }

  return (
    <main className="flex min-h-dvh flex-col px-6 pt-[max(3rem,env(safe-area-inset-top))] pb-10 sm:items-center sm:justify-center sm:pt-10">
      <div className="flex w-full max-w-sm flex-col gap-10">
        <header className="flex flex-col gap-3">
          <Wordmark className="text-4xl" />
          <p className="text-muted-foreground">Müşterileriniz, notlarınız ve takipleriniz tek yerde.</p>
        </header>

        <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="flex flex-col gap-6">
          {failed && (
            <Alert variant="destructive">
              <AlertDescription>{failed}</AlertDescription>
            </Alert>
          )}
          <FieldGroup>
            <Field data-invalid={!!errors.email || undefined}>
              <FieldLabel htmlFor="email">E-posta</FieldLabel>
              <Input
                id="email"
                type="email"
                inputMode="email"
                autoComplete="username"
                autoCapitalize="none"
                className="h-11"
                aria-invalid={!!errors.email}
                {...form.register('email')}
              />
              <FieldError errors={[errors.email]} />
            </Field>
            <Field data-invalid={!!errors.password || undefined}>
              <FieldLabel htmlFor="password">Parola</FieldLabel>
              <Input
                id="password"
                type="password"
                autoComplete="current-password"
                className="h-11"
                aria-invalid={!!errors.password}
                {...form.register('password')}
              />
              <FieldError errors={[errors.password]} />
            </Field>
          </FieldGroup>
          <Button type="submit" size="lg" className="h-11" disabled={isSubmitting}>
            {isSubmitting && <Spinner data-icon="inline-start" />}
            Giriş yap
          </Button>
          <p className="text-sm text-muted-foreground">
            Hesabınız yoksa ya da parolanızı unuttuysanız ofis yöneticinize başvurun.
          </p>
        </form>
      </div>
    </main>
  )
}
