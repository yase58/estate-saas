import { useQuery } from '@tanstack/react-query'
import { customerTasksQuery } from './api'
import { TaskRow } from './task-row'

/** Open follow-ups of one customer, shown on the customer card. */
export function CustomerTasks({ customerId }: { customerId: string }) {
  const { data = [] } = useQuery(customerTasksQuery(customerId))
  if (data.length === 0) return null
  return (
    <section className="flex flex-col gap-3" aria-labelledby="customer-tasks-title">
      <h2 id="customer-tasks-title" className="text-lg font-semibold">
        Açık görevler
      </h2>
      <ul className="flex flex-col divide-y rounded-xl border bg-card">
        {data.map((t) => (
          <TaskRow key={t.id} task={t} showDay />
        ))}
      </ul>
    </section>
  )
}
