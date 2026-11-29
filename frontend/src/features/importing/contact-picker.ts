/** Contact Picker API (Android Chrome): lets the agent pick people from the phone's address book. */
type PickedContact = { name?: string[]; tel?: string[]; email?: string[] }
type ContactsManager = {
  select: (props: string[], options: { multiple: boolean }) => Promise<PickedContact[]>
}

export function contactPickerSupported(): boolean {
  return typeof navigator !== 'undefined' && 'contacts' in navigator && 'ContactsManager' in window
}

export async function pickContacts(): Promise<{ name?: string; phone?: string; email?: string }[]> {
  const manager = (navigator as unknown as { contacts: ContactsManager }).contacts
  const picked = await manager.select(['name', 'tel', 'email'], { multiple: true })
  return picked.map((c) => ({ name: c.name?.[0], phone: c.tel?.[0], email: c.email?.[0] }))
}
