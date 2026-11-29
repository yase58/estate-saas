import { z } from 'zod'
import { formatAmount, parseAmount, type Customer, type CustomerInput } from './format'

const amount = z
  .string()
  .refine((s) => s.trim() === '' || (parseAmount(s) ?? 0) < 1e13, 'Tutar çok büyük')

export const schema = z
  .object({
    fullName: z.string().trim().min(1, 'Ad soyad girin').max(160),
    phone: z.string().max(32),
    email: z.union([z.literal(''), z.email('Geçerli bir e-posta adresi girin')]),
    temperature: z.enum(['COLD', 'WARM', 'HOT', 'POSITIVE', 'PASSIVE']),
    score: z.number().int().min(0).max(100),
    budgetMin: amount,
    budgetMax: amount,
    budgetNote: z.string().max(1000),
    tags: z.array(z.string()).max(20),
    description: z.string().max(100_000),
    ownerUserId: z.string(),
    source: z.string().max(120),
  })
  .refine(
    (v) => {
      const min = parseAmount(v.budgetMin)
      const max = parseAmount(v.budgetMax)
      return min == null || max == null || min <= max
    },
    { path: ['budgetMax'], message: 'En yüksek bütçe en düşükten küçük olamaz' },
  )

export type CustomerFormValues = z.infer<typeof schema>

export function toFormValues(c?: Customer): CustomerFormValues {
  return {
    fullName: c?.fullName ?? '',
    phone: c?.phone ?? '',
    email: c?.email ?? '',
    temperature: c?.temperature ?? 'WARM',
    score: c?.score ?? 50,
    budgetMin: formatAmount(c?.budgetMin),
    budgetMax: formatAmount(c?.budgetMax),
    budgetNote: c?.budgetNote ?? '',
    tags: c?.tags ?? [],
    description: c?.description ?? '',
    ownerUserId: c?.ownerUserId ?? '',
    source: c?.source ?? '',
  }
}

export function toRequest(v: CustomerFormValues): CustomerInput {
  return {
    fullName: v.fullName.trim(),
    phone: v.phone.trim() || undefined,
    email: v.email.trim() || undefined,
    temperature: v.temperature,
    score: v.score,
    budgetMin: parseAmount(v.budgetMin),
    budgetMax: parseAmount(v.budgetMax),
    budgetNote: v.budgetNote.trim() || undefined,
    tags: v.tags,
    description: v.description,
    ownerUserId: v.ownerUserId || undefined,
    source: v.source.trim() || undefined,
  }
}
