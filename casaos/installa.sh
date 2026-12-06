#!/usr/bin/env bash
# Installazione guidata del server di sync di Kanso su CasaOS.
#
# Sul server CasaOS (via SSH o dal terminale web di CasaOS):
#   curl -fsSL https://raw.githubusercontent.com/carellice/kanso/main/casaos/installa.sh | sudo bash
# oppure, dalla cartella del repository:
#   sudo bash casaos/installa.sh
#
# Rilanciandolo si aggiorna il server: configurazione e codice restano gli stessi.
# Alla fine stampa il link da incollare in Kanso → Impostazioni → Backup e server di casa.

set -euo pipefail

REPO="carellice/kanso"
BRANCH="${APP_BRANCH:-main}"
APP="kanso"
IMAGE="kanso-sync:latest"
CASAOS_APPS="/var/lib/casaos/apps"

if [ -t 1 ]; then
  B=$'\e[1m'; D=$'\e[2m'; R=$'\e[0m'; V=$'\e[35m'; G=$'\e[32m'; Y=$'\e[33m'; E=$'\e[31m'
else
  B=""; D=""; R=""; V=""; G=""; Y=""; E=""
fi
step() { printf "\n${V}${B}==> %s${R}\n" "$1"; }
info() { printf "    %s\n" "$1"; }
ok() { printf "    ${G}✓${R} %s\n" "$1"; }
warn() { printf "    ${Y}!${R} %s\n" "$1"; }
fail() { printf "\n${E}${B}ERRORE:${R} %s\n" "$1" >&2; exit 1; }

# Le domande leggono sempre dal terminale, anche quando lo script arriva da "curl | bash".
TTY=/dev/tty
[ -r "$TTY" ] || fail "Serve un terminale interattivo: lancia lo script da SSH o dal terminale di CasaOS."

ask() { # ask "domanda" "predefinito" -> REPLY
  local question="$1" default="${2:-}"
  if [ -n "$default" ]; then printf "    %s ${D}[%s]${R}: " "$question" "$default" >"$TTY"; else printf "    %s: " "$question" >"$TTY"; fi
  IFS= read -r REPLY <"$TTY" || true
  REPLY="${REPLY:-$default}"
}

printf "${V}${B}\n  Kanso · server di sync per CasaOS${R}\n"
info "Ti guido passo passo. Premi Invio per accettare il valore tra parentesi."

# --- controlli ---------------------------------------------------------------------------------

step "Controlli"
[ "$(id -u)" -eq 0 ] || fail "Lancia lo script come amministratore: sudo bash installa.sh"
command -v docker >/dev/null || fail "Docker non trovato. CasaOS lo installa da sé: sei sul server giusto?"
docker info >/dev/null 2>&1 || fail "Docker non risponde. Prova: systemctl start docker"
if docker compose version >/dev/null 2>&1; then COMPOSE=(docker compose)
elif command -v docker-compose >/dev/null; then COMPOSE=(docker-compose)
else fail "Docker Compose non trovato."
fi
ok "Docker pronto"
if [ -d "$CASAOS_APPS" ] || systemctl list-units --type=service 2>/dev/null | grep -q casaos; then
  CASAOS=1; APP_DIR="$CASAOS_APPS/$APP"
  ok "CasaOS trovato: Kanso comparirà tra le app della dashboard"
else
  CASAOS=0; APP_DIR="/opt/$APP"
  warn "CasaOS non trovato: installo Kanso come normale container Docker"
fi

ENV_FILE="$APP_DIR/.env"
if [ -f "$ENV_FILE" ]; then
  # shellcheck disable=SC1090
  set -a; . "$ENV_FILE"; set +a
  ok "Già installato: aggiorno mantenendo dati, porta e codice"
fi

# --- codice sorgente ---------------------------------------------------------------------------

step "Scarico il server"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")" 2>/dev/null && pwd || echo "")"
if [ -n "$SCRIPT_DIR" ] && [ -f "$SCRIPT_DIR/Dockerfile" ] && [ -f "$SCRIPT_DIR/server.js" ]; then
  SRC="$SCRIPT_DIR"
  ok "Uso il codice di questa cartella: $SRC"
else
  command -v curl >/dev/null || fail "Serve curl per scaricare Kanso."
  WORK="$(mktemp -d)"
  trap 'rm -rf "$WORK"' EXIT
  curl -fsSL "https://codeload.github.com/$REPO/tar.gz/refs/heads/$BRANCH" | tar -xz -C "$WORK" \
    || fail "Download da GitHub non riuscito. Controlla la connessione."
  SRC="$(find "$WORK" -maxdepth 3 -type d -path "*/casaos" | head -n1)"
  [ -n "$SRC" ] && [ -f "$SRC/server.js" ] || fail "Cartella casaos non trovata nel download."
  ok "Scaricato da github.com/$REPO ($BRANCH)"
fi

# --- domande -----------------------------------------------------------------------------------

