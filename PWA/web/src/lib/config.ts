// La configurazione di Kanso com'è nel backup (Backup.snapshot): le SharedPreferences "kanso" e "kanso_calc"
// come [tipo, valore] e alcuni file. Il telefono la rilegge con Backup.restore, che usa il tipo per scegliere
// putBoolean/putString/...: ogni chiave va riscritta col tipo con cui Prefs.kt la legge, o Kanso si chiude.

export type Tagged = ['b', boolean] | ['i', number] | ['l', number] | ['f', number] | ['s', string[]] | ['t', string]

export type KansoConfig = {
  app: 'kanso'
  version: number
  prefs: Record<string, Record<string, Tagged>>
  files: Record<string, string>
  [key: string]: unknown
}

/** Una configurazione vuota: il telefono che la riceve parte dalle impostazioni predefinite di Kanso. */
export const emptyConfig = (): KansoConfig => ({ app: 'kanso', version: 1, prefs: { kanso: {}, kanso_calc: {} }, files: {} })

/** Il tipo di ogni chiave scritta dal pannello, come in Prefs.kt (putBoolean "b", putString "t", putInt "i", putLong "l"). */
const TYPES: Record<string, Tagged[0]> = {
  monochrome: 'b', showClock: 'b', showTorch: 'b', showRinger: 'b', showRotation: 'b', showMoney: 'b',
  showTeam: 'b', teamInDay: 'b', showWeather: 'b', weatherAuto: 'b', showDueffeHome: 'b',
  showBirthdays: 'b', smartAgenda: 'b', showTodayEvents: 'b', quickReplies: 'b', aiRepliesOnly: 'b', landscape: 'b',
  doubleTapLock: 'b', appLock: 'b', appLockBiometric: 'b', onboarded: 'b',
  hiddenApps: 's', tiles: 't', quickApps: 't', quickLinks: 't', teamId: 't', teamName: 't', teamBadge: 't', weatherPlace: 't', weatherLat: 't', weatherLon: 't',
  replyPhrases: 't', agendaView: 't', slotApps: 't', style: 't', theme: 't', lockedApps: 't', cfAccount: 't', cfToken: 't',
  workTiles: 't', workMode: 't', shifts: 't', pinSalt: 't', pinHash: 't',
  workDays: 'i', workStart: 'i', workEnd: 'i',
  pauseFrom: 'l', pauseTo: 'l', holidayFrom: 'l', holidayTo: 'l',
}

export type Prefs = Record<string, Tagged>

export const raw = (p: Prefs, key: string): unknown => p[key]?.[1]
export const bool = (p: Prefs, key: string, def: boolean) => (typeof raw(p, key) === 'boolean' ? (raw(p, key) as boolean) : def)
export const str = (p: Prefs, key: string, def = '') => (typeof raw(p, key) === 'string' ? (raw(p, key) as string) : def)
export const num = (p: Prefs, key: string, def: number) => (typeof raw(p, key) === 'number' ? (raw(p, key) as number) : def)
export function hiddenApps(p: Prefs): string[] {
  const hidden = p.hiddenApps
  return hidden?.[0] === 's' && Array.isArray(hidden[1]) ? hidden[1] : []
}

/** Liste salvate come testo separato da virgole (tiles, quickApps, lockedApps, workTiles). */
export const list = (p: Prefs, key: string) => str(p, key).split(',').filter((s) => s.trim() !== '')

/** I link dei pulsanti rapidi (siti e PWA), come QuickLink in Prefs.kt: JSON [{name, url}]. */
export type QuickLink = { name: string; url: string }
export function quickLinks(p: Prefs): QuickLink[] {
  try {
    const a = JSON.parse(str(p, 'quickLinks', '[]'))
    return Array.isArray(a) ? a.filter((l) => typeof l?.name === 'string' && typeof l?.url === 'string') : []
  } catch { return [] }
}

/** L'indirizzo completo, con https:// se manca lo schema; null se non sembra un indirizzo (come linkUrl in Settings.kt). */
export function linkUrl(text: string): string | null {
  const t = text.trim()
  if (!t || /\s/.test(t)) return null
  const full = /^[a-zA-Z][a-zA-Z0-9+.-]*:\/\//.test(t) ? t : `https://${t}`
  try { return new URL(full).hostname ? full : null } catch { return null }
}

/** Il valore con il tipo che Kanso si aspetta per [key]. */
export function tagged(key: string, value: boolean | number | string | string[]): Tagged {
  const type = TYPES[key]
  if (!type) throw new Error(`Chiave sconosciuta: ${key}`)
  if (type === 's') {
    if (!Array.isArray(value)) throw new Error('Elenco app non valido')
    return ['s', [...new Set(value)].sort()]
  }
  if (type === 'b') return ['b', Boolean(value)]
  if (type === 'i' || type === 'l') return [type, Math.trunc(Number(value))]
  return ['t', String(value)]
}

