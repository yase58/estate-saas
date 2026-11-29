import { useState } from 'react'
import { Link, createFileRoute, redirect } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Building2Icon, PlusIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { Page } from '@/components/page'
import { Badge } from '@/components/ui/badge'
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
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from '@/components/ui/empty'
import { Field, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Separator } from '@/components/ui/separator'
import { Skeleton } from '@/components/ui/skeleton'
import { Spinner } from '@/components/ui/spinner'
import { officesQuery, planLabel, type OfficeInput } from '@/features/platform/api'
import { OfficeFields } from '@/features/platform/office-fields'
import { OneTimePasswordDialog, type Credentials } from '@/features/platform/one-time-password-dialog'
import { UsageMeters } from '@/features/platform/usage-meters'

export const Route = createFileRoute('/_app/platform/')({
  beforeLoad: ({ context }) => {
    if (context.me.role !== 'SUPER_ADMIN') throw redirect({ to: '/customers' })
  },
  component: OfficesPage,
})

function OfficesPage() {
  const { data, isPending } = useQuery(officesQuery)
  const [credentials, setCredentials] = useState<Credentials | null>(null)

  return (
    <Page title="Ofisler" action={<NewOfficeDialog onCreated={setCredentials} />}>
      {isPending ? (
        <Skeleton className="h-48" />
      ) : !data?.length ? (
        <Empty className="border">
          <EmptyHeader>
            <EmptyMedia variant="icon">
              <Building2Icon />
            </EmptyMedia>
            <EmptyTitle>Henüz ofis yok</EmptyTitle>
            <EmptyDescription>İlk ofisi ekleyin; yöneticisine giriş bilgilerini iletirsiniz.</EmptyDescription>
          </EmptyHeader>
        </Empty>
      ) : (
        <ul className="grid gap-3 md:grid-cols-2">
          {data.map((office) => (
            <li key={office.id}>
              <Link
                to="/platform/$officeId"
                params={{ officeId: office.id }}
                className="flex h-full flex-col gap-3 rounded-xl border bg-card p-4 hover:bg-accent/40 focus-visible:ring-3 focus-visible:ring-ring/50 focus-visible:outline-none"
              >
                <div className="flex items-start justify-between gap-2">
                  <span className="font-semibold">{office.name}</span>
                  <div className="flex shrink-0 gap-1.5">
                    {!office.active && <Badge variant="destructive">Kapalı</Badge>}
                    <Badge variant="secondary">{planLabel[office.plan as keyof typeof planLabel]}</Badge>
                  </div>
                </div>
                <Separator />
                <UsageMeters office={office} />
              </Link>
            </li>
          ))}
        </ul>
      )}
      <OneTimePasswordDialog credentials={credentials} onClose={() => setCredentials(null)} />
    </Page>
  )
}

const EMPTY: OfficeInput = { name: '', active: true, plan: 'TRIAL' }

function NewOfficeDialog({ onCreated }: { onCreated: (c: Credentials) => void }) {
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const [office, setOffice] = useState<OfficeInput>(EMPTY)
  const [adminName, setAdminName] = useState('')
  const [adminEmail, setAdminEmail] = useState('')
  const [saving, setSaving] = useState(false)
  const ready = office.name.trim() && adminName.trim() && adminEmail.includes('@')

  async function create() {
    setSaving(true)
    const { data, error } = await api.POST('/platform/offices', {
      body: { office: { ...office, name: office.name.trim() }, adminName: adminName.trim(), adminEmail: adminEmail.trim() },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Ofis oluşturulamadı.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: officesQuery.queryKey })
    setOpen(false)
    setOffice(EMPTY)
    setAdminName('')
    setAdminEmail('')
    onCreated({ email: data.user.email, fullName: data.user.fullName, password: data.temporaryPassword })
  }

  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger asChild>
        <Button>
          <PlusIcon data-icon="inline-start" />
          Yeni ofis
        </Button>
      </DialogTrigger>
      <DialogContent className="max-h-[90dvh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle>Yeni ofis</DialogTitle>
          <DialogDescription>Ofis ve ilk yöneticisi birlikte oluşturulur; parola bir kez gösterilir.</DialogDescription>
        </DialogHeader>
        <OfficeFields value={office} onChange={setOffice} />
        <Separator />
        <FieldGroup>
          <Field>
            <FieldLabel htmlFor="admin-name">Yöneticinin adı soyadı</FieldLabel>
            <Input id="admin-name" maxLength={120} value={adminName} onChange={(e) => setAdminName(e.target.value)} />
          </Field>
          <Field>
            <FieldLabel htmlFor="admin-email">Yöneticinin e-postası</FieldLabel>
            <Input
              id="admin-email"
              type="email"
              inputMode="email"
              autoCapitalize="none"
              value={adminEmail}
              onChange={(e) => setAdminEmail(e.target.value)}
            />
          </Field>
        </FieldGroup>
        <DialogFooter>
          <Button onClick={() => void create()} disabled={saving || !ready}>
            {saving && <Spinner data-icon="inline-start" />}
            Ofisi oluştur
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
