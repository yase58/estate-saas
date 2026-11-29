import { useState } from 'react'
import { createFileRoute, redirect } from '@tanstack/react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { EllipsisVerticalIcon, KeyRoundIcon, UserCheckIcon, UserXIcon } from 'lucide-react'
import { toast } from 'sonner'
import { api, problemMessage } from '@/api/client'
import { isOfficeAdmin, roleLabel, useMe } from '@/features/auth/session'
import { teamQuery, type TeamMember } from '@/features/team/api'
import { AddMemberDialog } from '@/features/team/add-member-dialog'
import { ResetPasswordDialog } from '@/features/team/reset-password-dialog'
import { Page } from '@/components/page'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { Skeleton } from '@/components/ui/skeleton'
import { Field, FieldDescription, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { officeUsageQuery, planLabel } from '@/features/platform/api'
import { UsageMeters } from '@/features/platform/usage-meters'

export const Route = createFileRoute('/_app/team')({
  beforeLoad: ({ context }) => {
    if (!isOfficeAdmin(context.me.role)) throw redirect({ to: '/customers' })
  },
  loader: ({ context }) => context.queryClient.ensureQueryData(teamQuery),
  component: TeamPage,
})

function TeamPage() {
  const me = useMe()
  const { data, isPending } = useQuery(teamQuery)
  const queryClient = useQueryClient()
  const [resetFor, setResetFor] = useState<TeamMember | null>(null)

  async function setActive(member: TeamMember, active: boolean) {
    const { data: updated, error } = await api.PUT('/users/{id}', {
      params: { path: { id: member.id } },
      body: { fullName: member.fullName, role: member.role, active },
    })
    if (!updated) {
      toast.error(problemMessage(error, 'Değişiklik kaydedilemedi.'))
      return
    }
    await queryClient.invalidateQueries({ queryKey: teamQuery.queryKey })
    toast.success(active ? `${member.fullName} yeniden aktif` : `${member.fullName} pasifleştirildi`)
  }

  return (
    <Page title="Ekip" action={<AddMemberDialog />}>
      <OfficeUsage />
      <CoolingSetting />
      {isPending ? (
        <Skeleton className="h-40" />
      ) : (
        <ul className="flex flex-col divide-y rounded-xl border bg-card">
          {data?.map((member) => (
            <li key={member.id} className="flex items-center gap-3 px-4 py-3">
              <div className="flex min-w-0 flex-1 flex-col">
                <span className="truncate font-medium">
                  {member.fullName}
                  {member.id === me.id && <span className="text-muted-foreground"> (siz)</span>}
                </span>
                <span className="truncate text-sm text-muted-foreground">{member.email}</span>
              </div>
              <div className="flex shrink-0 items-center gap-2">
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
                      <DropdownMenuItem onSelect={() => setResetFor(member)}>
                        <KeyRoundIcon />
                        Parolayı sıfırla
                      </DropdownMenuItem>
                      {member.id !== me.id &&
                        (member.active ? (
                          <DropdownMenuItem variant="destructive" onSelect={() => void setActive(member, false)}>
                            <UserXIcon />
                            Pasifleştir
                          </DropdownMenuItem>
                        ) : (
                          <DropdownMenuItem onSelect={() => void setActive(member, true)}>
                            <UserCheckIcon />
                            Yeniden aktifleştir
                          </DropdownMenuItem>
                        ))}
                    </DropdownMenuGroup>
                  </DropdownMenuContent>
                </DropdownMenu>
              </div>
            </li>
          ))}
        </ul>
      )}
      <ResetPasswordDialog member={resetFor} onClose={() => setResetFor(null)} />
    </Page>
  )
}

/** Plan limits of the office, so the admin sees why adding a member or uploading may be refused. */
function OfficeUsage() {
  const { data } = useQuery(officeUsageQuery)
  if (!data) return null
  return (
    <section className="flex flex-col gap-3 rounded-xl border bg-card p-4" aria-label="Paket kullanımı">
      <div className="flex items-center justify-between gap-2">
        <h2 className="font-semibold">Paket kullanımı</h2>
        <Badge variant="secondary">{planLabel[data.plan as keyof typeof planLabel]}</Badge>
      </div>
      <UsageMeters office={data} />
    </section>
  )
}

/** After how many days without contact a hot customer gets an automatic follow-up (morning briefing). */
function CoolingSetting() {
  const queryClient = useQueryClient()
  const { data } = useQuery({
    queryKey: ['office', 'settings'],
    queryFn: async () => (await api.GET('/office/settings')).data ?? null,
  })
  const [draft, setDraft] = useState<string | null>(null)
  if (!data) return null
  const value = draft ?? String(data.coolingAlertDays)
  const days = Number(value)
  const valid = Number.isInteger(days) && days >= 1 && days <= 90

  async function save() {
    const { data: saved, error } = await api.PUT('/office/settings', { body: { coolingAlertDays: days } })
    if (!saved) {
      toast.error(problemMessage(error, 'Kaydedilemedi.'))
      return
    }
    setDraft(null)
    await queryClient.invalidateQueries({ queryKey: ['office', 'settings'] })
    await queryClient.invalidateQueries({ queryKey: ['briefing'] })
    toast.success('Kaydedildi')
  }

  return (
    <section className="flex flex-col gap-3 rounded-xl border bg-card p-4" aria-label="Soğuyan müşteri uyarısı">
      <Field>
        <FieldLabel htmlFor="cooling-days">Soğuyan müşteri uyarısı</FieldLabel>
        <div className="flex gap-2">
          <Input
            id="cooling-days"
            type="number"
            inputMode="numeric"
            min={1}
            max={90}
            className="w-24"
            value={value}
            aria-invalid={!valid}
            onChange={(e) => setDraft(e.target.value)}
          />
          <Button variant="outline" onClick={() => void save()} disabled={!valid || draft == null}>
            Kaydet
          </Button>
        </div>
        <FieldDescription>
          Sıcak ve olumlu müşteri bu kadar gün aranmazsa danışmanına sabah otomatik takip görevi açılır.
        </FieldDescription>
      </Field>
    </section>
  )
}
