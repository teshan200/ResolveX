import { SquareCheckIcon } from '../components/icons'

// Header for screens that have no restaurant to show, such as an inactive QR code.
export function BrandHeader() {
  return (
    <header className="flex items-center justify-center border-b border-line-subtle bg-surface p-4 pt-[max(1rem,env(safe-area-inset-top))]">
      <div className="flex items-center gap-2">
        <span className="flex size-8 items-center justify-center rounded-md bg-brand text-on-brand">
          <SquareCheckIcon className="size-[18px]" />
        </span>
        <span className="text-base/6 font-semibold text-content">
          Resolve<span className="text-content-brand">X</span>
        </span>
      </div>
    </header>
  )
}
