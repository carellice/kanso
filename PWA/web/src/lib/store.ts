import { useSyncExternalStore } from 'react'
import { api } from './api.ts'
import { emptyConfig, tagged, type KansoConfig, type Prefs } from './config.ts'

// Un solo store: la configurazione di Kanso dell'account, le app dei suoi telefoni e il codice di sync.
// Ogni modifica cambia subito lo stato e parte verso il server poco dopo, tutta intera come fa Kanso:
// i telefoni la scaricano quando tornano nel launcher.

export type PhoneApp = { pkg: string; label: string; category: string }

type Store = {
  user: string
  /** null finché nessun telefono ha inviato la configurazione e non si è scelto di partire da zero. */
  config: KansoConfig | null
  rev: number
  updatedAt: string | null
  apps: PhoneApp[]
  sync: string
  loaded: boolean
  loadError: string | null
  saving: boolean
  saveError: string | null
}

let store: Store = { user: '', config: null, rev: 0, updatedAt: null, apps: [], sync: '', loaded: false, loadError: null, saving: false, saveError: null }
const listeners = new Set<() => void>()

function set(patch: Partial<Store>) {
  store = { ...store, ...patch }
  listeners.forEach((l) => l())
}

export function useStore<T>(select: (s: Store) => T): T {
  return useSyncExternalStore(
    (l) => {
      listeners.add(l)
      return () => listeners.delete(l)
    },
    () => select(store),
  )
}

export const getStore = () => store

const cacheKey = (user: string) => `kanso.cache.${user.toLowerCase()}`

export function setUser(user: string) {
  let cached: Partial<Store> = {}
  try { cached = JSON.parse(localStorage.getItem(cacheKey(user)) ?? '{}') } catch { /* niente cache */ }
  set({ user, config: cached.config ?? null, rev: cached.rev ?? 0, updatedAt: cached.updatedAt ?? null, apps: cached.apps ?? [], sync: cached.sync ?? '', loaded: !!cached.config })
}

export function forgetUser() {
  try { localStorage.removeItem(cacheKey(store.user)) } catch { /* già via */ }
}

function cache() {
  const { config, rev, updatedAt, apps, sync } = store
  try { localStorage.setItem(cacheKey(store.user), JSON.stringify({ config, rev, updatedAt, apps, sync })) } catch { /* pieno */ }
}

type ConfigResponse = { rev: number; unchanged?: true; updatedAt: string | null; data: KansoConfig | null; apps: PhoneApp[]; sync: string }

let inFlight: Promise<void> | null = null

/** Rilegge dal server, se nel frattempo un telefono ha inviato una configurazione nuova. */
export function refresh(force = false): Promise<void> {
  // Una modifica in attesa di partire vince: non si sovrascrive con quella vecchia del server.
  if (pending || inFlight) return inFlight ?? Promise.resolve()
  inFlight = api<ConfigResponse>(`/api/config${force || !store.loaded ? '' : `?since=${store.rev}`}`)
    .then((r) => {
      if (r.unchanged || pending) return
      set({ config: r.data, rev: r.rev, updatedAt: r.updatedAt, apps: r.apps, sync: r.sync, loaded: true, loadError: null })
      cache()
    })
    .catch((e: Error) => set({ loadError: e.message }))
    .finally(() => { inFlight = null })
  return inFlight
}

// --- modifiche -------------------------------------------------------------------------------

let pending: ReturnType<typeof setTimeout> | null = null

/** Sostituisce tutta la configurazione (importa un file, parti da zero) e la invia subito. */
export function replaceConfig(config: KansoConfig) {
  set({ config })
  return save()
}

/** Cambia alcune preferenze di "kanso" e le invia dopo un attimo, tutte insieme. */
export function setPrefs(values: Record<string, boolean | number | string | string[] | null>) {
  const config = store.config ?? emptyConfig()
  const prefs: Prefs = { ...config.prefs.kanso }
  for (const [k, v] of Object.entries(values)) {
    if (v == null) delete prefs[k]
    else prefs[k] = tagged(k, v)
  }
  set({ config: { ...config, prefs: { ...config.prefs, kanso: prefs } } })
  if (pending) clearTimeout(pending)
  pending = setTimeout(() => void save(), 500)
}

export const setPref = (key: string, value: boolean | number | string | string[] | null) => setPrefs({ [key]: value })

async function save() {
  if (pending) clearTimeout(pending)
  pending = null
  if (!store.config) return
  set({ saving: true })
  try {
    const r = await api<{ rev: number; updatedAt: string }>('/api/config', { method: 'PUT', json: { data: store.config } })
    set({ rev: r.rev, updatedAt: r.updatedAt, saving: false, saveError: null })
    cache()
  } catch (e) {
    set({ saving: false, saveError: (e as Error).message })
  }
}

/** Uscendo dal pannello le modifiche ancora in attesa partono subito. */
export function flush() {
  if (pending) void save()
}

export async function resetSync() {
  const r = await api<{ sync: string }>('/api/sync/reset', { method: 'POST' })
  set({ sync: r.sync })
  cache()
}

const NO_PREFS: Prefs = {}
/** Le preferenze "kanso" della configurazione (vuote finché non c'è). */
export const usePrefs = () => useStore((s) => s.config?.prefs.kanso ?? NO_PREFS)
