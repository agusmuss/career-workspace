import assert from 'node:assert/strict'
import { afterEach, mock, test } from 'node:test'
import {
  ApiError,
  createApplication,
  deleteApplication,
  getApplications,
  getJobCountries,
  getJobPage,
  searchJobs,
  updateApplication,
} from '../src/api.ts'

const request = {
  company: 'Test Company',
  position: 'Junior Developer',
  status: 'APPLIED',
  appliedDate: '2026-12-19',
  notes: null,
}

const saved = { id: 42, ...request }

function respondWithJson(status, body) {
  return mock.method(globalThis, 'fetch', async () => new Response(
    JSON.stringify(body),
    { status, headers: { 'Content-Type': 'application/json' } }
  ))
}

afterEach(() => mock.restoreAll())

test('loads a successful application list', async () => {
  respondWithJson(200, [saved])
  assert.deepEqual(await getApplications(), [saved])
})

test('preserves the backend validation message and field errors', async () => {
  respondWithJson(400, {
    status: 400,
    message: 'Check the highlighted fields.',
    path: '/api/applications',
    fieldErrors: { company: 'Company is required.' },
  })

  await assert.rejects(createApplication(request), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.status, 400)
    assert.equal(error.message, 'Check the highlighted fields.')
    assert.equal(error.path, '/api/applications')
    assert.deepEqual(error.fieldErrors, { company: 'Company is required.' })
    return true
  })
})

test('shows the backend not-found message for an update', async () => {
  respondWithJson(404, {
    status: 404,
    message: 'This application was removed.',
    path: '/api/applications/42',
    fieldErrors: {},
  })

  await assert.rejects(updateApplication(42, request), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.status, 404)
    assert.equal(error.message, 'This application was removed.')
    assert.deepEqual(error.fieldErrors, {})
    return true
  })
})

test('shows the backend not-found message for a deletion', async () => {
  respondWithJson(404, {
    status: 404,
    message: 'This application was removed.',
    path: '/api/applications/42',
    fieldErrors: {},
  })

  await assert.rejects(deleteApplication(42), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.message, 'This application was removed.')
    return true
  })
})

test('accepts an empty 204 deletion response', async () => {
  mock.method(globalThis, 'fetch', async () => new Response(null, { status: 204 }))
  assert.equal(await deleteApplication(42), undefined)
})

test('uses a readable fallback for an HTML proxy error', async () => {
  mock.method(globalThis, 'fetch', async () => new Response(
    '<html>Bad Gateway</html>',
    { status: 502, headers: { 'Content-Type': 'text/html' } }
  ))

  await assert.rejects(getApplications(), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.status, 502)
    assert.equal(error.message, 'The service is temporarily unavailable. Please try again.')
    assert.deepEqual(error.fieldErrors, {})
    return true
  })
})

test('uses a fallback when an error body is malformed JSON', async () => {
  mock.method(globalThis, 'fetch', async () => new Response('{', { status: 400 }))

  await assert.rejects(createApplication(request), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.message, 'Please check the application details.')
    return true
  })
})

test('uses a fallback when an error body is not an object', async () => {
  respondWithJson(400, ['unexpected response'])

  await assert.rejects(createApplication(request), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.status, 400)
    assert.equal(error.path, '/api/applications')
    assert.equal(error.message, 'Please check the application details.')
    return true
  })
})

test('ignores non-text field errors and trusts the HTTP status', async () => {
  respondWithJson(400, {
    status: 500,
    message: 'Check the highlighted fields.',
    path: '/api/applications',
    fieldErrors: {
      company: 'Company is required.',
      position: null,
      notes: ['unexpected array'],
      status: 42,
    },
  })

  await assert.rejects(createApplication(request), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.status, 400)
    assert.deepEqual(error.fieldErrors, { company: 'Company is required.' })
    return true
  })
})

test('uses a readable message when the server cannot be reached', async () => {
  mock.method(globalThis, 'fetch', async () => {
    throw new TypeError('fetch failed')
  })

  await assert.rejects(getApplications(), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.status, 0)
    assert.equal(error.message, 'Cannot connect to the server. Please try again.')
    return true
  })
})

