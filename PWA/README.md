# D Launcher · pannello e server di casa

## Novità del pannello 1.12

In **App nascoste** cerca un nome o un pacchetto e attiva il relativo interruttore. Con D Launcher 1.64 o successivo le app nascoste spariscono dalla ricerca e dalla Home dei dispositivi sincronizzati. Le puoi ripristinare dal filtro **Nascoste**. La scelta vale per lo stesso pacchetto. I riquadri usano le app equivalenti disponibili sul singolo dispositivo.

In **Calcolatrice → Conta contanti** inserisci il numero di pezzi per ogni taglio in euro. Il totale considera solo i tagli visibili. Il browser ricorda i tagli per utente, mentre le quantità si azzerano quando chiudi il conteggio e non sono inviate al server.

I comandi di aggiornamento e le cartelle esistenti conservano il nome tecnico `kanso`.


Il server di casa di D Launcher, con un pannello web che ha l'aspetto di D Launcher (i cinque stili, chiari e scuri).
Ogni persona ha il suo **account** e la sua **configurazione di D Launcher**; i telefoni collegati all'account la
tengono sincronizzata da soli, e dal pannello la si cambia una volta per tutti.

Non è un launcher nel browser: il pannello cambia le impostazioni, i telefoni le usano.

## Installazione su CasaOS

Sul server (CasaOS, o qualsiasi Linux con Docker e Compose v2):

```bash
curl -fsSL https://raw.githubusercontent.com/carellice/kanso/main/PWA/casaos/installa.sh | sudo bash
```

L'installazione chiede cartella dei dati, porta (8790), fuso orario, **codice d'invito** (serve per creare un
account; vuoto = chiunque raggiunga il server) e come raggiungere il pannello dal telefono:

1. **Tailscale** (consigliato): HTTPS vero, anche fuori casa, solo per i tuoi dispositivi. Serve Tailscale sul
   server e sui telefoni, con MagicDNS e i certificati HTTPS attivi nel pannello di Tailscale.
2. **HTTPS in casa**: un certificato da installare una volta per telefono (`http://IP:8790/certificato`).
3. **Solo HTTP**: se hai già un reverse proxy o un Cloudflare Tunnel con HTTPS.

Alla fine stampa gli indirizzi e il codice d'invito. Rilanciando il comando si aggiorna mantenendo dati e scelte.

## Collegare i telefoni

1. Apri il pannello e crea il tuo account (col codice d'invito).
2. Impostazioni → **Telefoni e backup** → **Copia il link**.
3. Sul telefono, in D Launcher: Impostazioni → Backup e server di casa → incolla il link → **Collega**.

Il primo telefono porta la sua configurazione nell'account (se l'account è vuoto); i telefoni collegati dopo
ricevono quella dell'account. Da lì:

- D Launcher invia la configurazione quando esci dal launcher, se è cambiata, insieme all'elenco delle app
  installate (nome, pacchetto, categoria): serve al pannello per scegliere le app per nome.
- D Launcher scarica la configurazione quando torni nel launcher, se è cambiata (da un altro telefono o dal
  pannello), e si riavvia per applicarla. Se le modifiche si accavallano vince l'ultima inviata.
- Il pannello rilegge ogni 30 secondi e ogni volta che ci torni.

**Nuovo link** (Telefoni e backup) cambia il codice: i telefoni col vecchio link smettono di sincronizzarsi.
L'elenco delle app richiede D Launcher con questa versione della sync; con versioni precedenti la configurazione
si sincronizza lo stesso, ma il pannello non conosce le app.

## Cosa si cambia dal pannello

| Sezione | Dal pannello | Solo sul telefono |
|---|---|---|
| Aspetto | stile, tema, icone in bianco e nero, rotazione | |
| Home | app di ogni riquadro, orologio, compleanni, impegni di oggi, doppio tocco | permesso dei contatti e del calendario, servizio di accessibilità |
| Pulsanti rapidi | torcia, suoneria, rotazione, Chiarella/Money/Gemini/Claude/hommaterial/Dueffe Home (se un telefono le ha), app scelte | |
| Squadra del cuore, Meteo | squadra, città fissa o posizione | permesso di posizione |
| Intelligenza artificiale | configurazione guidata con prova, scollega, agenda illustrata | |
| Lavoro | orario fisso, turni settimana per settimana, app di lavoro | ferie e permessi (dalla Home) |
| Risposte rapide | tasto Rispondi, solo risposte dell'AI, frasi | |
| Blocco app | blocco, biometria, app bloccate, PIN | impronta o volto |
| Backup | esporta e importa il file di D Launcher | |

Restano solo sul telefono: widget (gli id dei widget sono del singolo telefono, ma si sincronizzano come prima),
note e cronologia della calcolatrice (si sincronizzano, ma non si modificano dal pannello), permessi, D Launcher come Home.
Il pannello non ha le icone delle app: mostra l'iniziale.

Le chiavi dell'AI e l'hash del PIN stanno nella configurazione dell'account, come nel backup di D Launcher: le vede
chi entra nell'account e chi ha il link dei telefoni. Il PIN viene trasformato in hash sul server, nello
stesso formato di D Launcher (SHA-256 di sale + PIN).

## Aggiornamenti

Con l'aggiornamento notturno attivo, il server controlla verso le 4 se su GitHub c'è una versione nuova
(`PWA/server/package.json`), fa una copia dei database in `<dati>/backup/`, ricostruisce l'immagine e, se la
nuova versione non parte, torna alla precedente. A mano: `sudo kanso-aggiorna` (`--controlla` solo verifica,
`--forza` ricostruisce). Log: `journalctl -u kanso-aggiorna`.

**Rilasciare** = alzare `version` in `PWA/server/package.json` (e in `package-lock.json`) e fare push.
Senza il cambio di versione i server non si aggiornano.

## Sviluppo

```bash
cd PWA/server && npm install && PORT=8799 npm run dev     # API, dati in server/data
cd PWA/web && npm install && npm run dev                  # Vite su :5173, inoltra /api a :8799
cd PWA/web && npm run build                               # controllo dei tipi e build in server/public
```

`INVITE_CODE=...` attiva il codice d'invito. Il server è Node 24 con TypeScript eseguito direttamente,
`node:sqlite` e nessuna dipendenza: un database `accounts.db` e uno per account in `data/users/<id>/kanso.db`.

API usate da D Launcher sul telefono (col codice del link, senza sessione):
`GET /api/<codice>/config` → `{ rev, updatedAt, data }` · `PUT /api/<codice>/config` con `{ data, apps }`.
