import { createServer as createHttp, type IncomingMessage, type ServerResponse } from 'node:http'
import { createServer as createHttps } from 'node:https'
import { createReadStream, existsSync, readFileSync, statSync } from 'node:fs'
import { createHash, randomBytes } from 'node:crypto'
import { extname, join, normalize } from 'node:path'
import * as data from './db.ts'
import * as accounts from './accounts.ts'

const PORT = Number(process.env.PORT ?? 8080)
const HTTPS_PORT = Number(process.env.HTTPS_PORT ?? 8443)
const publicDir = process.env.PUBLIC_DIR ?? join(import.meta.dirname, '..', 'public')
const certDir = join(data.dataDir, 'certs')
// The version the updater compares with GitHub: bump it in package.json to release.
const VERSION = JSON.parse(readFileSync(join(import.meta.dirname, '..', 'package.json'), 'utf8')).version as string

// Node runs this file with type stripping: no enums, namespaces or parameter properties.
class HttpError extends Error {
  status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

// --- helpers ---------------------------------------------------------------------------------

function json(res: ServerResponse, status: number, body: unknown) {
  const text = JSON.stringify(body)
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' })
  res.end(text)
}

async function readBody(req: IncomingMessage, limit = 5 * 1024 * 1024): Promise<Buffer> {
  const chunks: Buffer[] = []
  let size = 0
  for await (const chunk of req) {
    size += (chunk as Buffer).length
    if (size > limit) throw new HttpError(413, 'File troppo grande')
    chunks.push(chunk as Buffer)
  }
  return Buffer.concat(chunks)
}

async function readJson<T>(req: IncomingMessage): Promise<T> {
  const body = await readBody(req)
  try {
    return JSON.parse(body.toString('utf8')) as T
  } catch {
    throw new HttpError(400, 'Richiesta non valida')
  }
}

function cookies(req: IncomingMessage): Record<string, string> {
  const out: Record<string, string> = {}
  for (const part of (req.headers.cookie ?? '').split(';')) {
    const [k, ...v] = part.trim().split('=')
    if (k) out[k] = decodeURIComponent(v.join('='))
  }
  return out
}

const secure = (req: IncomingMessage) =>
  (req.socket as { encrypted?: boolean }).encrypted === true || req.headers['x-forwarded-proto'] === 'https'

// --- auth: one account per person, each with its own data -----------------------------------

const SESSION = 'kanso_session'

const sessionUser = (req: IncomingMessage) => accounts.sessionUser(cookies(req)[SESSION])

function startSession(req: IncomingMessage, res: ServerResponse, userId: number) {
  const token = accounts.startSession(userId)
  const flags = `Path=/; HttpOnly; SameSite=Lax; Max-Age=${60 * 60 * 24 * 400}${secure(req) ? '; Secure' : ''}`
  res.setHeader('Set-Cookie', `${SESSION}=${token}; ${flags}`)
}

function clearSession(res: ServerResponse) {
  res.setHeader('Set-Cookie', `${SESSION}=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0`)
}

/** Account mistakes (name taken, short password...) reach the user as they are. */
function accountCall(work: () => void) {
  try {
    work()
  } catch (e) {
    if (e instanceof accounts.AccountError) throw new HttpError(400, e.message)
    throw e
  }
}

// --- static files ----------------------------------------------------------------------------

const types: Record<string, string> = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8',
  '.json': 'application/json', '.webmanifest': 'application/manifest+json', '.png': 'image/png', '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg', '.webp': 'image/webp', '.svg': 'image/svg+xml', '.ttf': 'font/ttf', '.woff2': 'font/woff2',
  '.ico': 'image/x-icon', '.crt': 'application/x-x509-ca-cert', '.txt': 'text/plain; charset=utf-8',
}

function sendFile(req: IncomingMessage, res: ServerResponse, file: string, cache: string) {
  const stat = statSync(file)
  const etag = `"${stat.size.toString(16)}-${stat.mtimeMs.toString(16)}"`
  if (req.headers['if-none-match'] === etag) {
    res.writeHead(304)
    res.end()
    return
  }
  res.writeHead(200, {
    'Content-Type': types[extname(file).toLowerCase()] ?? 'application/octet-stream',
    'Content-Length': stat.size,
    'Cache-Control': cache,
    ETag: etag,
  })
  if (req.method === 'HEAD') res.end()
  else createReadStream(file).pipe(res)
}

