import { createFileRoute } from '@tanstack/react-router'
import { Page } from '@/components/page'
import { CalendarSection } from '@/features/connections/calendar-section'
import { WhatsAppSection } from '@/features/connections/whatsapp-section'

export const Route = createFileRoute('/_app/connections')({
  component: ConnectionsPage,
})

/** The user's own links to outside apps: phone calendar and WhatsApp Business. */
function ConnectionsPage() {
  return (
    <Page title="Bağlantılar">
      <WhatsAppSection />
      <CalendarSection />
    </Page>
  )
}
