import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { toast } from 'sonner'
import { z } from 'zod'
import { api, problemMessage } from '@/api/client'
import type { TeamMember } from './api'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Field, FieldError, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Spinner } from '@/components/ui/spinner'

const schema = z.object({ password: z.string().min(8, 'Parola en az 8 karakter olmalı').max(128) })
type Values = z.infer<typeof schema>

export function ResetPasswordDialog({ member, onClose }: { member: TeamMember | null; onClose: () => void }) {
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { password: '' } })
  const { errors, isSubmitting } = form.formState

  async function onSubmit(values: Values) {
    if (!member) return
    const { error, response } = await api.POST('/users/{id}/password', {
      params: { path: { id: member.id } },
      body: values,
    })
    if (!response.ok) {
      toast.error(problemMessage(error, 'Parola değiştirilemedi.'))
      return
    }
    toast.success(`${member.fullName} için yeni parola kaydedildi`)
    form.reset()
    onClose()
  }

  return (
    <Dialog open={member !== null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="flex flex-col gap-6">
          <DialogHeader>
            <DialogTitle>Parolayı sıfırla</DialogTitle>
            <DialogDescription>
              {member?.fullName} açık olan tüm oturumlarından çıkarılır ve yeni parolayla giriş yapar.
            </DialogDescription>
          </DialogHeader>
          <FieldGroup>
            <Field data-invalid={!!errors.password || undefined}>
              <FieldLabel htmlFor="new-password">Yeni parola</FieldLabel>
              <Input
                id="new-password"
                type="text"
                autoComplete="new-password"
                aria-invalid={!!errors.password}
                {...form.register('password')}
              />
              <FieldError errors={[errors.password]} />
            </Field>
          </FieldGroup>
          <DialogFooter>
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting && <Spinner data-icon="inline-start" />}
              Parolayı kaydet
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
