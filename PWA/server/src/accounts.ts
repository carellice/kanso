import { DatabaseSync } from 'node:sqlite'
import { rmSync } from 'node:fs'
import { randomBytes, scryptSync, timingSafeEqual } from 'node:crypto'
import { join } from 'node:path'
import { closeUser, dataDir, userDir } from './db.ts'

// Account di famiglia: ognuno ha la sua configurazione di Kanso, con nome utente e password (niente email:
// il server sta in casa). Ogni account ha anche un codice di sync: il link che si incolla in Kanso.

const db = new DatabaseSync(join(dataDir, 'accounts.db'))
db.exec('PRAGMA journal_mode = WAL;')
db.exec(`
CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, username TEXT NOT NULL UNIQUE COLLATE NOCASE,
  hash TEXT NOT NULL, createdAt INTEGER NOT NULL, syncToken TEXT NOT NULL UNIQUE);
CREATE TABLE IF NOT EXISTS sessions (token TEXT PRIMARY KEY NOT NULL, userId INTEGER NOT NULL, createdAt INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS index_sessions_userId ON sessions (userId);
CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL);
`)

export class AccountError extends Error {}

export type User = { id: number; username: string }

// --- server wide settings (the Web Push keys) -------------------------------------------------

export function getServerMeta(key: string): string | null {
  const row = db.prepare('SELECT value FROM meta WHERE key = ?').get(key) as { value: string } | undefined
  return row?.value ?? null
}

export function setServerMeta(key: string, value: string) {
  db.prepare('INSERT INTO meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value').run(key, value)
}

// --- passwords --------------------------------------------------------------------------------

function hashPassword(password: string): string {
  const salt = randomBytes(16)
  return `scrypt$${salt.toString('hex')}$${scryptSync(password, salt, 64).toString('hex')}`
}

function passwordMatches(password: string, stored: string): boolean {
  const [, salt, hash] = stored.split('$')
  if (!salt || !hash) return false
  const expected = Buffer.from(hash, 'hex')
  const actual = scryptSync(password, Buffer.from(salt, 'hex'), expected.length)
  return timingSafeEqual(expected, actual)
}

function checkPassword(password: string) {
  if (password.length < 6) throw new AccountError('La password deve avere almeno 6 caratteri.')
  if (password.length > 200) throw new AccountError('Password troppo lunga.')
}

// --- accounts ---------------------------------------------------------------------------------

const userRow = (id: number) =>
  db.prepare('SELECT id, username, hash FROM users WHERE id = ?').get(id) as { id: number; username: string; hash: string } | undefined

export function userIds(): number[] {
  return (db.prepare('SELECT id FROM users ORDER BY id').all() as { id: number }[]).map((r) => Number(r.id))
}

export function register(rawUsername: string, password: string, invite: string): User {
  const code = process.env.INVITE_CODE ?? ''
  // Senza codice impostato all'installazione chiunque raggiunga il server può registrarsi.
  if (code && !sameText(invite.trim(), code)) throw new AccountError("Codice d'invito sbagliato: chiedilo a chi ha installato il server.")
  const username = rawUsername.trim()
  if (!/^[\p{L}\p{N}._-]{3,24}$/u.test(username)) {
    throw new AccountError('Il nome utente deve avere da 3 a 24 caratteri: lettere, numeri, punto, trattino o trattino basso.')
  }
  checkPassword(password)
  if (db.prepare('SELECT 1 FROM users WHERE username = ?').get(username)) throw new AccountError('Nome utente già usato, scegline un altro.')
  const id = Number(db.prepare('INSERT INTO users (username, hash, createdAt, syncToken) VALUES (?, ?, ?, ?)')
    .run(username, hashPassword(password), Date.now(), newToken()).lastInsertRowid)
  return { id, username }
}

export function login(username: string, password: string): User | null {
  const row = db.prepare('SELECT id, username, hash FROM users WHERE username = ?').get(username.trim()) as
    { id: number; username: string; hash: string } | undefined
  if (!row || !passwordMatches(password, row.hash)) return null
  return { id: Number(row.id), username: row.username }
}

export function changePassword(userId: number, current: string, password: string) {
  const row = userRow(userId)
  if (!row || !passwordMatches(current, row.hash)) throw new AccountError('La password attuale non è corretta.')
  checkPassword(password)
  db.prepare('UPDATE users SET hash = ? WHERE id = ?').run(hashPassword(password), userId)
}

/** Toglie l'account con la sua configurazione. */
export function deleteAccount(userId: number, password: string) {
  const row = userRow(userId)
  if (!row || !passwordMatches(password, row.hash)) throw new AccountError('La password non è corretta.')
  db.prepare('DELETE FROM sessions WHERE userId = ?').run(userId)
  db.prepare('DELETE FROM users WHERE id = ?').run(userId)
  closeUser(userId)
  rmSync(userDir(userId), { recursive: true, force: true })
}

// --- sessions ---------------------------------------------------------------------------------

export function startSession(userId: number): string {
  const token = randomBytes(32).toString('hex')
  db.prepare('INSERT INTO sessions (token, userId, createdAt) VALUES (?, ?, ?)').run(token, userId, Date.now())
  return token
}

export function sessionUser(token: string | undefined): User | null {
  if (!token) return null
  const row = db.prepare('SELECT u.id, u.username FROM sessions s JOIN users u ON u.id = s.userId WHERE s.token = ?').get(token) as
    { id: number; username: string } | undefined
  return row ? { id: Number(row.id), username: row.username } : null
}

export function endSession(token: string) {
  db.prepare('DELETE FROM sessions WHERE token = ?').run(token)
}

// --- codice di sync: il link che Kanso usa sul telefono, senza password -----------------------

const newToken = () => randomBytes(16).toString('hex')

function sameText(a: string, b: string) {
  const x = Buffer.from(a)
  const y = Buffer.from(b)
  return x.length === y.length && timingSafeEqual(x, y)
}

export function syncToken(userId: number): string {
  return (db.prepare('SELECT syncToken FROM users WHERE id = ?').get(userId) as { syncToken: string }).syncToken
}

/** Un codice nuovo: i telefoni collegati col vecchio link smettono di sincronizzarsi. */
export function resetSyncToken(userId: number): string {
  const token = newToken()
  db.prepare('UPDATE users SET syncToken = ? WHERE id = ?').run(token, userId)
  return token
}

export function userBySyncToken(token: string): User | null {
  if (!/^[0-9a-f]{32}$/.test(token)) return null
  const row = db.prepare('SELECT id, username FROM users WHERE syncToken = ?').get(token) as { id: number; username: string } | undefined
  return row ? { id: Number(row.id), username: row.username } : null
}
