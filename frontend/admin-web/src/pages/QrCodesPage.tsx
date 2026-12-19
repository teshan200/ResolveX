import { useEffect, useState } from 'react'
import { Ban, CircleCheck, Download, Eye, Info, Plus, QrCode as QrIcon } from 'lucide-react'
import { Avatar, Button, FilterChip, Input, Modal, Pagination, SearchField, Select, StatusPill } from '../components/ui'
import { cn } from '../components/ui/cn'
import { ApiError } from '../services/api'
import {
  createQrCode,
  downloadQrImage,
  getQrCode,
  listQrCodes,
  listQrFilters,
  listQrFormOptions,
  setQrEnabled,
} from '../services/qrService'
import type { QrDetail, QrFilters, QrFormOption, QrList, QrRow, QrStatusChip } from '../services/qrService'

type Chip = QrStatusChip
const chips: Chip[] = ['All', 'Enabled', 'Disabled']

const ALL_BRANCHES = 'Branch: All branches'
const ALL_FORMS = 'Form: All forms'
const PAGE_SIZE = 8

const head =
  'flex h-10 items-center gap-1 border-b border-line bg-canvas px-4 text-xs leading-4 font-semibold whitespace-nowrap text-content-secondary'
const cell = 'flex h-[60px] items-center gap-2 overflow-hidden px-4'

const messageOf = (error: unknown) =>
  error instanceof Error ? error.message : 'Something went wrong. Please try again.'

function QrStatus({ enabled }: { enabled: boolean }) {
  return enabled ? (
    <StatusPill tone="resolved" icon={CircleCheck}>
      Enabled
    </StatusPill>
  ) : (
    <StatusPill tone="neutral" icon={Ban}>
      Disabled
    </StatusPill>
  )
}

function Switch({ checked, label, onChange }: { checked: boolean; label: string; onChange: () => void }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={onChange}
      className={cn(
        'relative h-5 w-9 shrink-0 cursor-pointer rounded-full transition-colors',
        'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-line-focus',
        checked ? 'bg-brand' : 'bg-line-strong',
      )}
    >
      <span
        className={cn(
          'absolute top-0.5 left-0.5 size-4 rounded-full bg-surface transition-transform',
          checked && 'translate-x-4',
        )}
      />
    </button>
  )
}

function DetailRow({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="flex items-center gap-3 text-[13px] leading-4.5">
      <p className="min-w-0 flex-1 text-content-secondary">{label}</p>
      <div className="shrink-0 font-semibold whitespace-nowrap">{children}</div>
    </div>
  )
}

interface QrCodesPageProps {
  /**
   * 'tenant' (default) is the tenant admin's tab: every code of the company, to review, preview and enable or
   * disable. 'branch' is the branch manager's page: only their own branch's codes, plus generating new ones.
   */
  mode?: 'tenant' | 'branch'
}

/**
 * QR codes (Figma nodes 42:5477, 227:8177, 227:8510, 227:8803 for the tenant admin). The data comes from
 * feedback-service. The branch manager's page has no Figma frame: it reuses this layout and adds "Generate QR code".
 */