function serveStatic(req: IncomingMessage, res: ServerResponse, path: string) {
  const clean = normalize(decodeURIComponent(path)).replace(/^([/\\])+/, '')
  const file = join(publicDir, clean)
  if (file.startsWith(publicDir) && clean && existsSync(file) && statSync(file).isFile()) {
    const immutable = clean.startsWith('assets')
    sendFile(req, res, file, immutable ? 'public, max-age=31536000, immutable' : 'no-cache')
    return
  }
  // Single page app: every other path gets the shell.
  sendFile(req, res, join(publicDir, 'index.html'), 'no-cache')
}

// --- API -------------------------------------------------------------------------------------

type Handler = (req: IncomingMessage, res: ServerResponse, params: string[], url: URL, user: accounts.User) => Promise<void> | void
const routes: [string, RegExp, Handler][] = []
const route = (method: string, pattern: string, handler: Handler) =>
  routes.push([method, new RegExp('^' + pattern.replace(/:\w+/g, '([^/]+)') + '$'), handler])

route('GET', '/api/session', (req, res) => {
  const user = sessionUser(req)
  json(res, 200, { loggedIn: user != null, username: user?.username ?? null, version: VERSION, invite: !!process.env.INVITE_CODE })
})

route('POST', '/api/register', async (req, res) => {
  const { username, password, invite } = await readJson<{ username?: string; password?: string; invite?: string }>(req)
  accountCall(() => {
    const user = accounts.register(String(username ?? ''), String(password ?? ''), String(invite ?? ''))
    startSession(req, res, user.id)
    json(res, 200, { username: user.username })
  })
})

route('POST', '/api/login', async (req, res) => {
  const { username, password } = await readJson<{ username?: string; password?: string }>(req)
  const user = accounts.login(String(username ?? ''), String(password ?? ''))
  if (!user) {
    await new Promise((r) => setTimeout(r, 800))
    throw new HttpError(401, 'Nome utente o password sbagliati')
  }
  startSession(req, res, user.id)
  json(res, 200, { username: user.username })
})

route('POST', '/api/logout', (req, res) => {
  const token = cookies(req)[SESSION]
  if (token) accounts.endSession(token)
  clearSession(res)
  json(res, 200, { ok: true })
})

route('POST', '/api/account/password', async (req, res, _p, _u, user) => {
  const { current, password } = await readJson<{ current?: string; password?: string }>(req)
  accountCall(() => accounts.changePassword(user.id, String(current ?? ''), String(password ?? '')))
  json(res, 200, { ok: true })
})

route('POST', '/api/account/delete', async (req, res, _p, _u, user) => {
  const { password } = await readJson<{ password?: string }>(req)
  accountCall(() => accounts.deleteAccount(user.id, String(password ?? '')))
  clearSession(res)
  json(res, 200, { ok: true })
})

/** Una configurazione di Kanso: quella di Backup.snapshot sul telefono. */
function checkConfig(data: unknown): Record<string, unknown> {
  const d = data as Record<string, unknown> | null
  if (!d || typeof d !== 'object' || d.app !== 'kanso' || typeof d.prefs !== 'object' || d.prefs === null) {
    throw new HttpError(400, 'Non è una configurazione di Kanso')
  }
  return d
}

/** La configurazione, le app dei telefoni e il codice di sync; "unchanged" se il pannello ha già questa revisione. */
route('GET', '/api/config', (_req, res, _p, url, user) => {
  const config = data.getConfig()
  if (url.searchParams.get('since') === String(config.rev)) return json(res, 200, { rev: config.rev, unchanged: true })
  json(res, 200, { ...config, apps: data.apps(), sync: accounts.syncToken(user.id) })
})

route('PUT', '/api/config', async (req, res) => {
  const body = await readJson<{ data?: unknown }>(req)
  json(res, 200, data.putConfig(checkConfig(body.data)))
})

/** Prefs.setPin: sale di 16 byte in esadecimale e SHA-256 di sale + PIN, come lo controlla Kanso. Qui perché crypto.subtle manca senza HTTPS. */
route('POST', '/api/pin', async (req, res) => {
  const { pin } = await readJson<{ pin?: string }>(req)
  if (!/^\d{4}$/.test(text(pin))) throw new HttpError(400, 'Il PIN è fatto di 4 cifre.')
  const salt = randomBytes(16).toString('hex')
  json(res, 200, { salt, hash: createHash('sha256').update(salt + pin).digest('hex') })
})

