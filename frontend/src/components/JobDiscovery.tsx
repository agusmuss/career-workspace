import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { ApiError, getJobCountries, getJobPage } from '../api'
import type { JobCountryOption, JobPosting, JobSearchFilters, JobSearchResult } from '../types'

const initialFilters: JobSearchFilters = {
  keywords: 'Java', region: 'EUROPE', country: '', seniority: 'Entry-level',
  updatedWithinDays: 0, page: 1, titleOnly: false, excludeAiTraining: true, workArrangement: 'REMOTE',
}

const regions = [
  ['ANYWHERE', 'Any location'], ['AFRICA', 'Africa'], ['ANTARCTICA', 'Antarctica'],
  ['ASIA', 'Asia'], ['EUROPE', 'Europe'], ['NORTH_AMERICA', 'North America'],
  ['SOUTH_AMERICA', 'South America'], ['OCEANIA', 'Oceania'],
] as const
const workArrangements = [
  ['REMOTE', 'Remote'], ['NON_REMOTE', 'On-site / hybrid'], ['ANY', 'All work arrangements'],
] as const

function workplaceLabel(value: string): string {
  return workArrangements.find(([id]) => id === value)?.[1] ?? 'Not specified'
}

const inputClass = 'mt-2 w-full rounded-lg border border-control bg-input px-3 py-2.5 text-strong focus:outline-none focus:ring-2 focus:ring-accent'
const buttonClass = 'rounded-lg border border-control px-4 py-2 text-sm hover:bg-hover focus:outline-none focus:ring-2 focus:ring-accent disabled:cursor-not-allowed disabled:opacity-50'
const dateFormatter = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })

function dateLabel(value: string): string {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'Unavailable' : dateFormatter.format(date)
}

function JobCard({ job }: { job: JobPosting }) {
  const countrySummary = job.countries.length === 0 ? 'Worldwide'
    : job.countries.length <= 3 ? job.countries.join(', ')
      : job.countries.slice(0, 3).join(', ') + ` +${job.countries.length - 3} more`

  return (
    <article className="surface-panel job-card rounded-2xl border border-edge bg-surface p-5 sm:p-6">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0">
          <p className="text-sm font-medium text-muted">{job.company}</p>
          <h3 className="mt-1 break-words text-xl font-semibold">{job.title}</h3>
          <div className="mt-3 flex flex-wrap gap-2 text-xs">
            {[...new Set([workplaceLabel(job.workArrangement), job.employmentType, ...job.seniority].filter(Boolean))].map((label) => (
              <span key={label} className="rounded-full border border-control bg-input px-2.5 py-1 text-body">{label}</span>
            ))}
          </div>
        </div>
        <a href={job.url} target="_blank" rel="noopener noreferrer"
          className="primary-button shrink-0 self-start rounded-lg px-4 py-2.5 text-sm font-semibold focus:outline-none focus:ring-2 focus:ring-accent">
          View &amp; apply <span aria-hidden="true">↗</span>
          <span className="sr-only"> for {job.title} at {job.company} on {job.source} (opens in a new tab)</span>
        </a>
      </div>
      {job.excerpt && <p className="mt-4 break-words text-sm leading-6 text-body">{job.excerpt}</p>}
      <p className="mt-4 text-sm text-muted"><span className="text-body">{job.workArrangement === 'REMOTE' ? 'Hiring locations:' : 'Job location:'}</span> {job.location || (job.workArrangement === 'REMOTE' ? countrySummary : job.countries.join(', ') || 'Not specified')}</p>
      {(job.countries.length > 3 || job.timezones.length > 0) && (
        <details className="mt-2 text-sm text-muted">
          <summary className="cursor-pointer rounded focus:outline-none focus:ring-2 focus:ring-accent">Location &amp; timezone details</summary>
          {job.countries.length > 3 && <p className="mt-2 leading-6">{job.countries.join(', ')}</p>}
          {job.timezones.length > 0 && <p className="mt-2 leading-6">Required UTC offsets: {job.timezones.map((offset) => `UTC${offset >= 0 ? '+' : ''}${offset}`).join(', ')}</p>}
        </details>
      )}
      <div className="mt-5 flex flex-wrap gap-x-5 gap-y-1 border-t border-edge pt-4 text-xs text-muted">
        <span>Source: <a href={job.sourceUrl} target="_blank" rel="noopener noreferrer" className="text-link underline hover:text-link-hover">{job.source}</a></span>
        {job.sourceUpdatedAt && <span>{job.source === 'Arbeitnow' ? 'Posted' : 'Updated'} <time dateTime={job.sourceUpdatedAt}>{dateLabel(job.sourceUpdatedAt)}</time></span>}
        {job.expiresAt && <span>Listing expires <time dateTime={job.expiresAt}>{dateLabel(job.expiresAt)}</time></span>}
      </div>
    </article>
  )
}