LAN_IP=$(hostname -I 2>/dev/null | awk '{print $1}')
LAN_IP=${LAN_IP:-127.0.0.1}
port_free() { ! (ss -ltnH 2>/dev/null || netstat -ltn 2>/dev/null) | awk '{print $4}' | grep -Eq "[:.]$1\$"; }

if [ -z "${SYNC_TOKEN:-}" ]; then
  step "Configurazione"
  default_data="/DATA/AppData/$APP"
  [ -d /DATA ] || default_data="/opt/$APP/data"
  ask "Cartella dove salvare la configurazione" "${DATA_DIR:-$default_data}"
  DATA_DIR="$REPLY"
  while true; do
    ask "Porta del server" "${PORT:-8790}"
    PORT="$REPLY"
    [[ "$PORT" =~ ^[0-9]+$ ]] && [ "$PORT" -ge 1 ] && [ "$PORT" -le 65535 ] || { warn "Scrivi un numero tra 1 e 65535."; continue; }
    port_free "$PORT" && break
    warn "La porta $PORT è già usata da un altro servizio, scegline un'altra."
  done
  # Il codice segreto del link: chi non lo conosce non legge la configurazione (che contiene le chiavi dell'AI).
  SYNC_TOKEN="$(od -An -tx1 -N16 /dev/urandom | tr -d ' \n')"
fi

# --- build e avvio -----------------------------------------------------------------------------

step "Preparo il server"
docker build --pull -q -t "$IMAGE" "$SRC" >/dev/null || fail "Build non riuscita."
ok "Immagine $IMAGE pronta"

step "Avvio"
mkdir -p "$APP_DIR" "$DATA_DIR"
chown 1000:1000 "$DATA_DIR" # il container gira come utente "node" (1000)
umask 077
cat > "$ENV_FILE" <<EOF
# Configurazione del server di sync di Kanso, scritta da installa.sh
DATA_DIR=$DATA_DIR
PORT=$PORT
SYNC_TOKEN=$SYNC_TOKEN
EOF
umask 022

cat > "$APP_DIR/docker-compose.yml" <<EOF
name: $APP
services:
  $APP:
    image: $IMAGE
    container_name: $APP
    pull_policy: never
    restart: unless-stopped
    ports:
      - "\${PORT}:8790"
    volumes:
      - type: bind
        source: \${DATA_DIR}
        target: /data
    environment:
      SYNC_TOKEN: \${SYNC_TOKEN}
    x-casaos:
      ports:
        - container: "8790"
          description:
            en_us: "Sync server"
            it_it: "Server di sync"
      volumes:
        - container: /data
          description:
            en_us: "Kanso configuration"
            it_it: "Configurazione di Kanso"
x-casaos:
  architectures:
    - amd64
    - arm64
  main: $APP
  author: "carellice"
  developer: "carellice"
  category: "Utilities"
  icon: https://raw.githubusercontent.com/$REPO/$BRANCH/docs/icon.png
  title:
    en_us: "Kanso"
    it_it: "Kanso"
  tagline:
    en_us: "Keeps the Kanso launcher setup in sync."
    it_it: "Tiene sincronizzata la configurazione del launcher Kanso."
  description:
    en_us: "Stores the configuration of the Kanso Android launcher (home, widgets, style, AI keys) so it follows you to a new phone."
    it_it: "Conserva la configurazione del launcher Android Kanso (Home, widget, stile, chiavi dell'AI) così ti segue su un telefono nuovo."
  port_map: "$PORT"
  scheme: http
  index: /
EOF

(cd "$APP_DIR" && "${COMPOSE[@]}" --env-file "$ENV_FILE" up -d --force-recreate --remove-orphans) 2>&1 | sed 's/^/    /'
[ "$CASAOS" = 1 ] && systemctl restart casaos-app-management.service >/dev/null 2>&1 || true

printf "    Attendo che il server risponda"
for _ in $(seq 1 30); do
  if curl -fs "http://127.0.0.1:$PORT/health" >/dev/null 2>&1; then printf "\n"; ok "Server in funzione"; break; fi
  printf "."; sleep 1
done
curl -fs "http://127.0.0.1:$PORT/health" >/dev/null 2>&1 || { printf "\n"; fail "Il server non risponde. Guarda i log con: docker logs $APP"; }

# --- fine --------------------------------------------------------------------------------------

step "Fatto!"
echo
info "${B}In Kanso:${R} Impostazioni → Backup e server di casa → incolla questo link e tocca Collega:"
info "  ${B}http://$LAN_IP:$PORT/$SYNC_TOKEN${R}"
TS_IP=$(tailscale ip -4 2>/dev/null | head -n1 || true)
[ -n "$TS_IP" ] && info "  ${D}oppure, per sincronizzare anche fuori casa con Tailscale: http://$TS_IP:$PORT/$SYNC_TOKEN${R}"
echo
warn "Il link contiene il codice d'accesso: non condividerlo."
info "Per aggiornare il server in futuro rilancia lo stesso comando."
info "${D}Configurazione: $APP_DIR · Dati: $DATA_DIR · Log: docker logs $APP${R}"
echo
