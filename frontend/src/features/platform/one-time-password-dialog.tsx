import { CopyIcon } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

export type Credentials = { email: string; fullName: string; password: string }

/** Shows a generated password once; it is not stored anywhere readable afterwards. */
export function OneTimePasswordDialog({ credentials, onClose }: { credentials: Credentials | null; onClose: () => void }) {
  return (
    <Dialog open={credentials != null} onOpenChange={(o) => !o && onClose()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{credentials?.fullName} için giriş bilgileri</DialogTitle>
          <DialogDescription>
            Parola yalnızca şimdi gösterilir. Kişiye iletin; ilk girişten sonra değiştirmesini isteyin.
          </DialogDescription>
        </DialogHeader>
        {credentials && (
          <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-2 rounded-lg bg-muted p-4">
            <dt className="text-muted-foreground">E-posta</dt>
            <dd className="break-all">{credentials.email}</dd>
            <dt className="text-muted-foreground">Parola</dt>
            <dd className="font-mono text-lg tracking-wide select-all">{credentials.password}</dd>
          </dl>
        )}
        <DialogFooter>
          <Button
            variant="outline"
            onClick={() => {
              if (!credentials) return
              void navigator.clipboard
                .writeText(`E-posta: ${credentials.email}\nParola: ${credentials.password}`)
                .then(() => toast.success('Kopyalandı'))
            }}
          >
            <CopyIcon data-icon="inline-start" />
            Kopyala
          </Button>
          <Button onClick={onClose}>Tamam</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
