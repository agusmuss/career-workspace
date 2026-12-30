import { useEffect, useId, useRef, useState } from 'react'
import type { SubmitEvent } from 'react'
import { ApiError, createApplication, updateApplication } from '../api'
import type { CreateJobApplicationRequest, JobApplication } from '../types'

type ApplicationFormProps = {
  application?: JobApplication
  onSaved: (application: JobApplication) => void
  onCancel: () => void
}

const fieldClassName =
  'mt-2 w-full rounded-lg border bg-input px-4 py-3 text-strong focus:outline-none focus:ring-2 focus:ring-accent'

function FieldError(props: { id: string; message?: string }) {
  if (!props.message) return null

  return (
    <p id={props.id} className="mt-2 text-sm text-danger">
      {props.message}
    </p>
  )
}

function readText(formData: FormData, name: string): string {
  const value = formData.get(name)
  return typeof value === 'string' ? value.trim() : ''
}

export default function ApplicationForm(props: ApplicationFormProps) {
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const submitting = useRef(false)
  const companyInput = useRef<HTMLInputElement>(null)
  const isEditing = props.application !== undefined
  const formId = useId()

  function classFor(field: string) {
    return fieldClassName + (fieldErrors[field] ? ' border-danger-edge' : ' border-control')
  }

  useEffect(() => {
    companyInput.current?.focus()
  }, [])

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()

    if (submitting.current) {
      return
    }

    const formData = new FormData(event.currentTarget)
    const company = readText(formData, 'company')
    const position = readText(formData, 'position')
    const status = readText(formData, 'status')
    const appliedDate = readText(formData, 'appliedDate')
    const notes = readText(formData, 'notes')

    setError(null)
    setFieldErrors({})

    const validationErrors: Record<string, string> = {}
    if (company === '') validationErrors.company = 'Company is required.'
    if (position === '') validationErrors.position = 'Position is required.'
    if (appliedDate === '') validationErrors.appliedDate = 'Applied date is required.'

    if (Object.keys(validationErrors).length > 0) {
      setError('Please check the application details.')
      setFieldErrors(validationErrors)
      return
    }

    if (
      status !== 'APPLIED' &&
      status !== 'INTERVIEW' &&
      status !== 'OFFER' &&
      status !== 'REJECTED'
    ) {
      setError('Please check the application details.')
      setFieldErrors({ status: 'Choose a valid application status.' })
      return
    }

    const request: CreateJobApplicationRequest = {
      company,
      position,
      status,
      appliedDate,
      notes: notes === '' ? null : notes,
    }

    submitting.current = true
    setSaving(true)

    try {
      const saved = props.application
        ? await updateApplication(props.application.id, request)
        : await createApplication(request)

      props.onSaved(saved)
    } catch (error) {
      if (error instanceof ApiError) {
        setError(error.message)
        setFieldErrors(error.fieldErrors)
      } else {
        setError('Could not save application. Please try again.')
      }
    } finally {
      submitting.current = false
      setSaving(false)
    }
  }

  return (
    <section className="surface-panel mt-8 rounded-2xl border border-edge bg-surface p-5 sm:p-6">
      <h2 className="text-lg font-semibold">
        {isEditing ? 'Edit application' : 'New application'}
      </h2>
      <p className="mt-1 text-sm text-muted">Fields marked * are required.</p>

      <form onSubmit={handleSubmit} aria-busy={saving} className="mt-5">
        <fieldset disabled={saving} className="space-y-5 disabled:opacity-70">
          <legend className="sr-only">Application details</legend>

          <div className="grid gap-5 sm:grid-cols-2">
            <div>
              <label htmlFor={formId + '-company'} className="block text-sm text-body">
                Company *
              </label>
              <input
                ref={companyInput}
                id={formId + '-company'}
                name="company"
                type="text"
                defaultValue={props.application?.company ?? ''}
                required
                maxLength={120}
                aria-invalid={Boolean(fieldErrors.company)}
                aria-describedby={fieldErrors.company ? formId + '-company-error' : undefined}
                className={classFor('company')}
              />
              <FieldError id={formId + '-company-error'} message={fieldErrors.company} />
            </div>

            <div>
              <label htmlFor={formId + '-position'} className="block text-sm text-body">
                Position *
              </label>
              <input
                id={formId + '-position'}
                name="position"
                type="text"
                defaultValue={props.application?.position ?? ''}
                required
                maxLength={160}
                aria-invalid={Boolean(fieldErrors.position)}
                aria-describedby={fieldErrors.position ? formId + '-position-error' : undefined}
                className={classFor('position')}
              />
              <FieldError id={formId + '-position-error'} message={fieldErrors.position} />
            </div>

            <div>
              <label htmlFor={formId + '-status'} className="block text-sm text-body">
                Status *
              </label>
              <select
                id={formId + '-status'}
                name="status"
                defaultValue={props.application?.status ?? 'APPLIED'}
                required
                aria-invalid={Boolean(fieldErrors.status)}
                aria-describedby={fieldErrors.status ? formId + '-status-error' : undefined}
                className={classFor('status')}
              >
                <option value="APPLIED">Applied</option>
                <option value="INTERVIEW">Interview</option>
                <option value="OFFER">Offer</option>
                <option value="REJECTED">Rejected</option>
              </select>
              <FieldError id={formId + '-status-error'} message={fieldErrors.status} />
            </div>

            <div>
              <label htmlFor={formId + '-applied-date'} className="block text-sm text-body">
                Applied date *
              </label>
              <input
                id={formId + '-applied-date'}
                name="appliedDate"
                type="date"
                defaultValue={props.application?.appliedDate ?? ''}
                required
                aria-invalid={Boolean(fieldErrors.appliedDate)}
                aria-describedby={fieldErrors.appliedDate ? formId + '-applied-date-error' : undefined}
                className={classFor('appliedDate')}
              />
              <FieldError id={formId + '-applied-date-error'} message={fieldErrors.appliedDate} />
            </div>
          </div>

          <div>
            <label htmlFor={formId + '-notes'} className="block text-sm text-body">
              Notes
            </label>
            <textarea
              id={formId + '-notes'}
              name="notes"
              rows={3}
              defaultValue={props.application?.notes ?? ''}
              maxLength={2000}
              aria-invalid={Boolean(fieldErrors.notes)}
              aria-describedby={fieldErrors.notes ? formId + '-notes-error' : undefined}
              className={classFor('notes')}
            />
            <FieldError id={formId + '-notes-error'} message={fieldErrors.notes} />
          </div>

          <div className="flex flex-wrap gap-3">
            <button
              type="submit"
              disabled={saving}
              className="primary-button rounded-lg px-4 py-3 text-sm font-semibold focus:outline-none focus:ring-2 focus:ring-accent disabled:cursor-wait disabled:opacity-60"
            >
              {saving
                ? 'Saving...'
                : isEditing
                  ? 'Save changes'
                  : 'Save application'}
            </button>

            <button
              type="button"
              onClick={props.onCancel}
              className="rounded-lg border border-control px-4 py-3 text-sm text-strong hover:bg-hover focus:outline-none focus:ring-2 focus:ring-accent"
            >
              Cancel
            </button>
          </div>
        </fieldset>

        {error && (
          <p role="alert" className="mt-4 text-sm text-danger">
            {error}
          </p>
        )}
      </form>
    </section>
  )
}