export function QrCodesPage({ mode = 'tenant' }: QrCodesPageProps) {
  const branchMode = mode === 'branch'

  const [chip, setChip] = useState<Chip>('All')
  const [search, setSearch] = useState('')
  const [branch, setBranch] = useState(ALL_BRANCHES)
  const [form, setForm] = useState(ALL_FORMS)
  const [page, setPage] = useState(1)
  const [reload, setReload] = useState(0)

  const [data, setData] = useState<QrList | null>(null)
  const [filters, setFilters] = useState<QrFilters>({ branches: [], forms: [] })
  const [loadError, setLoadError] = useState('')
  const [actionError, setActionError] = useState('')

  const [preview, setPreview] = useState<QrRow | null>(null)
  const [detail, setDetail] = useState<QrDetail | null>(null)
  const [disabling, setDisabling] = useState<QrRow | null>(null)
  const [busy, setBusy] = useState(false)

  const [generating, setGenerating] = useState(false)
  const [formOptions, setFormOptions] = useState<QrFormOption[] | null>(null)
  const [genName, setGenName] = useState('')
  const [genForm, setGenForm] = useState('')
  const [genErrors, setGenErrors] = useState<Record<string, string>>({})

  const branchId = filters.branches.find((b) => b.name === branch)?.id ?? ''
  const formId = filters.forms.find((f) => f.name === form)?.id ?? ''
  const filtered = chip !== 'All' || search !== '' || branchId !== '' || formId !== ''

  // The list. Searching waits a moment after the last key so each letter does not cost a request.
  useEffect(() => {
    let cancelled = false
    const timer = setTimeout(
      () => {
        listQrCodes({ search, branchId, formId, status: chip, page, pageSize: PAGE_SIZE })
          .then((list) => {
            if (cancelled) return
            setData(list)
            setLoadError('')
          })
          .catch((error) => {
            if (!cancelled) setLoadError(messageOf(error))
          })
      },
      search ? 250 : 0,
    )
    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [search, branchId, formId, chip, page, reload])

  // The branch and form choices for the filters.
  useEffect(() => {
    let cancelled = false
    listQrFilters()
      .then((result) => {
        if (!cancelled) setFilters(result)
      })
      .catch(() => {})
    return () => {
      cancelled = true
    }
  }, [reload])

  // The picture of the code being previewed.
  const previewId = preview?.id
  useEffect(() => {
    if (!previewId) return
    let cancelled = false
    getQrCode(previewId)
      .then((result) => {
        if (!cancelled) setDetail(result)
      })
      .catch(() => {})
    return () => {
      cancelled = true
    }
  }, [previewId])
  const shown = detail && detail.row.id === previewId ? detail : null

  // The forms a new code can be generated for, loaded when the dialog opens.
  useEffect(() => {
    if (!generating) return
    let cancelled = false
    listQrFormOptions()
      .then((options) => {
        if (cancelled) return
        setFormOptions(options)
        setGenForm((current) => current || (options[0] ? `${options[0].name} ${options[0].version}` : ''))
      })
      .catch((error) => {
        if (!cancelled) setGenErrors({ formId: messageOf(error) })
      })
    return () => {
      cancelled = true
    }
  }, [generating])

  const rows = data?.items ?? []
  const counts = data?.counts ?? { all: 0, enabled: 0, disabled: 0 }
  const chipCounts: Record<Chip, number> = { All: counts.all, Enabled: counts.enabled, Disabled: counts.disabled }

  const change = (apply: () => void) => {
    apply()
    setPage(1)
  }

  const enable = async (code: QrRow) => {
    setActionError('')
    try {
      await setQrEnabled(code.id, true)
      setReload((n) => n + 1)
    } catch (error) {
      setActionError(messageOf(error))
    }
  }
  const toggle = (code: QrRow) => (code.enabled ? setDisabling(code) : void enable(code))
  const confirmDisable = async () => {
    if (!disabling) return
    setBusy(true)
    setActionError('')
    try {
      await setQrEnabled(disabling.id, false)
      setReload((n) => n + 1)
      setDisabling(null)
      setPreview(null)
    } catch (error) {
      setActionError(messageOf(error))
      setDisabling(null)
    } finally {
      setBusy(false)
    }
  }

  const download = async (code: QrRow) => {
    setActionError('')
    try {
      await downloadQrImage(code)
    } catch (error) {
      setActionError(messageOf(error))
    }
  }

  const openGenerate = () => {
    setGenName('')
    setGenForm('')
    setGenErrors({})
    setFormOptions(null)
    setGenerating(true)
  }
  const generate = async () => {
    const chosen = formOptions?.find((o) => `${o.name} ${o.version}` === genForm)
    setBusy(true)
    setGenErrors({})
    try {
      const created = await createQrCode({ name: genName, formId: chosen?.id ?? '' })
      setGenerating(false)
      setDetail(created)
      setPreview(created.row)
      setReload((n) => n + 1)
    } catch (error) {
      setGenErrors(error instanceof ApiError && Object.keys(error.fieldErrors).length > 0 ? error.fieldErrors : { form: messageOf(error) })
    } finally {
      setBusy(false)
    }
  }

  const first = (page - 1) * PAGE_SIZE + 1
  const summary =
    rows.length === 0
      ? 'Showing 0 of 0 QR codes'
      : `Showing ${first}–${first + rows.length - 1} of ${data?.total ?? rows.length} QR codes` +
        (!filtered && !branchMode && filters.branches.length > 0
          ? ` across ${filters.branches.length} ${filters.branches.length === 1 ? 'branch' : 'branches'}`
          : '')

  const formChoices = (formOptions ?? []).map((o) => `${o.name} ${o.version}`)

  return (
    <div className="flex flex-col gap-6">
      <header className="flex items-center gap-4">
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <h1 className="text-2xl leading-8 font-semibold tracking-[-0.12px]">QR codes</h1>
          <p className="text-sm leading-5 text-content-secondary">
            {branchMode
              ? 'Generate QR codes for the tables and areas of your branch. Each code opens one feedback form, and you can disable a code at any time.'
              : 'QR codes generated by Branch Managers across all branches. Review, preview and enable or disable them — branches generate and name their own codes.'}
          </p>
        </div>
        {branchMode && (
          <Button onClick={openGenerate}>
            <Plus size={18} aria-hidden />
            Generate QR code
          </Button>
        )}
      </header>

      <div className="flex h-[100px] items-center gap-3">
        <SearchField
          className="w-[260px]"
          placeholder="Search QR name or ID…"
          aria-label="Search QR codes"
          value={search}
          onChange={(e) => change(() => setSearch(e.target.value))}
        />
        {!branchMode && (
          <div className="w-[210px] shrink-0">
            <Select
              aria-label="Branch"
              options={[ALL_BRANCHES, ...filters.branches.map((b) => b.name)]}
              value={branch}
              onChange={(e) => change(() => setBranch(e.target.value))}
            />
          </div>
        )}
        <div className="w-[230px] shrink-0">
          <Select
            aria-label="Feedback form"
            options={[ALL_FORMS, ...filters.forms.map((f) => f.name)]}
            value={form}
            onChange={(e) => change(() => setForm(e.target.value))}
          />
        </div>
        <div className="min-w-0 flex-1" />
        <div role="group" aria-label="QR status" className="flex gap-3">
          {chips.map((c) => (
            <FilterChip
              key={c}
              label={c}
              count={chipCounts[c]}
              selected={chip === c}
              onClick={() => change(() => setChip(c))}
            />
          ))}
        </div>
      </div>

      {(loadError || actionError) && (
        <p role="alert" className="text-sm leading-5 text-danger-fg">
          {loadError || actionError}
        </p>
      )}

      <section className="flex flex-col overflow-hidden rounded-xl border border-line bg-surface">
        <div role="table" aria-label="QR codes">
          <div role="row" className="flex w-full">
            <div role="columnheader" className={cn(head, 'w-16 shrink-0')}>QR</div>
            <div role="columnheader" className={cn(head, 'min-w-0 flex-1')}>QR code</div>
            <div role="columnheader" className={cn(head, 'w-[110px] shrink-0')}>Branch</div>
            <div role="columnheader" className={cn(head, 'w-[180px] shrink-0')}>Feedback form</div>
            <div role="columnheader" className={cn(head, 'w-[150px] shrink-0')}>Created by</div>
            <div role="columnheader" className={cn(head, 'w-[110px] shrink-0')}>Created</div>
            <div role="columnheader" className={cn(head, 'w-[110px] shrink-0')}>Status</div>
            <div role="columnheader" className={cn(head, 'w-[90px] shrink-0')}>Enabled</div>
            <div role="columnheader" className={cn(head, 'w-[52px] shrink-0')} />
          </div>
          {rows.map((c) => {
            const on = c.enabled
            return (
              <div
                key={c.id}
                role="row"
                className={cn('flex w-full border-b border-line-subtle', on ? 'bg-surface' : 'bg-canvas')}
              >
                <div className={cn(cell, 'w-16 shrink-0')}>
                  <span
                    className={cn(
                      'flex size-9 shrink-0 items-center justify-center overflow-hidden rounded-sm border border-line-subtle',
                      on ? 'bg-surface text-content' : 'bg-muted text-content-disabled',
                    )}
                  >
                    <QrIcon size={22} aria-hidden />
                  </span>
                </div>
                <div className={cn(cell, 'min-w-0 flex-1')}>
                  <div className={cn('min-w-0 flex-1 whitespace-nowrap', !on && 'text-content-tertiary')}>
                    <button
                      type="button"
                      onClick={() => setPreview(c)}
                      className="block w-full cursor-pointer truncate text-left text-sm leading-5 font-semibold"
                    >
                      {c.name}
                    </button>
                    <p className="truncate font-mono text-xs leading-4 font-medium text-content-tertiary">{c.code}</p>
                  </div>
                </div>
                <div className={cn(cell, 'w-[110px] shrink-0')}>
                  <p className="min-w-0 flex-1 truncate text-[13px] leading-4.5 text-content-secondary">{c.branch}</p>
                </div>
                <div className={cn(cell, 'w-[180px] shrink-0')}>
                  <p className="min-w-0 flex-1 truncate text-[13px] leading-4.5 text-content-secondary">{c.form}</p>
                </div>
                <div className={cn(cell, 'w-[150px] shrink-0')}>
                  <Avatar initials={c.createdBy.initials} size="sm" className="size-6!" />
                  <p className="min-w-0 flex-1 truncate text-[13px] leading-4.5 font-medium">{c.createdBy.name}</p>
                </div>
                <div className={cn(cell, 'w-[110px] shrink-0')}>
                  <p className="min-w-0 flex-1 truncate text-[13px] leading-4.5 text-content-secondary">{c.created}</p>
                </div>
                <div className={cn(cell, 'w-[110px] shrink-0')}>
                  <QrStatus enabled={on} />
                </div>
                <div className={cn(cell, 'w-[90px] shrink-0')}>
                  <Switch checked={on} label={`Enable ${c.name}`} onChange={() => toggle(c)} />
                </div>
                <div className={cn(cell, 'w-[52px] shrink-0')}>
                  <button
                    type="button"
                    aria-label={`Preview ${c.name}`}
                    onClick={() => setPreview(c)}
                    className="flex size-8 shrink-0 cursor-pointer items-center justify-center rounded-md text-content-tertiary hover:bg-muted"
                  >
                    <Eye size={16} aria-hidden />
                  </button>
                </div>
              </div>
            )
          })}
        </div>
        {data && rows.length === 0 && (
          <p className="px-5 py-10 text-center text-sm leading-5 text-content-secondary">
            {filtered
              ? 'No QR codes match these filters.'
              : branchMode
                ? 'No QR codes yet. Generate one for a table or area of your branch.'
                : 'No QR codes yet. Branch Managers generate them for their branches.'}
          </p>
        )}
        <div className="px-5 py-3">
          <Pagination summary={summary} page={page} pageCount={data?.pageCount ?? 1} onPageChange={setPage} />
        </div>
      </section>

      <p className="flex items-start gap-2 text-xs leading-4 text-content-secondary">
        <Info size={14} className="mt-px shrink-0" aria-hidden />
        Disabling never deletes a QR code. Guests who scan a disabled code see an “inactive code” page, and its history
        and complaints stay intact.
      </p>

      <Modal
        open={preview !== null}
        title={preview?.name ?? ''}
        size="lg"
        topClass="pt-40"
        onClose={() => setPreview(null)}
        footer={
          <>
            <Button variant="outline" className="font-semibold!" onClick={() => setPreview(null)}>
              Close
            </Button>
            {preview && (
              <Button variant="outline" className="font-semibold!" onClick={() => void download(preview)}>
                <Download size={18} aria-hidden />
                Download PNG
              </Button>
            )}
            {preview && (shown?.row.enabled ?? preview.enabled) && (
              <Button variant="destructive" className="font-semibold!" onClick={() => setDisabling(preview)}>
                Disable QR code
              </Button>
            )}
          </>
        }
      >
        {preview && (
          <>
            <p className="text-sm leading-5 text-content-secondary">
              {preview.code} · generated by {preview.createdBy.name} ({preview.createdByRole}, {preview.branch})
            </p>
            <div className="flex items-start gap-6">
              <div className="flex shrink-0 flex-col items-center gap-2 rounded-lg border border-line p-5">
                <div className="flex size-40 items-center justify-center">
                  {shown?.svg ? (
                    // Drawn by feedback-service from numbers only, so it holds nothing a person typed.
                    <div role="img" aria-label={`QR code ${preview.code}`} className="size-40 [&>svg]:size-full" dangerouslySetInnerHTML={{ __html: shown.svg }} />
                  ) : (
                    <QrIcon size={140} strokeWidth={1.5} aria-hidden />
                  )}
                </div>
                <p className="text-sm leading-5 font-semibold whitespace-nowrap">{preview.name}</p>
              </div>
              <div className="flex min-w-0 flex-1 flex-col gap-3">
                <DetailRow label="QR ID">
                  <span className="font-mono text-xs leading-4 font-medium">{preview.code}</span>
                </DetailRow>
                <DetailRow label="Branch">{preview.branch}</DetailRow>
                <DetailRow label="Feedback form">{preview.form}</DetailRow>
                <DetailRow label="Created by">
                  {preview.createdBy.name} · {preview.createdByRole}
                </DetailRow>
                <DetailRow label="Created">{preview.created}</DetailRow>
                <DetailRow label="Status">
                  <QrStatus enabled={shown?.row.enabled ?? preview.enabled} />
                </DetailRow>
                <DetailRow label="Scans (30 days)">{(shown?.row.scans ?? preview.scans).toLocaleString('en-US')}</DetailRow>
              </div>
            </div>
          </>
        )}
      </Modal>

      <Modal
        open={disabling !== null}
        title={`Disable “${disabling?.name ?? ''}”?`}
        topClass="pt-40"
        onClose={() => setDisabling(null)}
        footer={
          <>
            <Button variant="outline" className="font-semibold!" onClick={() => setDisabling(null)}>
              Cancel
            </Button>
            <Button variant="destructive" className="font-semibold!" loading={busy} onClick={() => void confirmDisable()}>
              Disable QR code
            </Button>
          </>
        }
      >
        <p className="text-sm leading-5 text-content-secondary">
          Guests who scan it will see an inactive-code page. The QR record, its scans and complaints are kept — you can
          enable it again at any time.
        </p>
        {disabling && (
          <div className="flex items-center gap-3 rounded-lg border border-line p-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-sm bg-canvas">
              <QrIcon size={24} aria-hidden />
            </span>
            <div className="min-w-0 flex-1 whitespace-nowrap">
              <p className="text-sm leading-5 font-semibold">{disabling.name}</p>
              <p className="text-xs leading-4 text-content-tertiary">
                {disabling.code} · {disabling.form}
              </p>
            </div>
          </div>
        )}
      </Modal>

      <Modal
        open={generating}
        title="Generate QR code"
        topClass="pt-40"
        onClose={() => setGenerating(false)}
        footer={
          <>
            <Button variant="outline" className="font-semibold!" onClick={() => setGenerating(false)}>
              Cancel
            </Button>
            <Button
              className="font-semibold!"
              loading={busy}
              disabled={formOptions !== null && formChoices.length === 0}
              onClick={() => void generate()}
            >
              Generate
            </Button>
          </>
        }
      >
        <p className="text-sm leading-5 text-content-secondary">
          The code is made for your branch. Guests who scan it open the feedback form you choose.
        </p>
        <Input
          label="Name"
          placeholder="For example, Dining Area"
          value={genName}
          maxLength={120}
          error={genErrors.name}
          onChange={(e) => setGenName(e.target.value)}
        />
        <Select
          label="Feedback form"
          options={formChoices.length > 0 ? formChoices : [formOptions === null ? 'Loading forms…' : 'No published forms yet']}
          value={genForm}
          disabled={formChoices.length === 0}
          error={genErrors.formId ?? genErrors.form}
          onChange={(e) => setGenForm(e.target.value)}
        />
        {formOptions !== null && formChoices.length === 0 && (
          <p className="text-xs leading-4 text-content-secondary">
            Ask your Tenant Admin to publish a feedback form first.
          </p>
        )}
      </Modal>
    </div>
  )
}
