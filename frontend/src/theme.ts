export const THEME_STORAGE_KEY = 'job-tracker-theme'

export const themes = [
  { id: 'dark', name: 'Dark', detail: 'Charcoal', chrome: '#101115' },
  { id: 'light', name: 'Light', detail: 'Daylight', chrome: '#f4f5f7' },
  { id: 'warm', name: 'Warm', detail: 'Amber', chrome: '#1c1713' },
  { id: 'aero', name: 'Aero', detail: 'Glass', chrome: '#b4e0ec' },
] as const

export type ThemeId = typeof themes[number]['id']
type ThemeStorage = Pick<Storage, 'getItem' | 'setItem'>

export function isTheme(value: unknown): value is ThemeId {
  return themes.some((theme) => theme.id === value)
}

export function readTheme(storage?: Pick<ThemeStorage, 'getItem'>): ThemeId {
  try {
    const saved = storage?.getItem(THEME_STORAGE_KEY)
    return isTheme(saved) ? saved : 'dark'
  } catch {
    return 'dark'
  }
}

export function saveTheme(theme: ThemeId, storage?: Pick<ThemeStorage, 'setItem'>): void {
  try {
    storage?.setItem(THEME_STORAGE_KEY, theme)
  } catch {
    // The selected appearance still works when browser storage is unavailable.
  }
}

export function applyTheme(theme: ThemeId): void {
  document.documentElement.dataset.theme = theme
  const chrome = themes.find((item) => item.id === theme)!.chrome
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', chrome)
}

export function initializeTheme(): ThemeId {
  let selected: ThemeId = 'dark'
  try { selected = readTheme(window.localStorage) } catch { /* Storage itself may be blocked. */ }
  applyTheme(selected)
  return selected
}
