import { useState } from 'react'
import { Link, createFileRoute, redirect } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeftIcon, EllipsisVerticalIcon, KeyRoundIcon, UserCheckIcon, UserPlusIcon, UserXIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { useMe, roleLabel } from '@/features/auth/session'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { Field, FieldDescription, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Separator } from '@/components/ui/separator'
import { Skeleton } from '@/components/ui/skeleton'
import { Spinner } from '@/components/ui/spinner'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { officeUsersQuery, officesQuery, type Office, type OfficeInput } from '@/features/platform/api'
import { OfficeFields } from '@/features/platform/office-fields'
import { OneTimePasswordDialog, type Credentials } from '@/features/platform/one-time-password-dialog'
import { UsageMeters } from '@/features/platform/usage-meters'
import type { TeamMember } from '@/features/team/api'

export const Route = createFileRoute('/_app/platform/$officeId')({
  beforeLoad: ({ context }) => {
    if (context.me.role !== 'SUPER_ADMIN') throw redirect({ to: '/customers' })
  },
  component: OfficePage,
})

function OfficePage() {
  const { officeId } = Route.useParams()
  const { data: offices, isPending } = useQuery(officesQuery)
  const office = offices?.find((o) => o.id === officeId)

  return (
    <div className="mx-auto flex w-full max-w-4xl flex-col gap-6 px-4 py-4 md:px-8 md:py-8">
      <Button asChild variant="ghost" size="sm" className="-ml-2 self-start">
        <Link to="/platform">
          <ArrowLeftIcon data-icon="inline-start" />
          Ofisler
        </Link>
      </Button>
      {isPending ? (
        <Skeleton className="h-64" />
      ) : !office ? (
        <p>Ofis bulunamadı.</p>
      ) : (
        <>
          <header className="flex flex-col gap-3">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-3xl font-semibold">{office.name}</h1>
              {!office.active && <Badge variant="destructive">Kapalı</Badge>}
            </div>
            <div className="rounded-xl border bg-card p-4">
              <UsageMeters office={office} />
            </div>
          </header>
          <Settings key={`${office.id}-${office.name}-${office.active}-${office.plan}`} office={office} />
          <Separator />
          <Users officeId={office.id} />
        </>
      )}
    </div>
  )
}

function Settings({ office }: { office: Office }) {
  const me = useMe()
  const queryClient = useQueryClient()
  const [value, setValue] = useState<OfficeInput>({
    name: office.name,
    active: office.active,
    plan: office.plan as OfficeInput['plan'],
    maxUsers: office.maxUsers ?? undefined,
    maxStorageMb: office.maxStorageMb ?? undefined,
    maxSttMinutes: office.maxSttMinutes ?? undefined,
  })
  const [saving, setSaving] = useState(false)
  const own = office.id === me.officeId

  async function save() {
    setSaving(true)
    const { data, error } = await api.PUT('/platform/offices/{id}', {
      params: { path: { id: office.id } },
      body: { ...value, name: value.name.trim() },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Ayarlar kaydedilemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: officesQuery.queryKey })
    toast.success(data.active ? 'Ofis ayarları kaydedildi' : 'Ofis kapatıldı; kullanıcıları giriş yapamaz')
  }

  return (
    <section className="flex flex-col gap-4" aria-labelledby="settings-title">
      <h2 id="settings-title" className="text-lg font-semibold">
        Paket ve kotalar
      </h2>
      <OfficeFields value={value} onChange={setValue} />
      <Field orientation="horizontal" data-disabled={own || undefined}>
        <Checkbox
          id="office-active"
          disabled={own}
          checked={value.active}
          onCheckedChange={(v) => setValue({ ...value, active: v === true })}
        />
        <div className="flex flex-col gap-1">
          <FieldLabel htmlFor="office-active">Ofis açık</FieldLabel>
          <FieldDescription>
            {own ? 'Kendi ofisinizi kapatamazsınız.' : 'Kapalı ofisin kullanıcıları giriş yapamaz; veriler silinmez.'}
          </FieldDescription>
        </div>
      </Field>
      <Button onClick={() => void save()} disabled={saving || !value.name.trim()} className="self-start">
        {saving && <Spinner data-icon="inline-start" />}
        Ayarları kaydet
      </Button>
    </section>
  )
}

