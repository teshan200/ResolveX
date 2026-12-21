import { ArrowLeft, ImagePlus, Mail, Pencil, Send, X } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import {
  Button,
  Checkbox,
  FilterChip,
  Input,
  Modal,
  Panel,
  Select,
  Textarea,
} from '../components/ui'
import { AnnouncementPreview } from '../features/announcements/AnnouncementPreview'
import { KINDS, channelLabel } from '../features/announcements/announcementMeta'
import { formatDateTime } from '../features/platform/format'
import { useBreadcrumb } from '../layout/breadcrumb'
import {
  PLAN_NAMES,
  createAnnouncement,
  getAnnouncement,
  listAudienceCompanies,
  resolveAudience,
  sendTestEmail,
  updateAnnouncement,
} from '../services/announcementService'
import type {
  Announcement,
  AnnouncementInput,
  AnnouncementKind,
  AudienceCompany,
  AudienceKind,
} from '../types/announcement'

const AUDIENCE_KINDS: AudienceKind[] = ['All tenants', 'By plan', 'Specific tenants']
const MAX_IMAGE_BYTES = 2 * 1024 * 1024
const IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/webp']

// The value a datetime-local input wants: local time, no seconds.
const nowLocal = () => {
  const now = new Date()
  now.setMinutes(now.getMinutes() - now.getTimezoneOffset())
  return now.toISOString().slice(0, 16)
}

export function AnnouncementEditorPage() {
  const { announcementId } = useParams()
  // undefined while loading, null when there is nothing to edit.
  const [existing, setExisting] = useState<Announcement | null | undefined>(
    announcementId ? undefined : null,
  )

  useEffect(() => {
    if (announcementId) getAnnouncement(announcementId).then((result) => setExisting(result ?? null))
  }, [announcementId])

  useBreadcrumb(['Announcements', announcementId ? 'Edit' : 'New announcement'])

  if (existing === undefined) {
    return <p className="text-sm leading-5 text-content-secondary">Loading announcement…</p>
  }

  if (announcementId && (existing === null || existing.status === 'Sent')) {
    return (
      <div className="flex flex-col items-start gap-3">
        <h1 className="text-2xl leading-8 font-semibold">
          {existing === null ? 'Announcement not found' : 'This announcement was already sent'}
        </h1>
        {existing && (
          <p className="text-sm leading-5 text-content-secondary">
            A sent announcement cannot be changed. Create a new one instead.
          </p>
        )}
        <Link
          to="/super-admin/announcements"
          className="text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
        >
          Back to all announcements
        </Link>
      </div>
    )
  }

  return <EditorForm initial={existing ?? undefined} />
}

