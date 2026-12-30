# Job discovery

The **Discover jobs** section searches real listings from Himalayas and Arbeitnow. **My applications**
retains the existing PostgreSQL-backed application log and its create, edit and
delete operations.

## Start

From the project root, with Docker Desktop running:

```powershell
docker compose up --build -d --wait
```

Open [the application](http://localhost:3000). The initial search uses `Java`,
`Europe` and `Entry-level / Junior`. Select a country of residence for a more
specific location match, change keywords, then press **Search jobs**.
The initial search includes descriptions and categories; **Search titles only**
starts disabled because technology names often appear in the description rather
than the role title. **Hide AI training jobs** starts enabled. Both remain optional.

The **Remote** selector beside the discovery heading offers **Remote**,
**On-site / hybrid** and **All work arrangements**. Remote uses Himalayas;
on-site / hybrid uses Arbeitnow jobs explicitly marked `remote: false`.
All work arrangements combines Himalayas remote jobs with Arbeitnow non-remote jobs.
Arbeitnow remote rows are omitted because its city field does not specify remote
hiring eligibility; the app does not infer remote work eligibility from an office city.
Missing remote flags are not guessed. Arbeitnow does not provide separate
on-site and hybrid flags, so those options are deliberately grouped. Confirm
office attendance in the original advertisement. Its coverage is strongest in
Europe; worldwide filters do not imply comprehensive coverage in every country.
Arbeitnow's public API also requires no API key.

Regions now include all seven continents and **Any location**. Country options
follow the selected region, and changing region clears the selected country.
For remote roles the country describes hiring eligibility; for other roles it
describes the office location. **All work arrangements** applies the appropriate
interpretation to each listing. Unknown office locations match only an
unrestricted **Any location / Any country** search, never a guessed worldwide
opening. Explicit country names and codes are recognized, with a small fallback
map for common city-only labels; unrecognized city-only locations are omitted
from country/continent searches. Remote region labels such as APAC, EMEA and
Americas are matched to the appropriate country groups.

The public Himalayas API works without a key. An optional `HIMALAYAS_API_KEY` can
be added to the existing root `.env` to use a key issued by the provider. It is
passed only to the backend, never to browser code. Keep the existing database
password and `.env`; do not replace them when adding this option.

## Request flow

```mermaid
flowchart LR
  UI[JobDiscovery.tsx] --> API[frontend api.ts]
  API --> C[JobPostingController]
  C --> S[JobSearchService]
  S --> H[HimalayasClient]
  H --> P[Himalayas public API]
  S --> A[ArbeitnowClient]
  A --> AP[Arbeitnow public API]
  S --> Cache[In-memory cache: one hour]
```

These are search results, separate from the `JobApplication` database entity.
Browsing or clicking **View & apply** does not create an application record.
The link opens the provider's supplied application URL unchanged.

## Backend endpoints

`GET /api/jobs` accepts:

| Parameter | Default | Meaning |
| --- | --- | --- |
| `keywords` | empty | All supplied words must occur in the listing; `Java` does not match `JavaScript` |
| `region` | `EUROPE` | `ANYWHERE`, `EUROPE`, `ASIA`, `AFRICA`, `NORTH_AMERICA`, `SOUTH_AMERICA`, `OCEANIA`, `ANTARCTICA` |
| `workArrangement` | `REMOTE` | `REMOTE`, `NON_REMOTE` (on-site / hybrid), or `ANY` |
| `country` | empty | Optional ISO two-letter country code, for example `HU` or `DE` |
| `seniority` | empty | Optional `Entry-level`, `Mid-level`, `Senior`, `Manager`, `Director`, `Executive` |
| `updatedWithinDays` | `0` | `0` (any date), `7`, `14` or `30` |
| `page` | `1` | Filtered results page, from 1 through 500; each contains up to 10 matches |
| `searchId` | empty | Session ID returned by the first response; send on continuation and back/next requests |
| `titleOnly` | `false` | Match every keyword against the title only |
| `excludeAiTraining` | `false` | Ask Himalayas to hide jobs classified as AI training; the UI initially sends `true` |

The endpoint returns `jobs`, `page`, `lastPage`, `nextPage`, `scannedCount`,
`hasNextPage`, `fetchedAt`, `searchId` and `pageReady`. `page` and `nextPage` are
filtered results page numbers. `lastPage` is diagnostic metadata for the last
source page fetched; it is not the number to send for the next results page.
`scannedCount` is cumulative across this search session. With multiple providers,
`lastPage` counts fetched source batches rather than a particular provider's page.
Each provider has an independent cursor. Providers take turns when new batches
are needed; results preserve collection order, not a merged global date order.
Unique IDs are removed within a feed; separate cross-postings across providers
may remain. The work arrangement is part of the session/cache key.

Each job also includes `source`, `sourceUrl`, `workArrangement` and `location`.
Source credit and application links follow the actual provider. `expiresAt`
can be null for Arbeitnow because that feed supplies no closing date; the app
does not invent one. Its `created_at` is displayed as **Posted**, whereas
Himalayas `pubDate` is displayed as **Updated**. The shared date filter checks
the available posted/updated timestamp.

A 200 response with `pageReady: false` is progress, not an empty search result.
The frontend automatically repeats the same logical page with the returned
`searchId`, displaying scan progress until the page is ready. `jobs` stays empty
during this progress phase, so partially collected pages are never displayed.
When ready, the page has ten matches, or fewer if no more eligible source results
remain. A one-match lookahead establishes whether a next results page exists.
`GET /api/jobs/countries` returns supported country codes, English names and
`regions` memberships for each country. The earlier `european` field remains
available for compatibility. Some transcontinental countries appear in more
than one region.

Example through Docker's frontend proxy:

```powershell
Invoke-RestMethod -Uri 'http://localhost:3000/api/jobs?keywords=Java&region=EUROPE&country=HU&seniority=Entry-level&page=1'
```

Invalid filters return the shared 400 JSON format. Provider failures return 502
or 503 with a readable message. A provider rate limit returns 503 and a
`Retry-After` header. Failed searches are not replaced with sample data.
An expired, evicted or restarted search session returns 409; the UI offers
**Start a new search** rather than silently changing the result order midway.

## Search semantics and freshness

- **Search titles only** applies whole-word matching exclusively to each job's
  title. With it disabled, matching also considers the description, excerpt and
  categories. `Java` still does not match `JavaScript` in either mode. Title-only
  matching happens locally on each provider page. An empty strict-title search
  offers **Search descriptions too**; the app never silently drops this filter.
- **Hide AI training jobs** sends `ai_training=hide` to the source search API.
  The source can still return misclassified training jobs. A local check also
  excludes explicit AI/LLM trainer, tutor, evaluator and annotation roles in
  titles or categories. Ordinary AI developer titles and descriptions mentioning
  model training are not excluded on that basis alone. These are conservative
  text rules, not a guarantee of perfect classification. With the option disabled,
  the source parameter and local training-role check are both disabled. These
  options are included in the cache key, so switching cannot reuse another mode.
  The explanatory text is visible only while the form's toggle is enabled.
  Arbeitnow has no upstream AI-training filter; the same local title/tag checks
  are applied. Its experience labels are normalized from explicit title and
  job-type clues (including junior, internship and selected multilingual labels).
  Ambiguous levels do not pass a specific experience filter. These remain text
  rules and source classifications, not a guarantee of personal eligibility.
- **Experience** requires the selected source label and rejects contradictions:
  a Junior result cannot also have a higher-level source label or an obvious
  senior/lead/management/executive title. For example, a CTO labelled both
  `Entry-level` and `Executive` is rejected from Junior searches. This stricter
  rule can omit ambiguous multi-level vacancies. Any experience disables these
  seniority checks. Unfamiliar titles can still be misclassified by the source.
- Form edits are drafts until **Search jobs** is pressed. The UI flags unapplied
  changes and displays the experience/title/AI filters used for the shown results.
- Himalayas supports one country per search request. For a Europe-wide query,
  the app searches the source and filters each returned page by its country
  restrictions. Worldwide listings are eligible, as are listings open in at
  least one European country. This is not a guarantee of eligibility everywhere
  in Europe. Select your own country and check the listing's requirements.
- Each session accumulates unique matching job IDs in source order and buffers
  surplus results. For example, source pages with 2, 6 and 3 matches produce a
  ten-job results page and retain the eleventh job for the next page. Duplicates
  across source pages are removed before allocating results pages.
- Each HTTP request fetches at most five source pages, and stops starting new
  source calls after ten seconds; an in-flight call retains its own timeout.
  The frontend automatically continues a pending page with the same session,
  so these work limits do not create short intermediate result pages or require
  the user to advance manually through empty source pages. **Cancel search**
  aborts browser polling; an already running server chunk may still complete.
- `jobs.length` counts matches on the displayed results page; `scannedCount`
  counts source listings checked cumulatively in the session. Neither is a
  global source total. Source traversal and results are capped at 500 pages each.
- Search sessions are cached in memory for one hour, with up to 16 filter-query
  sessions per backend instance. A new request without a session ID reuses a
  current matching filter session. Filters and page numbers are validated;
  a session cannot be consumed using another filter set. Concurrent requests
  for the same query serialize collection and share results. The cache clears
  on restart. Himalayas also caches search responses, so this is not a live
  confirmation that an employer is still hiring.
- Already expired listings are omitted, including listings that expire while
  a result remains in the backend cache. Allocated page boundaries stay fixed
  during a session to keep back navigation stable. If a job on an already
  allocated page expires, it is omitted without moving a job from another page;
  such a cached page can consequently contain fewer than ten jobs. Buffered
  expired jobs are removed before allocating the next page.
- `sourceUpdatedAt` comes from Himalayas `pubDate`, which the provider defines
  as **last updated**, not necessarily the original posting date.
  `fetchedAt` is the first backend fetch time in this session. Neither confirms that the
  employer is still hiring; jobs can close before `expiresAt`.
- Search results are not yet saved to PostgreSQL or periodically imported in
  the background. Search is triggered when opening the discovery view or
  submitting filters. Single-job closure checks and further providers can
  be added in later steps.

- Arbeitnow raw source pages are shared across searches for 15 minutes, with
  at most eight cached batches. Invalid/error responses are not cached. Pagination
  requests stay on the configured API host; provider-supplied `next` URLs are
  used only to determine whether another page exists. No HTML job-page scraping
  or browser-side secret is involved.

## Tests

The following deterministic tests require no PostgreSQL instance or API key:

```powershell
Set-Location backend
.\mvnw.cmd '-Dtest=JobApplicationControllerTest,HimalayasClientTest,ArbeitnowClientTest,GlobalJobSearchTest,JobSearchServiceTest,JobPostingControllerTest,JobRelevanceFilterTest,JobResultPaginationTest' test
Set-Location ..\frontend
npm.cmd test
npm.cmd run build
npm.cmd run lint
```

An opt-in smoke test contacts the real public API through the production Java
adapter, without a database. Availability and result counts can change:

```powershell
Set-Location ..\backend
$env:HIMALAYAS_LIVE_TEST = 'true'
.\mvnw.cmd '-Dtest=HimalayasLiveTest' test
Remove-Item Env:HIMALAYAS_LIVE_TEST
```

## Provider documentation

- [Himalayas API](https://himalayas.app/api)
- [Remote jobs API reference](https://himalayas.app/docs/remote-jobs-api)
- [Arbeitnow public API](https://www.arbeitnow.com/blog/job-board-api)

The UI credits Himalayas and uses the supplied `applicationLink`. This integration
displays listings in this application; it does not publish them to other job boards.
