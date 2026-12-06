// Server di sync di Kanso: tiene una sola configurazione (JSON) con un numero di revisione.
// Solo libreria standard di Node. Il codice segreto nel link (SYNC_TOKEN) è l'unica chiave d'accesso.
const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");
const crypto = require("node:crypto");

const PORT = Number(process.env.PORT || 8790);
const TOKEN = process.env.SYNC_TOKEN || "";
const FILE = path.join(process.env.DATA_DIR || "/data", "config.json");
const MAX = 5 * 1024 * 1024;

if (TOKEN.length < 16) { console.error("SYNC_TOKEN mancante o troppo corto"); process.exit(1); }

const load = () => { try { return JSON.parse(fs.readFileSync(FILE, "utf8")); } catch { return { rev: 0, updatedAt: null, data: null }; } };
let state = load();

function save(next) {
  const tmp = FILE + ".tmp";
  fs.writeFileSync(tmp, JSON.stringify(next));
  fs.renameSync(tmp, FILE); // atomico: un crash a metà non rovina la configurazione
  state = next;
}

const sameToken = (t) => t.length === TOKEN.length && crypto.timingSafeEqual(Buffer.from(t), Buffer.from(TOKEN));

function send(res, code, body) {
  res.writeHead(code, { "Content-Type": "application/json", "Cache-Control": "no-store" });
  res.end(JSON.stringify(body));
}

const server = http.createServer((req, res) => {
  const m = req.url.match(/^\/api\/([^/]+)\/config$/);
  if (!m) {
    if (req.method === "GET" && (req.url === "/" || req.url === "/health")) {
      res.writeHead(200, { "Content-Type": "text/html; charset=utf-8" });
      return res.end("<!doctype html><meta name=viewport content='width=device-width'><title>Kanso</title>" +
        "<body style='font-family:sans-serif;background:#111;color:#eee;padding:2em'><h1>Kanso</h1>" +
        "<p>Server di sync attivo. Incolla il link stampato dall'installazione in Kanso → Impostazioni → Backup e server di casa.</p>" +
        `<p>Ultima configurazione ricevuta: ${state.updatedAt ? new Date(state.updatedAt).toLocaleString("it-IT") : "nessuna"}</p>`);
    }
    return send(res, 404, { error: "not found" });
  }
  if (!sameToken(decodeURIComponent(m[1]))) return send(res, 401, { error: "codice non valido" });

  if (req.method === "GET") return send(res, 200, state);
  if (req.method !== "PUT") return send(res, 405, { error: "method" });

  let size = 0;
  const chunks = [];
  req.on("data", (c) => {
    size += c.length;
    if (size > MAX) { send(res, 413, { error: "troppo grande" }); req.destroy(); return; }
    chunks.push(c);
  });
  req.on("end", () => {
    if (res.writableEnded) return;
    let body;
    try { body = JSON.parse(Buffer.concat(chunks).toString("utf8")); } catch { return send(res, 400, { error: "JSON non valido" }); }
    if (!body || typeof body.data !== "object" || body.data === null || body.data.app !== "kanso") return send(res, 400, { error: "non è una configurazione di Kanso" });
    const next = { rev: state.rev + 1, updatedAt: new Date().toISOString(), data: body.data };
    try { save(next); } catch (e) { console.error(e); return send(res, 500, { error: "salvataggio non riuscito" }); }
    send(res, 200, { rev: next.rev, updatedAt: next.updatedAt });
  });
});

server.listen(PORT, () => console.log(`Kanso sync in ascolto sulla porta ${PORT}, dati in ${FILE}`));
