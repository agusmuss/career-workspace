# Appearance

Use the **Appearance** picker in the header to change the whole application.

| Theme | Appearance |
| --- | --- |
| Dark | Default. Charcoal surfaces and soft periwinkle accents. |
| Light | Pale neutral background, white cards and dark text. |
| Warm | Warm charcoal, cream text and amber accents; blue accents are replaced throughout the UI. |
| Aero | Frutiger Aero inspired sky and green landscape, frosted panels and glossy controls. |

The preference is stored in the browser under `job-tracker-theme`, restored on
reload and synchronized across tabs on the same origin. If storage is unavailable,
the picker still works for the current page. Dark is the default for first visits.
Preferences on the development and Docker addresses are separate browser settings.

All palettes cover discovery results, search controls, application statistics,
tables, forms, success/error messages and keyboard focus. Status names remain
visible alongside their colors. Aero's background is static CSS artwork, with
high-opacity surfaces; blur adds the frosted effect in supporting browsers.
Reduced-motion preferences disable decorative transitions.

`frontend/src/index.css` defines the shared color tokens and four palettes.
Components use semantic Tailwind colors (`text-muted`, `bg-surface`, `border-edge`,
etc.) rather than fixed dark colors. `theme.ts` validates and saves preferences;
`ThemePicker.tsx` uses native radio controls with keyboard support.

## Verify

```powershell
Set-Location frontend
npm.cmd test
npm.cmd run build
npm.cmd run lint
```

For frontend development against an already running Docker backend:

```powershell
$env:API_PROXY_TARGET = 'http://127.0.0.1:3000'
npm.cmd run dev
```

Without this optional variable, Vite proxies API requests to the usual native
backend on port 8081. Docker uses the existing Nginx configuration.

Rebuild the Docker application from the project root after source changes:

```powershell
docker compose up --build --force-recreate -d --wait
```
