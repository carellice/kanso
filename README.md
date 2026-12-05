<p align="center"><img src="docs/icon.png" alt="Icona di Kanso" width="128"></p>

<h1 align="center">Kanso</h1>

Launcher Android open source che mette insieme semplicità e benessere digitale.
*Kanso* (簡素) è il principio estetico giapponese della semplicità: togliere il superfluo.

<p align="center">
  <img src="docs/screenshots/orologio.jpg" alt="Home con orologio" width="200">
  <img src="docs/screenshots/agenda.jpg" alt="Agenda e tempo schermo" width="200">
  <img src="docs/screenshots/ricerca.jpg" alt="Ricerca" width="200">
</p>

## Tre schermate, nessun App Drawer

| Sinistra | Centro | Destra |
|---|---|---|
| **Widget**: una pagina tutta tua, con i widget di Kanso (tempo schermo e sblocchi di oggi, app più usate, riassunto delle notifiche) e quelli delle tue app; con la matita li sposti, li affianchi a metà larghezza, ne cambi l'altezza o li togli | **Home**: come i telefoni di una volta, dodici funzioni fisse (Telefono, Messaggi, Fotocamera, Galleria, Navigatore, Musica, Browser, Mail, Note, Calcolatrice, Calendario, Sveglia) con icone disegnate per ogni stile, orologio facoltativo e la barra di ricerca | **Agenda**: gli impegni dei prossimi 30 giorni a tutto schermo, divisi per giorno (anche quelli liberi), oppure la settimana, il mese o l'anno; un tocco apre l'impegno, e prima di quelli con un luogo compare il percorso |

- **Home**: ogni riquadro apre l'app predefinita; tenendolo premuto se ne scelgono altre.
- **App di Kanso**: Note e Calcolatrice fatte per il launcher, nello stile grafico scelto. Sono le predefinite dei loro riquadri; tenendo premuto il riquadro si può scegliere un'altra app al loro posto. Le note restano solo sul telefono. La calcolatrice ha parentesi, cronologia e, dal tasto Funzioni, √, π, potenze, fattoriale, seno, coseno e tangente (in gradi o radianti, anche inversi), ln e log. Col microfono si detta il calcolo ("12 per 3 più 5", "radice di 16"); nello stile Dueffe ha lo sfondo animato della Home. Con più app (SMS, WhatsApp, Telegram…) mostra l'elenco, coi numeri delle notifiche.
- **Agenda illustrata** (facoltativa, dalle impostazioni, con la chiave di Cloudflare): ogni impegno ha l'icona e il colore del suo tipo (compleanno, lavoro, salute, sport, viaggio, pranzo o cena, festa, scadenza…), scelto dall'AI dal solo titolo; i giorni mostrano le icone dei loro impegni e in alto si filtra per tipo con un tocco. Spenta, resta l'agenda classica. Kanso invia solo i titoli mai visti e ricorda le risposte sul telefono. Tenendo premuto un impegno (o toccando la sua icona) se ne sceglie un'altra tra più di 35 tipi: la scelta vale anche per gli impegni simili.
- **Compleanni** (facoltativi, dalle impostazioni): chi compie gli anni oggi tra i contatti compare in Home con la torta dello stile e i coriandoli, e resta lì tutto il giorno, senza bottoni, come promemoria per gli auguri.
- **Impegni di oggi** (facoltativi, dalle impostazioni): in Home, sotto i compleanni, gli impegni del calendario di oggi in un carosello da scorrere, con l'icona del tipo se l'agenda illustrata è accesa. Quelli passati spariscono.
- **Ricerca universale**: app, contatti, siti, ricerca web e, sotto, indirizzi in Google Maps. Il risultato evidenziato si apre con Invio.
- **Pulsanti rapidi** in alto nella Home: torcia e suoneria/vibrazione (senza toccare il Non disturbare), ognuno nascondibile dalle impostazioni.
- **App di lavoro**: in orario di lavoro la Home mostra il controllo Personale | Lavoro. Orario fisso (giorni e ore) oppure turni impostati settimana per settimana, anche di notte. Dalla Home si prendono ferie o un permesso, e il controllo sparisce finché dura.
- **Blocco**: impostazioni e modifica della Home protette da PIN (salvato come hash SHA-256 con sale) o dal gesto "tieni premuto 3 secondi".
- **Doppio tocco per bloccare** (facoltativo, dalle impostazioni): tocca due volte la Home per spegnere lo schermo. Usa un servizio di accessibilità che non legge nulla.
- **Spazio privato** (Android 15): con Kanso come Home, si apre tenendo premuto in alto nella Home (orologio o fascia vuota).
- **Riassunto notifiche** con uno swipe verso il basso in Home, con Cloudflare Workers AI e la tua chiave personale. Kanso tiene solo una copia locale delle notifiche ancora nel pannello (al massimo 24 ore): quelle che togli escono anche dal riassunto. Invia il testo solo quando premi "Riassumi". Le notifiche restano gestite da Android.

## Permessi

- Accesso ai dati di utilizzo: tempo schermo e sblocchi (resta sul telefono).
- Lettura notifiche: solo per il riassunto.
- Contatti: solo per la ricerca e i compleanni.
- Calendario (sola lettura): solo per l'agenda.
- Internet: solo per il riassunto AI e l'agenda illustrata.

## Riassunto AI

Nelle impostazioni inserisci l'**Account ID** di Cloudflare e un **token API** con permesso *Workers AI*
(dash.cloudflare.com → My Profile → API Tokens). Modello usato: `@cf/meta/llama-3.3-70b-instruct-fp8-fast`.

## Installazione

Scarica `Kanso-vX.Y.Z.apk` dall'[ultima release](https://github.com/carellice/kanso/releases/latest), installalo e scegli Kanso come app Home (Impostazioni di Kanso → Kanso come Home). Android 9 o successivo.

## Build

```bash
./gradlew assembleDebug
```

Kotlin + Jetpack Compose, minSdk 28. Nessuna dipendenza oltre AndroidX.

## Licenza

MIT
