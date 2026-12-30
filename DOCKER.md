# Running with Docker Compose

Requirements: Docker Desktop running in Linux container mode, with Docker Compose.
Docker builds the application using Java 21 and Node.js 22 inside its build stages.

## First start

Run these commands from the project root, alongside `compose.yaml`.
On a fresh clone, copy the example configuration and set your own database password:

```powershell
Copy-Item .env.example .env
```

Edit `POSTGRES_PASSWORD` in `.env` before starting. Keep an existing `.env` when
restarting the application. `.env` is excluded from Git; `.env.example` is shareable.

```powershell
docker compose config --quiet
docker compose up --build -d --wait
```

The first build downloads the base images and application dependencies.
Subsequent builds reuse cached layers and dependency downloads.

- Application: <http://localhost:3000>
- API through the same address: <http://localhost:3000/api/applications>
- Job discovery: the **Discover jobs** view, or `/api/jobs` through the same address.
- To use a different local port, change `APP_PORT` in `.env`.

The Docker PostgreSQL service uses its own `postgres_data` volume. Its first start
creates an empty database, separate from the native Windows PostgreSQL database.

## Services

| Service | Purpose | Internal port |
| --- | --- | --- |
| `frontend` | Nginx serves the built React application and forwards `/api/` requests | 80 |
| `backend` | Spring Boot REST API | 8081 |
| `database` | PostgreSQL 17 | 5432 |

Only the frontend is published, on `127.0.0.1`. Backend and database traffic stays
on the Compose network. Service names such as `backend` and `database` are their
network addresses inside Docker.

Compose waits for database readiness before starting the backend and for backend
readiness before starting the frontend. `up --wait` checks the service healthchecks.

## Routine commands

```powershell
docker compose ps
docker compose logs --tail=100 backend
docker compose down
docker compose up -d --wait
```

Regular `docker compose down` preserves the database volume, so records survive
stopping and recreating the containers.

After source changes, rebuild with:

```powershell
docker compose up --build -d --wait
```

## Tests

The backend image build packages the application with `-DskipTests`. Run the
controller tests separately in the backend directory before packaging:

```powershell
Set-Location backend
.\mvnw.cmd -Dtest=JobApplicationControllerTest test
Set-Location ..
```

Frontend API error handling tests use Node.js's built-in test runner:

```powershell
Set-Location frontend
npm.cmd test
Set-Location ..
```

See [API.md](API.md) for the shared 400/404 error response format and frontend behavior.
See [JOB_DISCOVERY.md](JOB_DISCOVERY.md) for the Himalayas and Arbeitnow integrations, location/workplace filters and tests.

## Files

- `compose.yaml`: services, network connections, readiness checks and database volume.
- `backend/Dockerfile`: Maven build stage and Java runtime stage.
- `frontend/Dockerfile`: Node.js build stage and Nginx runtime stage.
- `frontend/nginx.conf`: static files and the `/api/` reverse proxy.
- `.dockerignore` files: exclude local dependencies, build output and environment files.
