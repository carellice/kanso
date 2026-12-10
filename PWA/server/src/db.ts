import { AsyncLocalStorage } from 'node:async_hooks'
import { DatabaseSync } from 'node:sqlite'
import { mkdirSync } from 'node:fs'
import { join } from 'node:path'

// Dati di un account: la sua configurazione di Kanso e le app viste sui suoi telefoni. Ogni account ha
// il suo file SQLite in data/users/<id>/, scelto per richiesta con withUser(): le funzioni qui sotto non
// prendono mai un id utente, leggono e scrivono "l'account corrente".

export const dataDir = process.env.DATA_DIR ?? join(process.cwd(), 'data')
mkdirSync(dataDir, { recursive: true })

// config: una sola riga, la configurazione com'è nel backup di Kanso (Backup.snapshot), con la revisione
// che i telefoni confrontano. apps: le app installate sui telefoni dell'account, per scegliere per nome.
const schema = `
CREATE TABLE IF NOT EXISTS config (
  id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1), rev INTEGER NOT NULL, updatedAt TEXT NOT NULL, data TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS apps (pkg TEXT PRIMARY KEY NOT NULL, label TEXT NOT NULL, category TEXT NOT NULL, seenAt INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL);
`

// --- account: ognuno ha il suo database, scelto per richiesta ---------------------------------

type UserData = { id: number; db: DatabaseSync }

const opened = new Map<number, UserData>()
const current = new AsyncLocalStorage<UserData>()

export const userDir = (userId: number) => join(dataDir, 'users', String(userId))

function open(userId: number): UserData {
  const known = opened.get(userId)
  if (known) return known
  const dir = userDir(userId)
  mkdirSync(dir, { recursive: true })
  const db = new DatabaseSync(join(dir, 'kanso.db'))
  db.exec('PRAGMA journal_mode = WAL;')
  db.exec(schema)
  const data = { id: userId, db }
  opened.set(userId, data)
  return data
}

/** Esegue [work] sui dati di [userId]: ogni funzione di questo modulo legge e scrive lì. */
export function withUser<T>(userId: number, work: () => T): T {
  return current.run(open(userId), work)
}

export function closeUser(userId: number) {
  opened.get(userId)?.db.close()
  opened.delete(userId)
}

function db(): DatabaseSync {
  const data = current.getStore()
  if (!data) throw new Error('Nessun account attivo')
  return data.db
}

// --- configurazione ----------------------------------------------------------------------------

/** Quello che l'API di sync di Kanso ha sempre restituito: rev 0 e data null finché nessuno ha inviato nulla. */
export type Config = { rev: number; updatedAt: string | null; data: Record<string, unknown> | null }

export function getConfig(): Config {
  const row = db().prepare('SELECT rev, updatedAt, data FROM config WHERE id = 1').get() as
    { rev: number; updatedAt: string; data: string } | undefined
  return row ? { rev: Number(row.rev), updatedAt: row.updatedAt, data: JSON.parse(row.data) } : { rev: 0, updatedAt: null, data: null }
}

/** Salva la configurazione e ne alza la revisione: i telefoni la scaricano quando tornano nel launcher. */
export function putConfig(data: Record<string, unknown>): { rev: number; updatedAt: string } {
  const rev = getConfig().rev + 1
  const updatedAt = new Date().toISOString()
  db().prepare('INSERT INTO config (id, rev, updatedAt, data) VALUES (1, ?, ?, ?) ON CONFLICT(id) DO UPDATE SET rev = excluded.rev, updatedAt = excluded.updatedAt, data = excluded.data')
    .run(rev, updatedAt, JSON.stringify(data))
  return { rev, updatedAt }
}

// --- app dei telefoni --------------------------------------------------------------------------

/** [category]: il nome della categoria come lo mostra Kanso (Social, Lavoro…). */
export type App = { pkg: string; label: string; category: string }

/**
 * Le app che un telefono ha appena inviato si uniscono a quelle degli altri telefoni dell'account.
 * shortcut: un'app disinstallata resta in elenco per 90 giorni dall'ultima volta che un telefono l'ha vista;
 * se servisse esattezza, tenere l'elenco per telefono.
 */
export function mergeApps(list: unknown) {
  if (!Array.isArray(list)) return
  const now = Date.now()
  const d = db()
  const put = d.prepare('INSERT INTO apps (pkg, label, category, seenAt) VALUES (?, ?, ?, ?) ON CONFLICT(pkg) DO UPDATE SET label = excluded.label, category = excluded.category, seenAt = excluded.seenAt')
  d.exec('BEGIN')
  try {
    for (const a of list.slice(0, 2000)) {
      const pkg = typeof a?.pkg === 'string' ? a.pkg.slice(0, 200) : ''
      const label = typeof a?.label === 'string' ? a.label.slice(0, 200) : ''
      const category = typeof a?.category === 'string' ? a.category.slice(0, 60) : ''
      if (/^[\w.]+$/.test(pkg) && label) put.run(pkg, label, category, now)
    }
    d.prepare('DELETE FROM apps WHERE seenAt < ?').run(now - 90 * 24 * 3600 * 1000)
    d.exec('COMMIT')
  } catch (e) {
    d.exec('ROLLBACK')
    throw e
  }
}

export function apps(): App[] {
  return db().prepare('SELECT pkg, label, category FROM apps ORDER BY label COLLATE NOCASE').all() as App[]
}