// --- valori di Prefs.kt ----------------------------------------------------------------------

export type Style = 'KANSO' | 'SKEUO' | 'METRO' | 'NOTHING' | 'DUEFFE'
export const STYLES: Style[] = ['KANSO', 'SKEUO', 'METRO', 'NOTHING', 'DUEFFE']
export type ThemeMode = 'SYSTEM' | 'LIGHT' | 'DARK'
export const THEMES: ThemeMode[] = ['SYSTEM', 'LIGHT', 'DARK']

/** Prima c'era solo l'interruttore "skeuo": chi lo aveva acceso resta sullo skeuomorfismo. */
export function styleOf(p: Prefs): Style {
  const s = str(p, 'style') as Style
  return STYLES.includes(s) ? s : bool(p, 'skeuo', false) ? 'SKEUO' : 'KANSO'
}

/** Di default scuro, com'era prima che si potesse scegliere. */
export const themeOf = (p: Prefs): ThemeMode => (THEMES.includes(str(p, 'theme') as ThemeMode) ? (str(p, 'theme') as ThemeMode) : 'DARK')

export const DEFAULT_PHRASES = ['Ok', 'Arrivo', 'Ora non posso, ti scrivo dopo', 'Ti richiamo più tardi', 'Grazie!']

export const replyPhrases = (p: Prefs) =>
  p.replyPhrases ? str(p, 'replyPhrases').split('\n').filter((s) => s.trim() !== '') : DEFAULT_PHRASES

/** Slot della Home (Classic.kt), nell'ordine della griglia. */
export const SLOTS = [
  ['phone', 'Telefono'], ['messages', 'Messaggi'], ['camera', 'Fotocamera'], ['gallery', 'Galleria'], ['maps', 'Navigatore'],
  ['music', 'Musica'], ['browser', 'Browser'], ['mail', 'Mail'], ['notes', 'Note'], ['calculator', 'Calcolatrice'],
  ['calendar', 'Calendario'], ['alarm', 'Sveglia'],
] as const
export type SlotKey = (typeof SLOTS)[number][0]

/** Le app di Kanso che fanno da predefinite nel loro slot (Builtin.kt). */
export const BUILTINS: { id: string; slot: SlotKey; title: string }[] = [
  { id: 'kanso:notes', slot: 'notes', title: 'Note di Kanso' },
  { id: 'kanso:calculator', slot: 'calculator', title: 'Calcolatrice di Kanso' },
]

/** "phone=a|b;mail=c": le app scelte a mano per gli slot; gli slot assenti usano le predefinite del telefono. */
export function slotApps(p: Prefs): Partial<Record<SlotKey, string[]>> {
  const out: Partial<Record<SlotKey, string[]>> = {}
  for (const e of str(p, 'slotApps').split(';')) {
    const parts = e.split('=')
    if (parts.length !== 2 || !SLOTS.some(([k]) => k === parts[0])) continue
    out[parts[0] as SlotKey] = parts[1].split('|').filter((s) => s.trim() !== '')
  }
  return out
}

export const encodeSlotApps = (m: Partial<Record<SlotKey, string[]>>) =>
  Object.entries(m).map(([k, v]) => `${k}=${(v ?? []).join('|')}`).join(';')

/** Un turno in minuti dalla mezzanotte; se la fine non supera l'inizio finisce il giorno dopo. */
export type Shift = { start: number; end: number }
export type WorkMode = 'NONE' | 'FIXED' | 'SHIFTS'
export const WORK_MODES: [WorkMode, string][] = [['NONE', 'Nessuno'], ['FIXED', 'Orario fisso'], ['SHIFTS', 'Turni']]

export const hhmm = (m: number) => `${String(Math.floor(m / 60) % 24).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`
export const shiftText = (s: Shift) => `${hhmm(s.start)}–${hhmm(s.end)}`

/** "epochDay=start-end,...". */
export function shifts(p: Prefs): Map<number, Shift> {
  const out = new Map<number, Shift>()
  for (const e of str(p, 'shifts').split(',')) {
    const parts = e.split(/[=-]/).map(Number)
    if (parts.length === 3 && parts.every(Number.isFinite)) out.set(parts[0], { start: parts[1], end: parts[2] })
  }
  return out
}

/** Si tengono solo i turni da una settimana fa in avanti, come Prefs.saveShift. */
export function encodeShifts(m: Map<number, Shift>) {
  const oldest = todayEpochDay() - 7
  return [...m].filter(([d]) => d >= oldest).map(([d, s]) => `${d}=${s.start}-${s.end}`).join(',')
}

/** LocalDate.now().toEpochDay(): il giorno locale, senza fusi. */
export function todayEpochDay(date = new Date()) {
  return Math.floor(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()) / 86400000)
}

export const epochDate = (day: number) => {
  const d = new Date(day * 86400000)
  return new Date(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate())
}