function Users({ officeId }: { officeId: string }) {
  const queryClient = useQueryClient()
  const { data, isPending } = useQuery(officeUsersQuery(officeId))
  const [credentials, setCredentials] = useState<Credentials | null>(null)
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: officeUsersQuery(officeId).queryKey }),
      queryClient.invalidateQueries({ queryKey: officesQuery.queryKey }),
    ])

  async function setActive(member: TeamMember, active: boolean) {
    const { data: updated, error } = await api.PUT('/platform/offices/{id}/users/{userId}', {
      params: { path: { id: officeId, userId: member.id } },
      body: { fullName: member.fullName, role: member.role, active },
    })
    if (!updated) {
      toast.error(problemMessage(error, 'Değişiklik kaydedilemedi.'))
      return
    }
    await refresh()
  }

  async function resetPassword(member: TeamMember) {
    const { data: reset, error } = await api.POST('/platform/offices/{id}/users/{userId}/password', {
      params: { path: { id: officeId, userId: member.id } },
    })
    if (!reset) {
      toast.error(problemMessage(error, 'Parola sıfırlanamadı.'))
      return
    }
    setCredentials({ email: reset.user.email, fullName: reset.user.fullName, password: reset.temporaryPassword })
  }

  return (
    <section className="flex flex-col gap-4" aria-labelledby="users-title">
      <div className="flex items-center justify-between gap-2">
        <h2 id="users-title" className="text-lg font-semibold">
          Kullanıcılar
        </h2>
        <InviteDialog
          officeId={officeId}
          onInvited={async (c) => {
            await refresh()
            setCredentials(c)
          }}
        />
      </div>
      {isPending ? (
        <Skeleton className="h-32" />
      ) : (
        <ul className="flex flex-col divide-y rounded-xl border bg-card">
          {data?.map((member) => (
            <li key={member.id} className="flex items-center gap-3 px-4 py-3">
              <div className="flex min-w-0 flex-1 flex-col">
                <span className="truncate font-medium">{member.fullName}</span>
                <span className="truncate text-sm text-muted-foreground">{member.email}</span>
              </div>
              {!member.active && <Badge variant="outline">Pasif</Badge>}
              <Badge variant={member.role === 'AGENT' ? 'secondary' : 'default'}>{roleLabel[member.role]}</Badge>
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <Button variant="ghost" size="icon" aria-label={`${member.fullName} için işlemler`}>
                    <EllipsisVerticalIcon />
                  </Button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end">
                  <DropdownMenuGroup>
                    <DropdownMenuItem onSelect={() => void resetPassword(member)}>
                      <KeyRoundIcon />
                      Yeni parola oluştur
                    </DropdownMenuItem>
                    {member.active ? (
                      <DropdownMenuItem variant="destructive" onSelect={() => void setActive(member, false)}>
                        <UserXIcon />
                        Pasifleştir
                      </DropdownMenuItem>
                    ) : (
                      <DropdownMenuItem onSelect={() => void setActive(member, true)}>
                        <UserCheckIcon />
                        Yeniden aktifleştir
                      </DropdownMenuItem>
                    )}
                  </DropdownMenuGroup>
                </DropdownMenuContent>
              </DropdownMenu>
            </li>
          ))}
        </ul>
      )}
      <OneTimePasswordDialog credentials={credentials} onClose={() => setCredentials(null)} />
    </section>
  )
}

function InviteDialog({ officeId, onInvited }: { officeId: string; onInvited: (c: Credentials) => Promise<void> }) {
  const [open, setOpen] = useState(false)
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [role, setRole] = useState<'AGENT' | 'TENANT_ADMIN'>('AGENT')
  const [saving, setSaving] = useState(false)

  async function invite() {
    setSaving(true)
    const { data, error } = await api.POST('/platform/offices/{id}/users', {
      params: { path: { id: officeId } },
      body: { fullName: fullName.trim(), email: email.trim(), role },
    })
    setSaving(false)
    if (!data) {
      toast.error(problemMessage(error, 'Kullanıcı eklenemedi.'))
      return
    }
    setOpen(false)
    setFullName('')
    setEmail('')
    await onInvited({ email: data.user.email, fullName: data.user.fullName, password: data.temporaryPassword })
  }

  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger asChild>
        <Button variant="outline">
          <UserPlusIcon data-icon="inline-start" />
          Kullanıcı ekle
        </Button>
      </DialogTrigger>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Ofise kullanıcı ekle</DialogTitle>
          <DialogDescription>Geçici parola oluşturulur ve bir kez gösterilir.</DialogDescription>
        </DialogHeader>
        <FieldGroup>
          <Field>
            <FieldLabel htmlFor="invite-name">Ad soyad</FieldLabel>
            <Input id="invite-name" maxLength={120} value={fullName} onChange={(e) => setFullName(e.target.value)} />
          </Field>
          <Field>
            <FieldLabel htmlFor="invite-email">E-posta</FieldLabel>
            <Input
              id="invite-email"
              type="email"
              inputMode="email"
              autoCapitalize="none"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </Field>
          <Field>
            <FieldLabel>Rol</FieldLabel>
            <ToggleGroup
              type="single"
              variant="outline"
              value={role}
              onValueChange={(v) => v && setRole(v as 'AGENT' | 'TENANT_ADMIN')}
              className="w-full"
            >
              <ToggleGroupItem value="AGENT" className="flex-1">
                Danışman
              </ToggleGroupItem>
              <ToggleGroupItem value="TENANT_ADMIN" className="flex-1">
                Ofis yöneticisi
              </ToggleGroupItem>
            </ToggleGroup>
          </Field>
        </FieldGroup>
        <DialogFooter>
          <Button onClick={() => void invite()} disabled={saving || !fullName.trim() || !email.includes('@')}>
            {saving && <Spinner data-icon="inline-start" />}
            Kullanıcıyı ekle
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