test('preserves the update URL, method and JSON payload', async () => {
  const update = { ...request, status: 'INTERVIEW' }
  const updated = { id: 42, ...update }
  const fetchMock = respondWithJson(200, updated)

  assert.deepEqual(await updateApplication(42, update), updated)

  const [url, options] = fetchMock.mock.calls[0].arguments
  assert.equal(url, '/api/applications/42')
  assert.equal(options.method, 'PUT')
  assert.equal(options.headers['Content-Type'], 'application/json')
  assert.deepEqual(JSON.parse(options.body), update)
})

test('encodes job search filters and keeps the abort signal', async () => {
  const result = { jobs: [], page: 2, scannedCount: 20, hasNextPage: true, fetchedAt: '2026-12-28T12:00:00Z' }
  const fetchMock = respondWithJson(200, result)
  const controller = new AbortController()
  assert.deepEqual(await searchJobs({
    keywords: 'Java C++', region: 'EUROPE', country: 'HU', seniority: 'Entry-level',
    updatedWithinDays: 7, page: 2, titleOnly: true, excludeAiTraining: true,
  }, controller.signal), result)
  const [url, options] = fetchMock.mock.calls[0].arguments
  const parsed = new URL(url, 'http://localhost')
  assert.equal(parsed.pathname, '/api/jobs')
  assert.equal(parsed.searchParams.get('keywords'), 'Java C++')
  assert.equal(parsed.searchParams.get('country'), 'HU')
  assert.equal(parsed.searchParams.get('seniority'), 'Entry-level')
  assert.equal(parsed.searchParams.get('page'), '2')
  assert.equal(parsed.searchParams.get('updatedWithinDays'), '7')
  assert.equal(parsed.searchParams.get('titleOnly'), 'true')
  assert.equal(parsed.searchParams.get('excludeAiTraining'), 'true')
  assert.equal(options.signal, controller.signal)
})

test('reads provider errors through the common API error format', async () => {
  respondWithJson(503, { status: 503, message: 'Himalayas could not be reached. Please try again.', path: '/api/jobs', fieldErrors: {} })
  await assert.rejects(searchJobs({ keywords: '', region: 'EUROPE', country: '', seniority: '', updatedWithinDays: 0, page: 1, titleOnly: false, excludeAiTraining: false }), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.status, 503)
    assert.equal(error.message, 'Himalayas could not be reached. Please try again.')
    return true
  })
})

test('loads country options from our own backend', async () => {
  const countries = [{ code: 'HU', name: 'Hungary', european: true }]
  const fetchMock = respondWithJson(200, countries)
  assert.deepEqual(await getJobCountries(), countries)
  assert.equal(fetchMock.mock.calls[0].arguments[0], '/api/jobs/countries')
})

test('sends false when optional search restrictions are switched off', async () => {
  const fetchMock = respondWithJson(200, { jobs: [], page: 1, scannedCount: 0, hasNextPage: false, fetchedAt: '2026-12-28T12:00:00Z' })
  await searchJobs({ keywords: 'Java', region: 'EUROPE', country: '', seniority: '', updatedWithinDays: 0, page: 1, titleOnly: false, excludeAiTraining: false })
  const parsed = new URL(fetchMock.mock.calls[0].arguments[0], 'http://localhost')
  assert.equal(parsed.searchParams.get('titleOnly'), 'false')
  assert.equal(parsed.searchParams.get('excludeAiTraining'), 'false')
})

test('preserves logical pagination and its search session metadata', async () => {
  const result = { jobs: [], page: 1, lastPage: 5, nextPage: 2, scannedCount: 100, hasNextPage: true, fetchedAt: '2026-12-30T12:00:00Z', searchId: 'search-session', pageReady: true }
  respondWithJson(200, result)
  const received = await searchJobs({ keywords: 'TypeScript', region: 'EUROPE', country: '', seniority: 'Entry-level', updatedWithinDays: 0, page: 1, titleOnly: true, excludeAiTraining: true })
  assert.equal(received.nextPage, 2)
  assert.equal(received.lastPage, 5)
  assert.equal(received.scannedCount, 100)
  assert.equal(received.hasNextPage, true)
  assert.equal(received.searchId, 'search-session')
})

const jobFilters = { keywords: 'TypeScript', region: 'EUROPE', country: '', seniority: 'Entry-level', updatedWithinDays: 0, page: 1, titleOnly: false, excludeAiTraining: true }

