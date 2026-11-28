import { useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { UserPlusIcon } from 'lucide-react'
import { toast } from 'sonner'
import { z } from 'zod'
import { api, problemMessage } from '@/api/client'
import { teamQuery } from './api'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog'
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Spinner } from '@/components/ui/spinner'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'

const schema = z.object({
  fullName: z.string().trim().min(1, 'Ad soyad girin').max(120),
  email: z.email('Geçerli bir e-posta adresi girin'),
  role: z.enum(['AGENT', 'TENANT_ADMIN']),
  password: z.string().min(8, 'Parola en az 8 karakter olmalı').max(128),
})
type Values = z.infer<typeof schema>

export function AddMemberDialog() {
  const [open, setOpen] = useState(false)
  const queryClient = useQueryClient()
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { fullName: '', email: '', role: 'AGENT', password: '' },
  })
  const { errors, isSubmitting } = form.formState

  async function onSubmit(values: Values) {
    const { data, error } = await api.POST('/users', { body: values })
    if (!data) {
      toast.error(problemMessage(error, 'Kişi eklenemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: teamQuery.queryKey })
    toast.success(`${data.fullName} ekibe eklendi`)
    form.reset()
    setOpen(false)
  }

  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger asChild>
        <Button>
          <UserPlusIcon data-icon="inline-start" />
          Kişi ekle
        </Button>
      </DialogTrigger>
      <DialogContent>
        <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="flex flex-col gap-6">
          <DialogHeader>
            <DialogTitle>Ekibe kişi ekle</DialogTitle>
            <DialogDescription>E-posta adresini ve ilk parolasını kendisiyle paylaşın.</DialogDescription>
          </DialogHeader>
          <FieldGroup>
            <Field data-invalid={!!errors.fullName || undefined}>
              <FieldLabel htmlFor="member-name">Ad soyad</FieldLabel>
              <Input id="member-name" autoComplete="off" aria-invalid={!!errors.fullName} {...form.register('fullName')} />
              <FieldError errors={[errors.fullName]} />
            </Field>
            <Field data-invalid={!!errors.email || undefined}>
              <FieldLabel htmlFor="member-email">E-posta</FieldLabel>
              <Input
                id="member-email"
                type="email"
                inputMode="email"
                autoCapitalize="none"
                autoComplete="off"
                aria-invalid={!!errors.email}
                {...form.register('email')}
              />
              <FieldError errors={[errors.email]} />
            </Field>
            <Field>
              <FieldLabel>Rol</FieldLabel>
              <Controller
                control={form.control}
                name="role"
                render={({ field }) => (
                  <ToggleGroup
                    type="single"
                    variant="outline"
                    value={field.value}
                    onValueChange={(v) => v && field.onChange(v)}
                    className="w-full"
                  >
                    <ToggleGroupItem value="AGENT" className="flex-1">
                      Danışman
                    </ToggleGroupItem>
                    <ToggleGroupItem value="TENANT_ADMIN" className="flex-1">
                      Ofis yöneticisi
                    </ToggleGroupItem>
                  </ToggleGroup>
                )}
              />
              <FieldDescription>Danışman yalnızca kendisine atanan müşterileri görür.</FieldDescription>
            </Field>
            <Field data-invalid={!!errors.password || undefined}>
              <FieldLabel htmlFor="member-password">İlk parola</FieldLabel>
              <Input
                id="member-password"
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
              Kişiyi ekle
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
