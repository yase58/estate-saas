import { Bar, BarChart, Cell, LabelList, XAxis, YAxis } from 'recharts'
import { ChartContainer, ChartTooltip, ChartTooltipContent, type ChartConfig } from '@/components/ui/chart'

export type BarItem = { label: string; count: number; color?: string }

/**
 * Horizontal bars with the count at the end: categories read left to right on a phone, and the numbers stay
 * readable without a tooltip.
 */
export function BarList({ items, unit, label }: { items: BarItem[]; unit: string; label: string }) {
  const config = { count: { label: unit, color: 'var(--chart-1)' } } satisfies ChartConfig
  return (
    <ChartContainer config={config} className="aspect-auto w-full" style={{ height: Math.max(items.length * 36, 72) }}>
      <BarChart data={items} layout="vertical" margin={{ left: 0, right: 40, top: 0, bottom: 0 }} accessibilityLayer title={label}>
        <YAxis dataKey="label" type="category" width={132} tickLine={false} axisLine={false} tick={{ fontSize: 13 }} />
        <XAxis type="number" hide allowDecimals={false} />
        <ChartTooltip cursor={false} content={<ChartTooltipContent hideLabel={false} />} />
        <Bar dataKey="count" radius={4} fill="var(--color-count)" isAnimationActive={false}>
          {items.map((item) => (
            <Cell key={item.label} fill={item.color ?? 'var(--color-count)'} />
          ))}
          <LabelList dataKey="count" position="right" className="fill-foreground" fontSize={13} />
        </Bar>
      </BarChart>
    </ChartContainer>
  )
}
