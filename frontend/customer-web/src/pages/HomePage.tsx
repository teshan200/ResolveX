import { useNavigate } from 'react-router-dom'
import { QrCodeIcon, SearchIcon } from '../components/icons'
import { Button, Card } from '../components/ui'

// The plain address of the app (no QR code in it). A guest normally arrives by scanning a QR code, which opens
// /f/<code>, so this only tells them what to do.
export function HomePage() {
  const navigate = useNavigate()

  return (
    <div className="p-4">
      <Card className="flex flex-col items-center gap-4 px-5 py-8 text-center">
        <span className="flex size-16 items-center justify-center rounded-xl bg-brand-subtle text-content-brand">
          <QrCodeIcon className="size-8" />
        </span>

        <div className="flex flex-col gap-2">
          <h1 className="text-xl/7 font-semibold tracking-tight text-content">Scan a QR code to give feedback</h1>
          <p className="text-sm/5 text-content-secondary">
            Use your phone’s camera to scan the ResolveX QR code on your table or at the counter. It opens the
            feedback form for that branch.
          </p>
        </div>

        <Button variant="outline" size="lg" className="w-full text-base" onClick={() => navigate('/track')}>
          <SearchIcon className="size-5" />
          Track an existing case
        </Button>
      </Card>
    </div>
  )
}
