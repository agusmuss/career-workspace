import { useEffect, useRef, useState } from 'react'
import StatCard from './components/StatCard'
import { ApiError, deleteApplication, getApplications } from './api'
import type { JobApplication } from './types'
import ApplicationTable from './components/ApplicationTable'
import ApplicationForm from './components/ApplicationForm'
import JobDiscovery from './components/JobDiscovery'
import ThemePicker from './components/ThemePicker'
import { applyTheme, initializeTheme, isTheme, saveTheme, THEME_STORAGE_KEY } from './theme'
import type { ThemeId } from './theme'


export default function App() {
  const [section, setSection] = useState<'discover' | 'applications'>('discover')
  const [theme, setTheme] = useState<ThemeId>(() => {
    const initial = document.documentElement.dataset.theme
    return isTheme(initial) ? initial : 'dark'
  })

  function changeTheme(next: ThemeId) {
    applyTheme(next)
    setTheme(next)
    try { saveTheme(next, window.localStorage) } catch { /* Keep the tab usable without storage. */ }
  }

  useEffect(() => {
    function syncTheme(event: StorageEvent) {
      if (event.key === THEME_STORAGE_KEY || event.key === null) setTheme(initializeTheme())
    }
    window.addEventListener('storage', syncTheme)
    return () => window.removeEventListener('storage', syncTheme)
  }, [])

  return (
    <main className="app-shell min-h-screen px-5 py-7 text-strong sm:px-8 sm:py-10">
      <div className="relative mx-auto max-w-6xl">
        <header className="app-header">
          <div className="flex flex-col justify-between gap-7 lg:flex-row lg:items-center">
            <div className="max-w-xl">
              <div className="mb-4 flex items-center gap-2.5 text-xs font-semibold uppercase tracking-[0.18em] text-muted">
                <span className="brand-orb" aria-hidden="true"><svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" strokeWidth="1.7"><rect x="3" y="7" width="18" height="14" rx="3" /><path d="M8 7V5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2M3 12a22 22 0 0 0 18 0m-9 0v4" /></svg></span>
                Career workspace
              </div>
              <h1 className="text-3xl leading-tight font-semibold tracking-tight sm:text-4xl">Job Finder <span className="text-muted">&amp;</span><br className="hidden sm:block" /> Application Tracker</h1>
              <p className="mt-3 max-w-md text-sm leading-6 text-muted">Discover your next opportunity. Keep every application organised.</p>
            </div>
            <ThemePicker value={theme} onChange={changeTheme} />
          </div>
          <nav aria-label="Main navigation" className="app-navigation mt-7 flex flex-wrap gap-2">
            {([
              ['discover', 'Discover jobs'],
              ['applications', 'My applications'],
            ] as const).map(([value, label]) => (
              <button
                key={value}
                type="button"
                aria-current={section === value ? 'page' : undefined}
                onClick={() => setSection(value)}
                className={'nav-button rounded-lg px-4 py-2.5 text-sm font-medium focus:outline-none focus:ring-2 focus:ring-accent ' +
                  (section === value ? 'nav-button-active' : 'text-muted hover:bg-hover hover:text-strong')}
              >
                {label}
              </button>
            ))}
          </nav>
        </header>
        <div hidden={section !== 'discover'}><JobDiscovery /></div>
        <div hidden={section !== 'applications'}><ApplicationDashboard /></div>
      </div>
    </main>
  )
}