function EditorForm({ initial }: { initial?: Announcement }) {
  const navigate = useNavigate()
  const auth = useAuth()
  const myEmail = auth.status === 'ready' ? (auth.me.email ?? '') : ''
  const fileInput = useRef<HTMLInputElement>(null)

  const [kind, setKind] = useState<AnnouncementKind>(initial?.kind ?? 'Promotion')
  const [title, setTitle] = useState(initial?.title ?? '')
  const [message, setMessage] = useState(initial?.message ?? '')
  const [linkLabel, setLinkLabel] = useState(initial?.linkLabel ?? '')
  const [linkUrl, setLinkUrl] = useState(initial?.linkUrl ?? '')
  const [imageUrl, setImageUrl] = useState<string | null>(initial?.imageUrl ?? null)
  const [imageName, setImageName] = useState<string | null>(initial?.imageName ?? null)
  const [audienceKind, setAudienceKind] = useState<AudienceKind>(initial?.audience.kind ?? 'All tenants')
  const [plans, setPlans] = useState<string[]>(initial?.audience.plans ?? [])
  const [companyIds, setCompanyIds] = useState<string[]>(initial?.audience.companyIds ?? [])
  const [sendInApp, setSendInApp] = useState(initial?.sendInApp ?? true)
  const [sendEmail, setSendEmail] = useState(initial?.sendEmail ?? true)
  const [when, setWhen] = useState<'now' | 'later'>(initial?.status === 'Scheduled' ? 'later' : 'now')
  const [scheduleAt, setScheduleAt] = useState(initial?.status === 'Scheduled' ? (initial.sendAt ?? '').slice(0, 16) : '')
  // Null until the person types: then the signed-in address is shown.
  const [typedAddress, setTypedAddress] = useState<string | null>(null)
  const testAddress = typedAddress ?? myEmail
  const [testResult, setTestResult] = useState<{ ok: boolean; message: string } | null>(null)
  const [testing, setTesting] = useState(false)
  const [companies, setCompanies] = useState<AudienceCompany[]>([])
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [confirming, setConfirming] = useState(false)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    listAudienceCompanies().then(setCompanies)
  }, [])

  const audience = useMemo(
    () => ({ kind: audienceKind, plans: audienceKind === 'By plan' ? plans : [], companyIds: audienceKind === 'Specific tenants' ? companyIds : [] }),
    [audienceKind, plans, companyIds],
  )
  const reach = useMemo(() => resolveAudience(audience).length, [audience])

  const toggle = (list: string[], value: string) =>
    list.includes(value) ? list.filter((item) => item !== value) : [...list, value]

  const pickImage = (file: File | undefined) => {
    if (!file) return
    if (!IMAGE_TYPES.includes(file.type)) {
      setErrors((current) => ({ ...current, image: 'Use a PNG, JPG or WebP picture.' }))
      return
    }
    if (file.size > MAX_IMAGE_BYTES) {
      setErrors((current) => ({ ...current, image: 'The picture must be 2 MB or smaller.' }))
      return
    }
    setErrors((current) => {
      const next = { ...current }
      delete next.image
      return next
    })
    setImageUrl(URL.createObjectURL(file))
    setImageName(file.name)
  }

  const removeImage = () => {
    setImageUrl(null)
    setImageName(null)
    if (fileInput.current) fileInput.current.value = ''
  }

  const validate = (asDraft: boolean) => {
    const found: Record<string, string> = {}
    if (!title.trim()) found.title = 'Add a title.'
    if (asDraft) return found

    if (!message.trim()) found.message = 'Write the message.'
    const hasLabel = Boolean(linkLabel.trim())
    const hasUrl = Boolean(linkUrl.trim())
    if (hasLabel !== hasUrl) {
      found.link = 'Add both the button text and the address, or leave both empty.'
    } else if (hasUrl && !/^https?:\/\/\S+\.\S+/.test(linkUrl.trim())) {
      found.link = 'The address must start with http:// or https://.'
    }
    if (audienceKind === 'By plan' && plans.length === 0) found.audience = 'Choose at least one plan.'
    if (audienceKind === 'Specific tenants' && companyIds.length === 0) found.audience = 'Choose at least one tenant.'
    if (found.audience === undefined && reach === 0) found.audience = 'No company matches this audience.'
    if (!sendInApp && !sendEmail) found.channels = 'Choose at least one way to deliver it.'
    if (when === 'later' && (!scheduleAt || scheduleAt <= nowLocal())) {
      found.schedule = 'Pick a date and time in the future.'
    }
    return found
  }

  const buildInput = (asDraft: boolean): AnnouncementInput => ({
    kind,
    title: title.trim(),
    message: message.trim(),
    linkLabel: linkLabel.trim(),
    linkUrl: linkUrl.trim(),
    imageUrl,
    imageName,
    audience,
    sendInApp,
    sendEmail,
    scheduleAt: when === 'later' ? scheduleAt : null,
    asDraft,
  })

  const save = async (asDraft: boolean) => {
    setSaving(true)
    const saved = initial
      ? await updateAnnouncement(initial.id, buildInput(asDraft))
      : await createAnnouncement(buildInput(asDraft))
    setSaving(false)
    setConfirming(false)
    if (saved) navigate(`/super-admin/announcements/${saved.id}`)
  }

  const handleDraft = async () => {
    const found = validate(true)
    setErrors(found)
    if (Object.keys(found).length === 0) await save(true)
  }

  const handleSend = () => {
    const found = validate(false)
    setErrors(found)
    if (Object.keys(found).length === 0) setConfirming(true)
  }

  const handleTest = async () => {
    setTesting(true)
    setTestResult(await sendTestEmail(testAddress.trim()))
    setTesting(false)
  }

  const sendLabel = when === 'later' ? 'Schedule announcement' : 'Send announcement'

  return (
    <div className="flex flex-col gap-6">
      <div className="flex items-center gap-4">
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <Link
            to="/super-admin/announcements"
            className="flex w-fit items-center gap-1.5 text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
          >
            <ArrowLeft size={14} />
            All announcements
          </Link>
          <h1 className="text-2xl leading-8 font-semibold tracking-[-0.12px]">
            {initial ? 'Edit announcement' : 'New announcement'}
          </h1>
          <p className="text-sm leading-5 text-content-secondary">
            Write it once and send it to companies in the app, by email, or both.
          </p>
        </div>
        <div className="flex shrink-0 gap-3">
          <Button variant="outline" className="font-semibold!" loading={saving && !confirming} onClick={handleDraft}>
            Save as draft
          </Button>
          <Button className="font-semibold!" onClick={handleSend}>
            <Send size={18} />
            {sendLabel}
          </Button>
        </div>
      </div>

      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_380px]">
        <div className="flex min-w-0 flex-col gap-6">
          <Panel title="Message" icon={Pencil}>
            <Select
              label="Type"
              options={KINDS}
              value={kind}
              onChange={(event) => setKind(event.target.value as AnnouncementKind)}
            />
            <Input
              label="Title"
              placeholder="e.g. Planned maintenance on Sunday"
              maxLength={100}
              value={title}
              onChange={(event) => setTitle(event.target.value)}
              error={errors.title}
            />
            <Textarea
              label="Message"
              placeholder="Say what is happening, when, and what companies need to do."
              maxLength={2000}
              value={message}
              onChange={(event) => setMessage(event.target.value)}
              error={errors.message}
              helper={`${message.length} / 2000`}
            />

            <div className="flex flex-col gap-1.5">
              <span className="text-[13px] leading-4.5 font-medium">Picture (optional)</span>
              {imageUrl ? (
                <div className="flex items-center gap-3 rounded-lg border border-line p-2">
                  <img src={imageUrl} alt="" className="size-16 rounded-md object-cover" />
                  <span className="min-w-0 flex-1 truncate text-[13px] leading-4.5">{imageName}</span>
                  <Button variant="outline" size="sm" onClick={removeImage}>
                    <X size={14} />
                    Remove
                  </Button>
                </div>
              ) : (
                <button
                  type="button"
                  onClick={() => fileInput.current?.click()}
                  className="flex h-20 cursor-pointer items-center justify-center gap-2 rounded-lg border border-dashed border-line-strong text-[13px] leading-4.5 font-medium text-content-secondary hover:bg-muted"
                >
                  <ImagePlus size={18} />
                  Add a picture (PNG, JPG or WebP, up to 2 MB)
                </button>
              )}
              <input
                ref={fileInput}
                type="file"
                accept={IMAGE_TYPES.join(',')}
                className="sr-only"
                onChange={(event) => pickImage(event.target.files?.[0])}
              />
              {errors.image && <p className="text-xs text-danger-fg">{errors.image}</p>}
            </div>

            <div className="grid grid-cols-2 gap-3">
              <Input
                label="Button text (optional)"
                placeholder="e.g. Read more"
                maxLength={40}
                value={linkLabel}
                onChange={(event) => setLinkLabel(event.target.value)}
              />
              <Input
                label="Link address (optional)"
                placeholder="https://"
                value={linkUrl}
                onChange={(event) => setLinkUrl(event.target.value)}
              />
            </div>
            {errors.link && <p className="-mt-1 text-xs text-danger-fg">{errors.link}</p>}
          </Panel>

          <Panel title="Who receives it" description={`Reaches ${reach} ${reach === 1 ? 'company' : 'companies'}`} icon={Send}>
            <Select
              label="Audience"
              options={AUDIENCE_KINDS}
              value={audienceKind}
              onChange={(event) => setAudienceKind(event.target.value as AudienceKind)}
            />
            {audienceKind === 'By plan' && (
              <div className="flex flex-wrap gap-2">
                {PLAN_NAMES.map((name) => (
                  <FilterChip
                    key={name}
                    label={name}
                    selected={plans.includes(name)}
                    onClick={() => setPlans(toggle(plans, name))}
                  />
                ))}
              </div>
            )}
            {audienceKind === 'Specific tenants' && (
              <div className="flex max-h-56 flex-col gap-2.5 overflow-y-auto rounded-lg border border-line-subtle p-3">
                {companies.map((company) => (
                  <Checkbox
                    key={company.id}
                    label={`${company.name}${company.plan ? ` · ${company.plan}` : ' · no plan'}`}
                    checked={companyIds.includes(company.id)}
                    onChange={() => setCompanyIds(toggle(companyIds, company.id))}
                  />
                ))}
              </div>
            )}
            {errors.audience && <p className="text-xs text-danger-fg">{errors.audience}</p>}
          </Panel>

          <Panel title="How and when" icon={Mail}>
            <div className="flex flex-col gap-2.5">
              <span className="text-[13px] leading-4.5 font-medium">Deliver it as</span>
              <Checkbox label="Banner inside the app" checked={sendInApp} onChange={(event) => setSendInApp(event.target.checked)} />
              <Checkbox label="Email to the tenant admins" checked={sendEmail} onChange={(event) => setSendEmail(event.target.checked)} />
              {errors.channels && <p className="text-xs text-danger-fg">{errors.channels}</p>}
            </div>

            {sendEmail && (
              <div className="flex flex-col gap-2 rounded-lg border border-line-subtle bg-canvas p-3">
                <p className="text-[13px] leading-4.5 font-medium">Check the email first (optional)</p>
                <p className="text-xs leading-4 text-content-tertiary">
                  Sends one test copy to the address below, so you can see how it looks in a real inbox.
                </p>
                <div className="flex items-start gap-2">
                  <div className="flex-1">
                    <Input
                      aria-label="Address for the test email"
                      placeholder="you@example.com"
                      type="email"
                      value={testAddress}
                      onChange={(event) => {
                        setTypedAddress(event.target.value)
                        setTestResult(null)
                      }}
                    />
                  </div>
                  <Button variant="outline" loading={testing} onClick={handleTest}>
                    <Mail size={16} />
                    Send test email
                  </Button>
                </div>
                {testResult && (
                  <p className={`text-xs leading-4 ${testResult.ok ? 'text-success-fg' : 'text-danger-fg'}`}>
                    {testResult.message}
                  </p>
                )}
              </div>
            )}

            <div className="flex flex-col gap-2">
              <span className="text-[13px] leading-4.5 font-medium">Send</span>
              <div className="flex gap-2">
                <FilterChip label="Now" selected={when === 'now'} onClick={() => setWhen('now')} />
                <FilterChip label="At a set time" selected={when === 'later'} onClick={() => setWhen('later')} />
              </div>
              {when === 'later' && (
                <Input
                  aria-label="Send date and time"
                  type="datetime-local"
                  min={nowLocal()}
                  value={scheduleAt}
                  onChange={(event) => setScheduleAt(event.target.value)}
                  error={errors.schedule}
                />
              )}
            </div>
          </Panel>
        </div>

        <div className="lg:sticky lg:top-6">
          <Panel title="Preview" description="What companies will see" icon={Mail}>
            <AnnouncementPreview data={{ kind, title, message, linkLabel, linkUrl, imageUrl }} />
          </Panel>
        </div>
      </div>

      <Modal
        open={confirming}
        title={when === 'later' ? 'Schedule this announcement?' : 'Send this announcement now?'}
        onClose={() => setConfirming(false)}
        footer={
          <>
            <Button variant="outline" className="font-semibold!" onClick={() => setConfirming(false)}>
              Cancel
            </Button>
            <Button className="font-semibold!" loading={saving} onClick={() => save(false)}>
              {sendLabel}
            </Button>
          </>
        }
      >
        <p className="text-sm leading-5 text-content-secondary">
          “{title.trim()}” goes to {reach} {reach === 1 ? 'company' : 'companies'} as{' '}
          {channelLabel({ sendInApp, sendEmail }).toLowerCase()}
          {when === 'later' && scheduleAt ? `, on ${formatDateTime(scheduleAt)}` : ', straight away'}.
        </p>
        <p className="text-[13px] leading-4.5 text-content-tertiary">
          A sent announcement cannot be recalled or edited. You can follow the delivery report afterwards.
        </p>
      </Modal>
    </div>
  )
}
