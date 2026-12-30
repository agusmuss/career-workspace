# Career Workspace frontend

React, TypeScript, Vite and Tailwind CSS client for Career Workspace.

See the [project README](../README.md) for features, architecture and Docker setup.
The [theme notes](../THEMES.md) and [job-discovery documentation](../JOB_DISCOVERY.md)
describe the main UI behaviour.

```powershell
npm.cmd ci
npm.cmd run dev
```

The development server forwards `/api` requests to `http://127.0.0.1:8081` by default.
The native Spring Boot backend must be running there. Set `API_PROXY_TARGET` before
starting Vite to use a different backend, including the Docker app at
`http://127.0.0.1:3000`.

```powershell
npm.cmd test
npm.cmd run build
npm.cmd run lint
```