route('POST', '/api/sync/reset', (_req, res, _p, _u, user) => json(res, 200, { sync: accounts.resetSyncToken(user.id) }))

// --- servizi esterni, chiamati dal server: il browser non può (CORS) e così partono solo i dati cercati ---

async function getJson(url: string, init: RequestInit = {}): Promise<{ status: number; body: any }> {
  let r: Response
  try {
    r = await fetch(url, { ...init, signal: AbortSignal.timeout(20_000) })
  } catch {
    throw new HttpError(502, 'Nessuna connessione: controlla la rete del server e riprova.')
  }
  const text = await r.text()
  let body: unknown = null
  try { body = JSON.parse(text) } catch { /* non JSON */ }
  return { status: r.status, body }
}

const text = (v: unknown) => (v == null ? '' : String(v))

/** Football.search: solo squadre di calcio, coi campi che Kanso salva. */
route('GET', '/api/teams', async (_req, res, _p, url) => {
  const q = (url.searchParams.get('q') ?? '').trim()
  if (!q) return json(res, 200, [])
  const { status, body } = await getJson(`https://www.thesportsdb.com/api/v1/json/123/searchteams.php?t=${encodeURIComponent(q)}`)
  if (status !== 200) throw new HttpError(502, `TheSportsDB non risponde (${status}).`)
  const teams = (body?.teams ?? []) as Record<string, unknown>[]
  json(res, 200, teams.filter((t) => t.strSport === 'Soccer').map((t) => ({
    id: text(t.idTeam), name: text(t.strTeam), league: text(t.strLeague), badge: text(t.strBadge),
  })))
})

/** WeatherApi.places: le città di Open-Meteo in italiano. */
route('GET', '/api/places', async (_req, res, _p, url) => {
  const q = (url.searchParams.get('q') ?? '').trim()
  if (!q) return json(res, 200, [])
  const { status, body } = await getJson(`https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(q)}&count=6&language=it`)
  if (status !== 200) throw new HttpError(502, `Open-Meteo non risponde (${status}).`)
  const results = (body?.results ?? []) as Record<string, unknown>[]
  json(res, 200, results.map((o) => ({
    name: text(o.name),
    region: [o.admin1, o.country].map(text).filter((v) => v && v !== 'null').join(', '),
    lat: Number(o.latitude), lon: Number(o.longitude),
  })))
})

/** Summarizer.test: una richiesta minima per provare Account ID e token prima di salvarli. */
route('POST', '/api/ai/test', async (req, res) => {
  const { account, token } = await readJson<{ account?: string; token?: string }>(req)
  const id = text(account).trim()
  if (!/^[0-9a-fA-F]{32}$/.test(id)) throw new HttpError(400, "L'Account ID è fatto di 32 lettere e cifre.")
  const { status, body } = await getJson(`https://api.cloudflare.com/client/v4/accounts/${id}/ai/run/@cf/meta/llama-3.3-70b-instruct-fp8-fast`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${text(token).trim()}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ max_tokens: 5, messages: [{ role: 'system', content: 'Rispondi solo con OK.' }, { role: 'user', content: 'Prova' }] }),
  })
  if (status < 200 || status > 299) {
    throw new HttpError(502, ({
      400: "Richiesta rifiutata da Cloudflare. Controlla l'Account ID.",
      401: 'Chiave API non valida o senza il permesso Workers AI.',
      403: 'Chiave API non valida o senza il permesso Workers AI.',
      404: 'Account ID non trovato.',
      429: 'Limite di richieste raggiunto. Riprova più tardi.',
    } as Record<number, string>)[status] ?? `Errore Cloudflare (${status}).`)
  }
  if (typeof body?.result?.response !== 'string') throw new HttpError(502, 'Prova non riuscita.')
  json(res, 200, { ok: true })
})

/**
 * L'API di sync che usa Kanso sul telefono, col codice dell'account nel link: GET restituisce
 * { rev, updatedAt, data }, PUT { data, apps } salva e alza la revisione. Le app inviate si uniscono a quelle
 * degli altri telefoni, per sceglierle per nome nel pannello.
 */
