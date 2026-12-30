import assert from 'node:assert/strict'
import { test } from 'node:test'
import { isTheme, readTheme, saveTheme, THEME_STORAGE_KEY } from '../src/theme.ts'

test('starts with Dark when there is no saved preference', () => {
  assert.equal(readTheme(), 'dark')
  assert.equal(readTheme({ getItem: () => null }), 'dark')
})

test('restores each of the four supported themes', () => {
  for (const theme of ['dark', 'light', 'warm', 'aero']) {
    assert.equal(readTheme({ getItem: () => theme }), theme)
  }
})

test('ignores invalid or obsolete saved values', () => {
  for (const value of ['Dark', 'system', '', 'null', '{"theme":"light"}']) {
    assert.equal(readTheme({ getItem: () => value }), 'dark')
  }
  assert.equal(isTheme(null), false)
  assert.equal(isTheme(undefined), false)
})

test('uses Dark when browser storage cannot be read', () => {
  assert.equal(readTheme({ getItem: () => { throw new Error('Storage blocked') } }), 'dark')
})

test('persists the selected theme without touching unrelated stored data', () => {
  const data = new Map([['unrelated-preference', 'keep']])
  const storage = { getItem: (key) => data.get(key) ?? null, setItem: (key, value) => data.set(key, value) }
  saveTheme('aero', storage)
  assert.equal(data.get(THEME_STORAGE_KEY), 'aero')
  assert.equal(readTheme(storage), 'aero')
  assert.equal(data.get('unrelated-preference'), 'keep')
})

test('switching appearance does not fail when browser storage cannot be written', () => {
  assert.doesNotThrow(() => saveTheme('warm', { setItem: () => { throw new Error('Storage blocked') } }))
})
