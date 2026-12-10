import { createContext, useContext } from 'react'
import type { Style } from './config.ts'

// Theme.kt: inchiostro sumi, carta washi e un solo accento, nei cinque stili e nelle loro versioni chiare.
// I colori stanno in variabili CSS (--ink, --paper…) scritte da applyLook; i componenti che cambiano forma
// a seconda dello stile leggono useLook().

type Row = [number, number, number, number, number]
const ORDER: Style[] = ['KANSO', 'SKEUO', 'METRO', 'NOTHING', 'DUEFFE']

/** Prima la riga scura, poi quella chiara, nello stesso ordine di stili: come K.pick. */
const TOKENS: Record<string, [Row, Row]> = {
  Ink: [[0xFF0E0D0B, 0xFF1F150E, 0xFF000000, 0xFF000000, 0xFF050505], [0xFFF4EEE3, 0xFFE9D9BE, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFAF0]],
  Surface: [[0xFF171512, 0xFF3D2A1C, 0xFF1A1A1A, 0xFF111111, 0xFF11100D], [0xFFEBE3D4, 0xFFD8BC93, 0xFFF2F2F2, 0xFFF2F2F2, 0xFFF7EEDB]],
  SurfaceHigh: [[0xFF201D19, 0xFF4A3423, 0xFF262626, 0xFF1A1A1A, 0xFF1A1711], [0xFFE2D9C8, 0xFFCFB083, 0xFFE6E6E6, 0xFFE8E8E8, 0xFFF0E4CA]],
  SurfaceHigher: [[0xFF2A2621, 0xFF5A402B, 0xFF333333, 0xFF333333, 0xFF242016], [0xFFD6CCB8, 0xFFC2A070, 0xFFCCCCCC, 0xFFCCCCCC, 0xFFE6D6B4]],
  Paper: [[0xFFF1E9DA, 0xFFF6E9D0, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFAF0], [0xFF1C1915, 0xFF2B1D12, 0xFF000000, 0xFF000000, 0xFF1A1508]],
  Muted: [[0xFF9A9183, 0xFFC4AD8C, 0xFFA6A6A6, 0xFF999999, 0xFFB8AA8D], [0xFF6B6357, 0xFF6E5236, 0xFF595959, 0xFF666666, 0xFF6E6248]],
  Faint: [[0xFF5E574D, 0xFF907859, 0xFF6B6B6B, 0xFF666666, 0xFF6E6553], [0xFFA39A8C, 0xFF9C8262, 0xFF999999, 0xFF999999, 0xFFA89A7A]],
  Line: [[0x1FF1E9DA, 0x2EF6E9D0, 0x26FFFFFF, 0xFF222222, 0x29FFDC80], [0x1F1C1915, 0x2E2B1D12, 0x26000000, 0xFFE0E0E0, 0x29A07800]],
  Shu: [[0xFFD9623B, 0xFFE2AE52, 0xFF1BA1E2, 0xFFD71921, 0xFFFFD84D], [0xFFC4502A, 0xFFA8741F, 0xFF1BA1E2, 0xFFD71921, 0xFFB98500]],
  Matcha: [[0xFFA9B78F, 0xFF9FC27A, 0xFF8CBF26, 0xFF4A9E5C, 0xFFA8F0B0], [0xFF6E8250, 0xFF5E8A3A, 0xFF60A917, 0xFF3A8A4C, 0xFF3E9A4E]],
}

/** ARGB intero di Compose in rgba() CSS. */
export function argb(c: number, alpha?: number) {
  const a = alpha ?? ((c >>> 24) & 0xff) / 255
  return `rgba(${(c >>> 16) & 0xff}, ${(c >>> 8) & 0xff}, ${c & 0xff}, ${+a.toFixed(3)})`
}

export type Look = {
  style: Style
  light: boolean
  skeuo: boolean
  metro: boolean
  nothing: boolean
  dueffe: boolean
  /** I colori come interi ARGB, per mescolarli come lerp() di Compose. */
  c: Record<keyof typeof TOKENS | 'Alert', number>
}

export function look(style: Style, light: boolean): Look {
  const i = ORDER.indexOf(style)
  const c = Object.fromEntries(Object.entries(TOKENS).map(([k, rows]) => [k, rows[light ? 1 : 0][i]])) as Look['c']
  // Errori: l'accento, tranne in Dueffe dove l'oro non può dire "sbagliato".
  c.Alert = style === 'DUEFFE' ? (light ? 0xFFC0392B : 0xFFFF9B85) : c.Shu
  return { style, light, skeuo: style === 'SKEUO', metro: style === 'METRO', nothing: style === 'NOTHING', dueffe: style === 'DUEFFE', c }
}

/** lerp() di Compose tra due colori ARGB. */
export function lerp(a: number, b: number, t: number) {
  const ch = (s: number) => [(a >>> s) & 0xff, (b >>> s) & 0xff]
  const mix = (s: number) => { const [x, y] = ch(s); return Math.round(x + (y - x) * t) }
  return ((mix(24) << 24) | (mix(16) << 16) | (mix(8) << 8) | mix(0)) >>> 0
}

/** Dueffe: token senza equivalente negli altri stili. */
export const DF = { PrimaryStrong: 0xFFFFB800, OnPrimary: 0xFF161006, lineStrong: (light: boolean) => (light ? 0x57B98500 : 0x57FFD84D) }

export function applyLook(l: Look) {
  const root = document.documentElement
  for (const [k, v] of Object.entries(l.c)) root.style.setProperty(`--${k}`, argb(v))
  root.dataset.style = l.style.toLowerCase()
  root.dataset.light = String(l.light)
  root.style.colorScheme = l.light ? 'light' : 'dark'
  document.querySelectorAll('meta[name="theme-color"]').forEach((m) => m.setAttribute('content', argb(l.c.Ink)))
}

export const LookContext = createContext<Look>(look('KANSO', false))
export const useLook = () => useContext(LookContext)

// --- Motion di Theme.kt ----------------------------------------------------------------------

type Bezier = [number, number, number, number]
export type Spring = { type: 'spring'; stiffness: number; damping: number; mass: number }
export type Tween = { type: 'tween'; duration: number; ease: Bezier | 'linear'; delay?: number }

export const spring = (dampingRatio: number, stiffness: number): Spring =>
  ({ type: 'spring', stiffness, damping: 2 * dampingRatio * Math.sqrt(stiffness), mass: 1 })
export const tween = (ms: number, ease: Bezier | 'linear' = [0.4, 0, 0.2, 1], delayMs = 0): Tween =>
  ({ type: 'tween', duration: ms / 1000, ease, delay: delayMs / 1000 })

export const Calm: Bezier = [0.22, 0.8, 0.2, 1]
export const Reveal: Bezier = [0.22, 0.78, 0.16, 1]
/** Nothing: niente molle né rimbalzi, solo un ease-out breve e meccanico. */
const Click: Bezier = [0.25, 0.1, 0.25, 1]

export const soft = (l: Look): Spring | Tween => (l.nothing ? tween(300, Click) : spring(0.82, 200))
/** Dueffe: la molla che rimbalza al rilascio (smorzamento 0,42, rigidità 380). */
export const press = (l: Look): Spring | Tween => (l.nothing ? tween(150, Click) : l.dueffe ? spring(0.42, 380) : spring(0.6, 400))

/** Testi come li trasforma ogni stile: Metro minuscolo, Nothing maiuscolo. */
export const caseOf = (l: Look, text: string) => (l.metro ? text.toLowerCase() : l.nothing ? text.toUpperCase() : text)