export default function JobDiscovery() {
  const [draft, setDraft] = useState(initialFilters)
  const [query, setQuery] = useState(initialFilters)
  const [countries, setCountries] = useState<JobCountryOption[]>([])
  const [countryError, setCountryError] = useState(false)
  const [result, setResult] = useState<JobSearchResult | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [attempt, setAttempt] = useState(0)
  const [scanCount, setScanCount] = useState(0)
  const [cancelled, setCancelled] = useState(false)
  const [searchExpired, setSearchExpired] = useState(false)
  const searchSession = useRef<string | null>(null)
  const activeSearch = useRef<AbortController | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    getJobCountries(controller.signal).then(setCountries).catch(() => {
      if (!controller.signal.aborted) setCountryError(true)
    })
    return () => controller.abort()
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    activeSearch.current = controller
    async function load() {
      setLoading(true)
      setError(null)
      setFieldErrors({})
      setResult(null)
      setScanCount(0)
      setCancelled(false)
      setSearchExpired(false)
      try {
        const data = await getJobPage(query, {
          signal: controller.signal,
          searchId: searchSession.current,
          onProgress(progress) {
            searchSession.current = progress.searchId ?? searchSession.current
            setScanCount(progress.scannedCount)
          },
        })
        if (!controller.signal.aborted) setResult(data)
      } catch (caught) {
        if (!controller.signal.aborted) {
          setError(caught instanceof ApiError ? caught.message : 'Could not load jobs. Please try again.')
          setFieldErrors(caught instanceof ApiError ? caught.fieldErrors : {})
          setSearchExpired(caught instanceof ApiError && caught.status === 409)
        }
      } finally {
        if (!controller.signal.aborted) setLoading(false)
      }
    }
    void load()
    return () => {
      controller.abort()
      if (activeSearch.current === controller) activeSearch.current = null
    }
  }, [query, attempt])

  function startSearch(filters: JobSearchFilters) {
    activeSearch.current?.abort()
    searchSession.current = null
    setLoading(true)
    setQuery({ ...filters, keywords: filters.keywords.trim(), page: 1 })
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    startSearch(draft)
  }

  function searchDescriptions() {
    const expanded = { ...query, titleOnly: false, page: 1 }
    setDraft(expanded)
    startSearch(expanded)
  }

  function nextResults() {
    if (!result?.hasNextPage || loading) return
    const nextPage = result.nextPage ?? query.page + 1
    setLoading(true)
    setQuery({ ...query, page: nextPage })
  }

  function previousResults() {
    if (query.page <= 1 || loading) return
    setLoading(true)
    setQuery({ ...query, page: query.page - 1 })
  }

  function cancelSearch() {
    activeSearch.current?.abort()
    setLoading(false)
    setCancelled(true)
  }

  const visibleCountries = countries.filter((country) => draft.region === 'ANYWHERE' || country.regions?.includes(draft.region))
  const filtersChanged = draft.keywords.trim() !== query.keywords
    || draft.region !== query.region || draft.country !== query.country
    || draft.seniority !== query.seniority || draft.updatedWithinDays !== query.updatedWithinDays
    || draft.titleOnly !== query.titleOnly || draft.excludeAiTraining !== query.excludeAiTraining
    || draft.workArrangement !== query.workArrangement

  return (
    <section aria-labelledby="discover-heading" className="py-8">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 id="discover-heading" className="text-2xl font-semibold">Discover jobs</h2>
          <p className="mt-2 text-sm text-muted">Real listings from <a href="https://himalayas.app" target="_blank" rel="noopener noreferrer" className="text-link underline">Himalayas</a> and <a href="https://www.arbeitnow.com" target="_blank" rel="noopener noreferrer" className="text-link underline">Arbeitnow</a>.</p>
        </div>
        <label className="shrink-0">
          <span className="sr-only">Work arrangement</span>
          <select value={draft.workArrangement} onChange={(event) => setDraft({ ...draft, workArrangement: event.target.value as JobSearchFilters['workArrangement'] })}
            className="cursor-pointer rounded-full border border-positive-edge bg-positive-bg px-3 py-1.5 text-sm text-positive focus:outline-none focus:ring-2 focus:ring-accent">
            {workArrangements.map(([value, label]) => <option key={value} value={value} className="bg-input text-strong">{label}</option>)}
          </select>
        </label>
      </div>

      <form onSubmit={submit} className="surface-panel mt-6 rounded-2xl border border-edge bg-surface p-5 sm:p-6">
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <label className="text-sm text-muted sm:col-span-2">
            Keywords
            <input type="search" value={draft.keywords} maxLength={120} placeholder="Java Backend"
              aria-describedby="keyword-help" onChange={(event) => setDraft({ ...draft, keywords: event.target.value })}
              className={inputClass} />
          </label>
          <label className="text-sm text-muted">Region
            <select value={draft.region} onChange={(event) => {
              const region = event.target.value as JobSearchFilters['region']
              setDraft({ ...draft, region, country: '' })
            }} className={inputClass}>
              {regions.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </label>
          <label className="text-sm text-muted">{draft.workArrangement === 'REMOTE' ? 'Country of residence' : draft.workArrangement === 'NON_REMOTE' ? 'Job location country' : 'Country'}
            <select value={draft.country} disabled={countries.length === 0}
              onChange={(event) => setDraft({ ...draft, country: event.target.value })} className={inputClass}>
              <option value="">{draft.region === 'ANYWHERE' ? 'Any country' : 'Any country in this region'}</option>
              {visibleCountries.map((country) => <option key={country.code} value={country.code}>{country.name}</option>)}
            </select>
          </label>
          <label className="text-sm text-muted">Experience
            <select value={draft.seniority} onChange={(event) => setDraft({ ...draft, seniority: event.target.value })} className={inputClass}>
              <option value="">Any experience</option>
              <option value="Entry-level">Entry-level / Junior</option>
              <option value="Mid-level">Mid-level</option>
              <option value="Senior">Senior</option>
              <option value="Manager">Manager</option>
              <option value="Director">Director</option>
              <option value="Executive">Executive</option>
            </select>
          </label>
          <label className="text-sm text-muted">Posted / updated
            <select value={draft.updatedWithinDays}
              onChange={(event) => setDraft({ ...draft, updatedWithinDays: Number(event.target.value) })} className={inputClass}>
              <option value={0}>Any date</option>
              <option value={7}>Last 7 days</option>
              <option value={14}>Last 14 days</option>
              <option value={30}>Last 30 days</option>
            </select>
          </label>
          <div className="flex items-end sm:col-span-2">
            <button type="submit" disabled={loading}
              className="primary-button w-full rounded-lg px-5 py-2.5 text-sm font-semibold focus:outline-none focus:ring-2 focus:ring-accent disabled:cursor-not-allowed disabled:opacity-60 sm:w-auto">
              {loading ? 'Searching…' : 'Search jobs'}
            </button>
          </div>
        </div>
        <fieldset className="mt-5 flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:gap-x-6">
          <legend className="sr-only">Additional search filters</legend>
          <label className="flex cursor-pointer items-center gap-2 text-sm text-body">
            <input type="checkbox" checked={draft.titleOnly} aria-describedby="keyword-help"
              onChange={(event) => setDraft({ ...draft, titleOnly: event.target.checked })}
              className="h-4 w-4 accent-accent focus:outline-none focus:ring-2 focus:ring-accent" />
            Search titles only
          </label>
          <label className="flex cursor-pointer items-center gap-2 text-sm text-body">
            <input type="checkbox" checked={draft.excludeAiTraining} aria-describedby={draft.excludeAiTraining ? 'ai-training-help' : undefined}
              onChange={(event) => setDraft({ ...draft, excludeAiTraining: event.target.checked })}
              className="h-4 w-4 accent-accent focus:outline-none focus:ring-2 focus:ring-accent" />
            Hide AI training jobs
          </label>
        </fieldset>
        <p id="keyword-help" className="mt-4 text-xs leading-5 text-muted">All keywords must appear as whole words {draft.titleOnly ? 'in the job title' : 'in the title, description or categories'}.</p>
        <p className="mt-1 text-xs leading-5 text-muted">{draft.workArrangement === 'REMOTE'
          ? draft.region === 'ANYWHERE' ? 'Remote jobs can still have country restrictions. Select your country for a closer match.' : 'Includes worldwide remote roles and roles open in at least one country in the selected region. Select your country for a closer match.'
          : draft.workArrangement === 'ANY' ? 'Location filters match hiring countries for remote roles and office locations for other roles. Check each listing’s requirements.' : 'Location filters match the advertised job location. Confirm attendance and relocation requirements before applying.'}</p>
        {draft.workArrangement !== 'REMOTE' && <p className="mt-1 text-xs leading-5 text-muted">On-site and hybrid roles are grouped; check each listing for office attendance. Coverage currently focuses on Europe.</p>}
        {draft.excludeAiTraining && <p id="ai-training-help" className="mt-1 text-xs leading-5 text-muted">Hides AI training jobs using source labels and clear training roles in titles and categories.</p>}
        {filtersChanged && <p role="status" className="mt-3 text-sm text-warning">Filters changed. Press Search jobs to update the results below.</p>}
        {countryError && <p role="status" className="mt-2 text-sm text-warning">Country options could not load. Regional search is still available; reload the page to try again.</p>}
      </form>

      {loading && <div className="mt-6 flex flex-wrap items-center justify-between gap-3">
        <p role="status" className="text-sm text-muted">Preparing page {query.page}: collecting up to 10 matching jobs…{scanCount > 0 ? ` ${scanCount} source listings checked.` : ''}</p>
        <button type="button" onClick={cancelSearch} className={buttonClass}>Cancel search</button>
      </div>}
      {cancelled && <p role="status" className="mt-6 text-sm text-muted">Search cancelled. Adjust your filters and press Search jobs to start again.</p>}
      {error && (
        <div role="alert" className="mt-6 rounded-xl border border-danger-edge bg-danger-bg/30 p-5">
          <p className="text-danger">{error}</p>
          {Object.entries(fieldErrors).length > 0 && <ul className="mt-2 list-inside list-disc text-sm text-danger">
            {Object.entries(fieldErrors).map(([field, message]) => <li key={field}>{message}</li>)}
          </ul>}
          <button type="button" onClick={() => searchExpired ? startSearch(draft) : setAttempt((value) => value + 1)} className={buttonClass + ' mt-4'}>{searchExpired ? 'Start a new search' : 'Try again'}</button>
        </div>
      )}

      {!loading && result && (
        <div aria-busy={loading}>
          <div className="mt-6 flex flex-wrap items-center justify-between gap-2 text-sm text-muted">
            <p role="status">{result.jobs.length} matching {result.jobs.length === 1 ? 'job' : 'jobs'} · Page {result.page} · {result.scannedCount} source listings checked</p>
            <p className="text-xs">Fetched <time dateTime={result.fetchedAt}>{new Date(result.fetchedAt).toLocaleString('en-GB')}</time></p>
          </div>
          <p className="mt-2 text-xs text-muted">Applied filters: {workplaceLabel(query.workArrangement)} · {query.seniority || 'Any experience'} · {query.titleOnly ? 'Titles only' : 'Full listing'} · {query.excludeAiTraining ? 'AI training hidden' : 'AI training included'}</p>
          <div className="mt-4 space-y-4">
            {result.jobs.map((job) => <JobCard key={job.id} job={job} />)}
            {result.jobs.length === 0 && <div className="surface-panel rounded-2xl border border-edge bg-surface p-8 text-center">
              <h3 className="font-semibold">{result.hasNextPage ? 'No matches in the listings checked so far' : 'No matches in the checked search results'}</h3>
              <p className="mt-2 text-sm leading-6 text-muted">{query.titleOnly ? 'Every keyword must appear in the job title. A role titled “Junior Frontend Developer” may mention TypeScript only in its description. ' : ''}{result.hasNextPage ? 'More source listings remain. Continue searching or adjust your filters.' : 'No further source pages are available through this search. Try broader keywords, experience or location filters.'}</p>
              {query.titleOnly && !filtersChanged && <button type="button" onClick={searchDescriptions} className={buttonClass + ' mt-4'}>Search descriptions too</button>}
            </div>}
          </div>
          <nav aria-label="Job result pages" className="mt-6 flex items-center justify-between gap-4">
            <button type="button" disabled={query.page <= 1} onClick={previousResults} className={buttonClass}>Previous</button>
            <span className="text-sm text-muted">Page {result.page}</span>
            <button type="button" disabled={!result.hasNextPage} onClick={nextResults} className={buttonClass}>Next page</button>
          </nav>
          <p className="mt-4 text-xs leading-5 text-muted">Each page contains up to 10 matching jobs. More source listings are checked automatically and extra matches are kept for the next page. The final page can contain fewer jobs. Check each listing’s experience and location requirements before applying.</p>
        </div>
      )}
    </section>
  )
}
