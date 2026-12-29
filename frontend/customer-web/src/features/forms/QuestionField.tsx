import { CheckIcon, CircleDotIcon, MailIcon } from '../../components/icons'
import {
  ChoiceTile,
  FieldError,
  FileUpload,
  FormCard,
  RadioGroup,
  Select,
  StarRating,
  TextField,
  Textarea,
} from '../../components/ui'
import { MAX_ANSWER_LENGTH } from './answers'
import type { AnswerValue, ContactAnswer } from './answers'
import { PHOTO_TYPES } from '../feedback/options'
import { validatePhoto } from '../feedback/photo'
import type { FormQuestion } from './types'

interface QuestionFieldProps {
  question: FormQuestion
  value: AnswerValue | undefined
  error?: string
  onChange: (value: AnswerValue) => void
}

// Draws one question of a published form. The look matches the fixed guest form,
// so a tenant's own form feels the same to the guest.
export function QuestionField({ question, value, error, onChange }: QuestionFieldProps) {
  const { id, type, text, options } = question

  if (type === 'section') {
    return (
      <div className="flex flex-col gap-2 pt-2">
        <h2 className="text-lg/6 font-semibold text-content">{text}</h2>
        <div className="h-px w-full bg-line" />
      </div>
    )
  }

  const tag = question.required ? 'Required' : 'Optional'
  const message = error ? <FieldError message={error} /> : null

  return (
    // The id lets the form scroll to the first question that needs attention.
    <div id={`question-${id}`} className="scroll-mt-24">
      <FormCard title={text} tag={tag}>
        {type === 'rating' && (
          <StarRating
            label={text}
            value={typeof value === 'number' ? value : 0}
            onChange={onChange}
          />
        )}

        {(type === 'text' || type === 'feedback') && (
          <Textarea
            label="Your answer"
            maxLength={MAX_ANSWER_LENGTH}
            count={typeof value === 'string' ? value.length : 0}
            value={typeof value === 'string' ? value : ''}
            error={error}
            onChange={(event) => onChange(event.target.value)}
          />
        )}

        {type === 'choice' && (
          <RadioGroup
            name={id}
            label={text}
            options={options}
            value={typeof value === 'string' ? value : ''}
            onChange={onChange}
          />
        )}

        {type === 'dropdown' && (
          <Select
            label={text}
            hideLabel
            options={options}
            value={typeof value === 'string' ? value : ''}
            error={error}
            onChange={onChange}
          />
        )}

        {type === 'tiles' && (
          <>
            <p className="text-[13px]/[18px] text-content-secondary">Select all that apply</p>
            <div className="grid grid-cols-1 gap-2 min-[360px]:grid-cols-2 sm:grid-cols-3">
              {options.map((option) => {
                const selected = Array.isArray(value) && value.includes(option)
                return (
                  <ChoiceTile
                    key={option}
                    label={option}
                    // Published options have no icons of their own, so the tile shows its state.
                    icon={selected ? <CheckIcon /> : <CircleDotIcon />}
                    selected={selected}
                    onToggle={() => {
                      const current = Array.isArray(value) ? value : []
                      onChange(selected ? current.filter((item) => item !== option) : [...current, option])
                    }}
                  />
                )
              })}
            </div>
          </>
        )}

        {type === 'photo' && (
          <FileUpload
            file={value instanceof File ? value : null}
            onChange={onChange}
            accept={PHOTO_TYPES.join(',')}
            hint="JPG or PNG · up to 10 MB"
            validate={validatePhoto}
          />
        )}

        {type === 'contact' && <ContactFields value={value} error={error} onChange={onChange} />}

        {/* Text and dropdown show their error inside the control. */}
        {type !== 'text' && type !== 'feedback' && type !== 'dropdown' && type !== 'contact' && message}
      </FormCard>
    </div>
  )
}

function ContactFields({
  value,
  error,
  onChange,
}: {
  value: AnswerValue | undefined
  error?: string
  onChange: (value: AnswerValue) => void
}) {
  const contact: ContactAnswer =
    value && typeof value === 'object' && !Array.isArray(value) && !(value instanceof File)
      ? value
      : { name: '', contact: '' }

  return (
    <>
      <TextField
        label="Your name"
        placeholder="Nimal Perera"
        autoComplete="name"
        value={contact.name}
        onChange={(event) => onChange({ ...contact, name: event.target.value })}
      />
      <TextField
        label="Phone or email"
        leadingIcon={<MailIcon />}
        placeholder="you@example.com"
        autoComplete="email"
        inputMode="email"
        helper="We’ll use it only to update you on this case"
        value={contact.contact}
        error={error}
        onChange={(event) => onChange({ ...contact, contact: event.target.value })}
      />
    </>
  )
}
