import { api } from '@/api/client'

export const pushSupported = () =>
  typeof window !== 'undefined' && 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window

function keyBytes(base64url: string) {
  const base64 = base64url.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(base64url.length / 4) * 4, '=')
  return Uint8Array.from(atob(base64), (c) => c.charCodeAt(0))
}

/** Asks for permission, subscribes this browser and registers it; returns an error text or null. */
export async function enablePush(publicKey: string): Promise<string | null> {
  const permission = await Notification.requestPermission()
  if (permission !== 'granted') return 'Bildirim izni verilmedi. Tarayıcı ayarlarından izin verebilirsiniz.'
  const registration = await navigator.serviceWorker.ready
  const subscription =
    (await registration.pushManager.getSubscription()) ??
    (await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: keyBytes(publicKey) }))
  const json = subscription.toJSON()
  const { error } = await api.POST('/push/subscriptions', {
    body: { endpoint: subscription.endpoint, p256dh: json.keys?.p256dh ?? '', auth: json.keys?.auth ?? '' },
  })
  return error ? 'Bu cihaz kaydedilemedi.' : null
}

export async function disablePush() {
  const registration = await navigator.serviceWorker.getRegistration()
  const subscription = await registration?.pushManager.getSubscription()
  if (!subscription) return
  await api.DELETE('/push/subscriptions', { params: { query: { endpoint: subscription.endpoint } } })
  await subscription.unsubscribe()
}

export async function thisBrowserSubscribed() {
  if (!pushSupported()) return false
  const registration = await navigator.serviceWorker.getRegistration()
  return !!(await registration?.pushManager.getSubscription())
}