test('sends the selected continent, country and non-remote work arrangement', async () => {
  const fetchMock = respondWithJson(200, { jobs: [], page: 1, pageReady: true })
  await searchJobs({ ...jobFilters, region: 'ASIA', country: 'JP', workArrangement: 'NON_REMOTE' })
  const query = new URL(fetchMock.mock.calls[0].arguments[0], 'http://localhost').searchParams
  assert.equal(query.get('region'), 'ASIA')
  assert.equal(query.get('country'), 'JP')
  assert.equal(query.get('workArrangement'), 'NON_REMOTE')
})

test('all work arrangements remain selected on subsequent result pages', async () => {
  const fetchMock = respondWithJson(200, { jobs: [], page: 2, pageReady: true, searchId: 'mixed-search' })
  await getJobPage({ ...jobFilters, workArrangement: 'ANY', page: 2 }, { searchId: 'mixed-search' })
  const query = new URL(fetchMock.mock.calls[0].arguments[0], 'http://localhost').searchParams
  assert.equal(query.get('workArrangement'), 'ANY')
  assert.equal(query.get('page'), '2')
  assert.equal(query.get('searchId'), 'mixed-search')
})
const scanProgress = { jobs: [], page: 1, lastPage: 5, nextPage: null, scannedCount: 100, hasNextPage: false, fetchedAt: '2026-12-30T12:00:00Z', searchId: 'search-session', pageReady: false }

test('automatically continues collecting ten matches on the same results page', async () => {
  const complete = { ...scanProgress, jobs: Array.from({ length: 10 }, (_, id) => ({ id: String(id) })), pageReady: true, hasNextPage: true, nextPage: 2, scannedCount: 140 }
  const progress = []
  let calls = 0
  const fetchMock = mock.method(globalThis, 'fetch', async () => new Response(JSON.stringify(calls++ === 0 ? scanProgress : complete), { status: 200 }))
  const result = await getJobPage(jobFilters, { onProgress: (value) => progress.push(value.scannedCount) })
  assert.equal(result.jobs.length, 10)
  assert.deepEqual(progress, [100, 140])
  const firstUrl = new URL(fetchMock.mock.calls[0].arguments[0], 'http://localhost')
  const secondUrl = new URL(fetchMock.mock.calls[1].arguments[0], 'http://localhost')
  assert.equal(firstUrl.searchParams.has('searchId'), false)
  assert.equal(secondUrl.searchParams.get('searchId'), 'search-session')
  assert.equal(secondUrl.searchParams.get('page'), '1')
})

test('next and previous result pages carry the same search session', async () => {
  const fetchMock = respondWithJson(200, { ...scanProgress, page: 2, pageReady: true })
  await getJobPage({ ...jobFilters, page: 2 }, { searchId: 'search-session' })
  const url = new URL(fetchMock.mock.calls[0].arguments[0], 'http://localhost')
  assert.equal(url.searchParams.get('page'), '2')
  assert.equal(url.searchParams.get('searchId'), 'search-session')
})

test('cancelling while collecting prevents additional source-scan requests', async () => {
  const controller = new AbortController()
  const fetchMock = respondWithJson(200, scanProgress)
  await assert.rejects(getJobPage(jobFilters, {
    signal: controller.signal,
    onProgress: () => controller.abort(),
  }), { name: 'AbortError' })
  assert.equal(fetchMock.mock.calls.length, 1)
})

test('a pending response without a search session fails instead of looping forever', async () => {
  respondWithJson(200, { ...scanProgress, searchId: null })
  await assert.rejects(getJobPage(jobFilters), (error) => error instanceof ApiError && error.status === 502)
})

test('an expired search is reported without silently restarting midway through its pages', async () => {
  const fetchMock = respondWithJson(409, { status: 409, message: 'This search has expired.', path: '/api/jobs', fieldErrors: {} })
  await assert.rejects(getJobPage({ ...jobFilters, page: 2 }, { searchId: 'expired-session' }),
    (error) => error instanceof ApiError && error.status === 409)
  assert.equal(fetchMock.mock.calls.length, 1)
})

test('does not turn an aborted search into a connection error', async () => {
  mock.method(globalThis, 'fetch', async () => { throw new DOMException('Cancelled', 'AbortError') })
  await assert.rejects(searchJobs({ keywords: '', region: 'EUROPE', country: '', seniority: '', updatedWithinDays: 0, page: 1, titleOnly: false, excludeAiTraining: false }), { name: 'AbortError' })
})
