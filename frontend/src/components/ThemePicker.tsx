import { themes } from '../theme'
import type { ThemeId } from '../theme'

type ThemePickerProps = { value: ThemeId; onChange: (value: ThemeId) => void }

function ThemeIcon({ theme }: { theme: ThemeId }) {
  return (
    <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {theme === 'dark' && <path d="M20.5 13a8.8 8.8 0 0 1-9.5-9.5A8.8 8.8 0 1 0 20.5 13Z" />}
      {theme === 'light' && <><circle cx="12" cy="12" r="4" /><path d="M12 2v2m0 16v2M2 12h2m16 0h2M4.9 4.9l1.4 1.4m11.4 11.4 1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" /></>}
      {theme === 'warm' && <><path d="M8 16c0-2-3-3.5-3-7a7 7 0 0 1 14 0c0 3.5-3 5-3 7M8 17h8m-7 3h6m-5 2h4M10 9l2 3 2-3m-2 3v4" /></>}
      {theme === 'aero' && <><path d="M12 2s-7 7.1-7 12a7 7 0 1 0 14 0c0-4.9-7-12-7-12Z" /><path d="M8.5 14.5a3.5 3.5 0 0 0 3.5 3.5" /></>}
    </svg>
  )
}

export default function ThemePicker({ value, onChange }: ThemePickerProps) {
  return (
    <fieldset className="theme-picker">
      <legend className="mb-2 text-xs font-medium tracking-wide text-muted">Appearance</legend>
      <div className="theme-options">
        {themes.map((theme) => (
          <label key={theme.id} className="theme-choice" data-selected={value === theme.id}>
            <input type="radio" name="appearance" value={theme.id} checked={value === theme.id}
              onChange={() => onChange(theme.id)} aria-label={theme.name + ' theme'} />
            <span className={'theme-choice-icon theme-swatch-' + theme.id}><ThemeIcon theme={theme.id} /></span>
            <span className="theme-choice-name">{theme.name}</span>
            <span className="theme-choice-detail">{theme.detail}</span>
          </label>
        ))}
      </div>
    </fieldset>
  )
}
