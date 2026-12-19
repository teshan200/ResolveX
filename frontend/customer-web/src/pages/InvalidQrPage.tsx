import { useNavigate, useSearchParams } from 'react-router-dom'
import { CameraIcon, QrCodeIcon } from '../components/icons'
import { Button, Card } from '../components/ui'

// Mock reference shown to support; a real build would get it from the failed lookup.
const MOCK_REFERENCE = '7F3A-91'

export function InvalidQrPage() {
  const navigate = useNavigate()
  const qrId = useSearchParams()[0].get('qr')

  return (
    <div className="p-4">
      <Card className="flex flex-col items-center gap-4 px-5 py-8 text-center">
        <span className="flex size-16 items-center justify-center rounded-xl bg-orange-100 text-orange-600">
          <QrCodeIcon className="size-8" />
        </span>

        <div className="flex flex-col gap-2">
          <h1 className="text-xl/7 font-semibold tracking-tight text-content">
            This QR code isn’t active
          </h1>
          <p className="text-sm/5 text-content-secondary">
            It may have been replaced or deactivated by the restaurant. Please ask a staff member
            for a new code.
          </p>
        </div>

        {/* A web page cannot open the phone camera app, so this goes back to a fresh scan. */}
        <Button
          variant="outline"
          size="lg"
          className="w-full text-base"
          onClick={() => navigate('/')}
        >
          <CameraIcon className="size-5" />
          Scan again
        </Button>

        {qrId && (
          <p className="rounded-sm bg-muted px-2 py-1 font-mono text-xs/4 text-content-tertiary">
            Error {qrId} · ref {MOCK_REFERENCE}
          </p>
        )}
      </Card>
    </div>
  )
}
