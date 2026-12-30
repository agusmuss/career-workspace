# Career Workspace

A full-stack job discovery and application tracking app built with **Java, Spring Boot, PostgreSQL, React and TypeScript**.

Search real job listings, filter opportunities by location and work arrangement, and keep your applications organised in a persistent dashboard. Docker Compose runs the frontend, backend and database together.

## Features

- **Job discovery:** real listings from the public Himalayas and Arbeitnow APIs, with visible source credit and links to the original advertisements.
- **Search filters:** keywords, title-only matching, continent, country, experience level, posted/updated date and an optional AI-training exclusion filter.
- **Work arrangements:** Remote, On-site / hybrid, or All work arrangements. Remote is the default.
- **Result pagination:** up to 10 matching jobs per page, automatic source-page collection, buffered surplus results and stable back/next navigation within a search session.
- **Application tracking:** create, view, edit and delete applications; search by company or position and filter by status.
- **Dashboard:** counts for applications, interviews, offers and rejections.
- **Themes:** Dark (default), Light, Warm and Aero, with a saved browser preference.
- **Validation and errors:** request validation, shared JSON error responses and readable frontend messages.
- **Persistence:** PostgreSQL with a Docker volume that survives ordinary container recreation.

## Stack

| Layer | Technology |
| --- | --- |
| Backend | Java 21, Spring Boot, Spring Web MVC, Spring Data JPA, Bean Validation |
| Database | PostgreSQL 17 |
| Frontend | React, TypeScript, Vite, Tailwind CSS |
| Production frontend | Nginx, including an `/api` reverse proxy |
| Packaging | Docker and Docker Compose |
| Tests | JUnit, Mockito, MockMvc, MockRestServiceServer, Node.js test runner |

## Run locally with Docker

Requirements: Git, Docker Desktop running in Linux-container mode, and Docker Compose.
Java and Node.js are installed inside the image build stages, so local installations
are only needed if you develop or run tests outside Docker.

1. Clone this repository and open its root directory.
2. Create a local configuration file:

   ```powershell
   Copy-Item .env.example .env
   ```

3. Set `POSTGRES_PASSWORD` in `.env` to your own local database password.
   Keep this file when restarting the app. `HIMALAYAS_API_KEY` is optional.
4. Build and start all services:

   ```powershell
   docker compose up --build -d --wait
   ```

5. Open **[localhost:3000](http://localhost:3000/)**.

Only the frontend is published, on the local loopback address. The API and database
communicate over the Compose network. `APP_PORT` in `.env` changes the browser port.

```powershell
docker compose ps
docker compose down
docker compose up -d --wait
```

Ordinary `docker compose down` keeps the database volume and its records.
See [DOCKER.md](DOCKER.md) for service details, healthchecks and routine commands.

## Architecture

```mermaid
flowchart LR
    Browser[React + TypeScript] --> Proxy[Nginx /api proxy]
    Proxy --> API[Spring Boot controllers]
    API --> Applications[JobApplicationService]
    Applications --> Repository[Spring Data JPA repository]
    Repository --> Database[(PostgreSQL)]
    API --> Discovery[JobSearchService]
    Discovery --> Sessions[Search-session cache and result buffers]
    Discovery --> Himalayas[Himalayas API: remote jobs]
    Discovery --> Arbeitnow[Arbeitnow API: on-site / hybrid jobs]
```

Discovery results and saved applications have separate flows. Viewing or applying
to a discovered job does not automatically create an application record.

```text
backend/             Spring Boot API and Java tests
frontend/            React application and frontend tests
compose.yaml         Frontend, backend and PostgreSQL services
API.md               Endpoint and error-response documentation
JOB_DISCOVERY.md     Providers, filters, pagination and cache semantics
DOCKER.md            Container setup and operations
THEMES.md            Theme implementation and verification notes
```

## API overview

| Method | Endpoint | Purpose |
| --- | --- | --- |
| GET | `/api/applications` | List saved applications |
| POST | `/api/applications` | Create an application |
| GET | `/api/applications/{id}` | Find an application |
| PUT | `/api/applications/{id}` | Update an application |
| DELETE | `/api/applications/{id}` | Delete an application |
| GET | `/api/jobs` | Search external job listings |
| GET | `/api/jobs/countries` | List supported countries and continent memberships |

Application statuses are `APPLIED`, `INTERVIEW`, `OFFER` and `REJECTED`.
See [API.md](API.md) and [JOB_DISCOVERY.md](JOB_DISCOVERY.md) for request formats,
validation rules and pagination parameters.

## Verification

The deterministic suites were verified locally with **95 backend tests** and
**30 frontend tests** passing, plus a successful frontend build and lint check.
The following backend suite uses mocks and does not require a database or API key:

```powershell
Set-Location backend
.\mvnw.cmd '-Dtest=JobApplicationControllerTest,HimalayasClientTest,ArbeitnowClientTest,GlobalJobSearchTest,JobSearchServiceTest,JobPostingControllerTest,JobRelevanceFilterTest,JobResultPaginationTest' test
Set-Location ..\frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
npm.cmd run lint
```

For these local checks, install Java 21 and Node.js 22.15 or newer. The Maven
wrapper is included. On macOS/Linux, use `./mvnw`, `npm` and normal shell directory
commands instead of their Windows equivalents. The full Spring context test also
requires a configured PostgreSQL database and `DB_PASSWORD`; live provider smoke
tests are opt-in and documented in [JOB_DISCOVERY.md](JOB_DISCOVERY.md).

## Scope and data coverage

- This is currently a **single-user local application**. User accounts and authentication are not implemented.
- Himalayas supplies remote jobs. Arbeitnow supplies jobs explicitly marked non-remote; it does not distinguish on-site from hybrid, so those are grouped. Its coverage is strongest in Europe.
- Continent and country filters narrow the available provider data; they do not imply comprehensive listings in every country or confirm personal work eligibility.
- Experience labels and AI-training detection depend on source metadata and conservative text checks. Review each employer's requirements.
- Results are cached and can close before their stated expiry. Arbeitnow does not supply an expiry date, so none is invented.
- Search sessions are held in memory and reset when the backend restarts. External listings are not imported into the application's PostgreSQL database.

Provider references: [Himalayas API](https://himalayas.app/docs/remote-jobs-api)
and [Arbeitnow API](https://www.arbeitnow.com/blog/job-board-api).