async function nativeSync(req: IncomingMessage, res: ServerResponse, user: accounts.User) {
  await data.withUser(user.id, async () => {
    if (req.method === 'GET') {
      const { rev, updatedAt, data: config } = data.getConfig()
      return json(res, 200, { rev, updatedAt, data: config })
    }
    if (req.method !== 'PUT') throw new HttpError(405, 'Metodo non ammesso')
    const body = await readJson<{ data?: unknown; apps?: unknown }>(req)
    const config = checkConfig(body.data)
    data.mergeApps(body.apps)
    json(res, 200, data.putConfig(config))
  })
}

// --- server ----------------------------------------------------------------------------------

const open = new Set(['/api/session', '/api/register', '/api/login', '/api/logout'])
const syncPath = /^\/api\/([^/]+)\/config$/

async function handle(req: IncomingMessage, res: ServerResponse) {
  const url = new URL(req.url ?? '/', 'http://localhost')
  const path = url.pathname
  try {
    if (path === '/certificato' || path === '/kanso-ca.crt') {
      const ca = join(certDir, 'kanso-ca.crt')
      if (!existsSync(ca)) throw new HttpError(404, 'HTTPS locale non attivo')
      if (path === '/kanso-ca.crt') sendFile(req, res, ca, 'no-cache')
      else {
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' })
        res.end(certificatePage(req))
      }
      return
    }
    const sync = syncPath.exec(path)
    if (sync) {
      const user = accounts.userBySyncToken(decodeURIComponent(sync[1]))
      if (!user) throw new HttpError(401, 'Codice non valido')
      return await nativeSync(req, res, user)
    }
    if (path.startsWith('/api/')) {
      const user = sessionUser(req)
      if (!open.has(path) && !user) throw new HttpError(401, 'Accesso richiesto')
      for (const [method, pattern, handler] of routes) {
        const match = pattern.exec(path)
        if (match && method === req.method) {
          // Everything the handler reads or writes belongs to the logged in account.
          if (user) await data.withUser(user.id, () => handler(req, res, match.slice(1), url, user))
          else await handler(req, res, match.slice(1), url, { id: 0, username: '' })
          return
        }
      }
      throw new HttpError(404, 'Non trovato')
    }
    serveStatic(req, res, path)
  } catch (e) {
    const status = e instanceof HttpError ? e.status : 500
    if (status === 500) console.error(e)
    if (!res.headersSent) json(res, status, { error: e instanceof HttpError ? e.message : 'Errore del server' })
    else res.end()
  }
}

/** How to trust the local certificate authority, for the "HTTPS in casa" mode. */
function certificatePage(req: IncomingMessage): string {
  const host = (req.headers.host ?? '').split(':')[0]
  return `<!doctype html><html lang="it"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Kanso · certificato</title><style>body{font-family:system-ui,sans-serif;background:#F4EEE3;color:#1C1915;max-width:560px;margin:auto;padding:24px;line-height:1.5}
a.b{display:inline-block;background:#1C1915;color:#F4EEE3;padding:14px 22px;border-radius:99px;text-decoration:none;font-weight:600}li{margin:6px 0}</style></head><body>
<h1>Installa il certificato di Kanso</h1><p>Serve una volta sola per telefono: dopo, Kanso si apre in HTTPS e si può installare come app.</p>
<p><a class="b" href="/kanso-ca.crt">Scarica il certificato</a></p>
<h3>Android</h3><ol><li>Scarica il file qui sopra.</li><li>Impostazioni → Sicurezza e privacy → Altre impostazioni di sicurezza → Installa da memoria → <b>Certificato CA</b>.</li><li>Scegli <i>kanso-ca.crt</i> e conferma.</li></ol>
<h3>iPhone</h3><ol><li>Apri questa pagina con Safari e scarica il file.</li><li>Impostazioni → Profilo scaricato → Installa.</li><li>Impostazioni → Generali → Info → Impostazioni attendibilità certificati → attiva <i>Kanso CA</i>.</li></ol>
<p>Poi apri <b>https://${host}:${HTTPS_PORT}</b></p></body></html>`
}

createHttp(handle).listen(PORT, () => console.log(`Kanso ${VERSION} su http://0.0.0.0:${PORT}`))

const cert = join(certDir, 'server.crt')
const key = join(certDir, 'server.key')
if (existsSync(cert) && existsSync(key)) {
  createHttps({ cert: readFileSync(cert), key: readFileSync(key) }, handle)
    .listen(HTTPS_PORT, () => console.log(`Kanso in HTTPS su https://0.0.0.0:${HTTPS_PORT}`))
}