function ApplicationDashboard() {
  const [applications, setApplications] = useState<JobApplication[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [showForm, setShowForm] = useState(false)
  const [editingApplication, setEditingApplication] =
    useState<JobApplication | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [deletingId, setDeletingId] = useState<number | null>(null)
  const deleting = useRef(false)

  useEffect(() => {
    let ignore = false

    async function loadApplications() {
      try {
        const data = await getApplications()

        if (!ignore) {
          setApplications(data)
        }
      } catch (error) {
        if (!ignore) {
          setError(
            error instanceof ApiError
              ? error.message
              : 'Could not load applications. Please try again.'
          )
        }
      } finally {
        if (!ignore) {
          setLoading(false)
        }
      }
    }

    loadApplications()

    return () => {
      ignore = true
    }
  }, [])

  const interviewCount = applications.filter(
    (application) => application.status === 'INTERVIEW'
  ).length

  const offerCount = applications.filter(
    (application) => application.status === 'OFFER'
  ).length

  const rejectedCount = applications.filter(
    (application) => application.status === 'REJECTED'
  ).length

const searchTerm = search.trim().toLowerCase()

const filteredApplications = applications.filter((application) => {
  const matchesSearch =
    application.company.toLowerCase().includes(searchTerm) ||
    application.position.toLowerCase().includes(searchTerm)

  const matchesStatus =
    statusFilter === 'ALL' ||
    application.status === statusFilter

  return matchesSearch && matchesStatus
})

  function handleApplicationSaved(saved: JobApplication) {
    if (editingApplication) {
      setApplications((current) =>
        current.map((application) =>
          application.id === saved.id ? saved : application
        )
      )
      setNotice('Application updated.')
    } else {
      setApplications((current) => [saved, ...current])
      setNotice('Application saved.')
    }

    setSearch('')
    setStatusFilter('ALL')
    setShowForm(false)
    setEditingApplication(null)
  }

  function handleEdit(application: JobApplication) {
    if (deleting.current) {
      return
    }

    setNotice(null)
    setActionError(null)
    setEditingApplication(application)
    setShowForm(true)
  }

  function handleCancel() {
    setShowForm(false)
    setEditingApplication(null)
  }

  async function handleDelete(application: JobApplication) {
    if (showForm || deleting.current) {
      return
    }

    const confirmed = window.confirm(
      'Permanently delete the application for ' +
        application.position +
        ' at ' +
        application.company +
        '?'
    )

    if (!confirmed) {
      return
    }

    deleting.current = true
    setDeletingId(application.id)
    setNotice(null)
    setActionError(null)

    try {
      await deleteApplication(application.id)
      setApplications((current) =>
        current.filter((item) => item.id !== application.id)
      )
      setNotice('Application deleted.')
    } catch (error) {
      setActionError(
        error instanceof ApiError
          ? error.message
          : 'Could not delete application. Please try again.'
      )
    } finally {
      deleting.current = false
      setDeletingId(null)
    }
  }

  return (
    <section aria-labelledby="applications-heading" className="py-8">
      <div>
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div>
            <h2 id="applications-heading" className="text-2xl font-semibold tracking-tight">
              My applications
            </h2>

            <p className="mt-2 text-muted">
              Track your applications, interviews and offers.
            </p>
          </div>

          <button
            type="button"
            disabled={loading || Boolean(error) || showForm || deletingId !== null}
            onClick={() => {
              if (deleting.current) {
                return
              }

              setNotice(null)
              setActionError(null)
              setEditingApplication(null)
              setShowForm(true)
            }}
            className="primary-button rounded-lg px-4 py-3 text-sm font-semibold focus:outline-none focus:ring-2 focus:ring-accent disabled:cursor-not-allowed disabled:opacity-60"
          >
            + New application
          </button>
        </div>

        {notice && (
          <p role="status" className="mt-4 text-sm text-positive">
            {notice}
          </p>
        )}

        {actionError && (
          <p role="alert" className="mt-4 text-sm text-danger">
            {actionError}
          </p>
        )}

        {loading && (
          <p role="status" className="mt-8 text-muted">
            Loading applications...
          </p>
        )}

        {error && (
          <p role="alert" className="mt-8 text-danger">
            {error}
          </p>
        )}

        {!loading && !error && (
          <div className="mt-8 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <StatCard
              label="Applications"
              value={applications.length}
              valueClassName="text-strong"
            />

            <StatCard
              label="Interviews"
              value={interviewCount}
              valueClassName="text-link"
            />

            <StatCard
              label="Offers"
              value={offerCount}
              valueClassName="text-positive"
            />

            <StatCard
              label="Rejected"
              value={rejectedCount}
              valueClassName="text-danger"
            />
          </div>

)}
        {!loading && !error && showForm && (
          <ApplicationForm
            key={editingApplication?.id ?? 'new'}
            application={editingApplication ?? undefined}
            onSaved={handleApplicationSaved}
            onCancel={handleCancel}
          />
        )}

{!loading && !error && (
  <div>
    <div className="mt-8 flex flex-col gap-4 sm:flex-row">
      <label className="flex-1 text-sm text-muted">
        Search
        <input
          type="search"
          placeholder="Search company or position..."
          value={search}
          onChange={(event) => setSearch(event.target.value)}
          className="mt-2 w-full rounded-lg border border-control bg-surface px-4 py-3 text-strong focus:outline-none focus:ring-2 focus:ring-accent"
        />
      </label>

      <label className="text-sm text-muted sm:w-48">
        Status
        <select
          value={statusFilter}
          onChange={(event) => setStatusFilter(event.target.value)}
          className="mt-2 w-full rounded-lg border border-control bg-surface px-4 py-3 text-strong focus:outline-none focus:ring-2 focus:ring-accent"
        >
          <option value="ALL">All statuses</option>
          <option value="APPLIED">Applied</option>
          <option value="INTERVIEW">Interview</option>
          <option value="OFFER">Offer</option>
          <option value="REJECTED">Rejected</option>
        </select>
      </label>
    </div>

    <p role="status" className="mt-3 text-sm text-muted">
      {filteredApplications.length} of {applications.length} applications
    </p>

    <ApplicationTable
      applications={filteredApplications}
      onEdit={handleEdit}
      onDelete={handleDelete}
      actionsDisabled={showForm || deletingId !== null}
      deletingId={deletingId}
    />
  </div>
)}
      </div>
    </section>
  )
}
