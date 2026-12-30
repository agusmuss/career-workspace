import type {
  ApiErrorResponse,
  CreateJobApplicationRequest,
  JobApplication,
  JobCountryOption,
  JobSearchFilters,
  JobSearchResult,
  UpdateJobApplicationRequest,
} from './types'

export class ApiError extends Error implements ApiErrorResponse {
  readonly status: number
  readonly path: string
  readonly fieldErrors: Record<string, string>

  constructor(
    status: number,
    message: string,
    path: string,
    fieldErrors: Record<string, string> = {}
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.path = path
    this.fieldErrors = fieldErrors
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function defaultErrorMessage(status: number): string {
  if (status === 400) return 'Please check the application details.'
  if (status === 404) return 'Application not found.'
  if (status === 502 || status === 503 || status === 504) {
    return 'The service is temporarily unavailable. Please try again.'
  }
  return 'The request could not be completed. Please try again.'
}

async function readApiError(response: Response, url: string): Promise<ApiError> {
  const fallback = new ApiError(response.status, defaultErrorMessage(response.status), url)

  try {
    const body: unknown = await response.json()
    if (!isRecord(body)) return fallback

    const message = typeof body.message === 'string' && body.message.trim() !== ''
      ? body.message : fallback.message
    const path = typeof body.path === 'string' ? body.path : url
    const fieldErrors = isRecord(body.fieldErrors)
      ? Object.fromEntries(
          Object.entries(body.fieldErrors).filter(
            (entry): entry is [string, string] =>
              typeof entry[1] === 'string' && entry[1].trim() !== ''
          )
        )
      : {}

    return new ApiError(response.status, message, path, fieldErrors)
  } catch {
    return fallback
  }
}

async function requestApi(url: string, options?: RequestInit): Promise<Response> {
  let response: Response

  try {
    response = await fetch(url, options)
  } catch (error) {
    if (error instanceof Error && error.name === 'AbortError') throw error
    throw new ApiError(0, 'Cannot connect to the server. Please try again.', url)
  }

  if (!response.ok) throw await readApiError(response, url)
  return response
}

export async function getApplications(): Promise<JobApplication[]> {
  const response = await requestApi('/api/applications')

  const applications: JobApplication[] = await response.json()

  return applications
}

export async function createApplication(
  request: CreateJobApplicationRequest
): Promise<JobApplication> {
  const response = await requestApi('/api/applications', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(request),
  })

  const created: JobApplication = await response.json()

  return created
}

export async function updateApplication(
  id: number,
  request: UpdateJobApplicationRequest
): Promise<JobApplication> {
  const response = await requestApi('/api/applications/' + id, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(request),
  })

  const updated: JobApplication = await response.json()

  return updated
}

export async function deleteApplication(id: number): Promise<void> {
  await requestApi('/api/applications/' + id, {
    method: 'DELETE',
  })
}

export async function searchJobs(
  filters: JobSearchFilters,
  signal?: AbortSignal,
  searchId?: string | null
): Promise<JobSearchResult> {
  const query = new URLSearchParams({
    keywords: filters.keywords,
    region: filters.region,
    country: filters.country,
    seniority: filters.seniority,
    updatedWithinDays: String(filters.updatedWithinDays),
    page: String(filters.page),
    titleOnly: String(filters.titleOnly),
    excludeAiTraining: String(filters.excludeAiTraining),
    workArrangement: filters.workArrangement ?? 'REMOTE',
  })
  if (searchId) query.set('searchId', searchId)
  const response = await requestApi('/api/jobs?' + query.toString(), { signal })
  return response.json()
}

function waitForScan(signal?: AbortSignal): Promise<void> {
  return new Promise((resolve) => {
    function finish() {
      clearTimeout(timer)
      signal?.removeEventListener('abort', finish)
      resolve()
    }
    const timer = setTimeout(finish, 350)
    signal?.addEventListener('abort', finish, { once: true })
    if (signal?.aborted) finish()
  })
}

export async function getJobPage(
  filters: JobSearchFilters,
  options: {
    signal?: AbortSignal
    searchId?: string | null
    onProgress?: (progress: JobSearchResult) => void
  } = {}
): Promise<JobSearchResult> {
  let searchId = options.searchId
  while (true) {
    options.signal?.throwIfAborted()
    const result = await searchJobs(filters, options.signal, searchId)
    options.signal?.throwIfAborted()
    searchId = result.searchId ?? searchId
    options.onProgress?.(result)
    if (result.pageReady !== false) return result
    if (!searchId) throw new ApiError(502, 'The server could not continue this search. Please try again.', '/api/jobs')
    await waitForScan(options.signal)
  }
}

export async function getJobCountries(signal?: AbortSignal): Promise<JobCountryOption[]> {
  const response = await requestApi('/api/jobs/countries', { signal })
  return response.json()
}
