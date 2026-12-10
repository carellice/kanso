# Kanso · pannello web

Inventario del porting: cosa del codice Android è stato portato nel pannello, da dove e dove.
Il pannello è la schermata Impostazioni di Kanso (non il launcher), che modifica la configurazione
dell'account; i telefoni la ricevono con la sync. Stato: `done` (fatto, provato nel browser),
`n/a` (non portabile o fuori ambito).

## Schermate

| Schermata | Nativo | Web | Stato |
|---|---|---|---|
| Impostazioni (tutte le sezioni sotto) | `ui/Settings.kt` SettingsSheet | `web/src/screens/Settings.tsx` | done |
| Scelta app di uno slot | `ui/Classic.kt` SlotPicker | `screens/Pickers.tsx` SlotPicker | done |
| Elenco dei 12 riquadri | (in Home, modalità modifica) | `screens/Pickers.tsx` SlotList | done (nuova: in Home si tocca il riquadro) |
| Scelta app: pulsante rapido, blocco, lavoro | `ui/Overlays.kt` AppPicker | `screens/Pickers.tsx` AppPicker | done |
| Configurazione AI in 4 passi | `ui/AiSetup.kt` | `Settings.tsx` AiSetup | done (prova via `/api/ai/test`) |
| PIN nuovo / conferma | `ui/Settings.kt` PinSetup, `ui/Overlays.kt` PinPad | `components/ui.tsx` PinPad | done (hash via `/api/pin`) |
| Turno di un giorno, orario | `ui/Work.kt` ShiftCard, TimePick | `screens/Sections.tsx` | done (TimeInput di Material 3 → due campi) |
| Squadra, meteo | `ui/Extras.kt` TeamSettings, WeatherSettings | `screens/Sections.tsx` | done (ricerche via server) |
| Accesso, account | — | `screens/Login.tsx`, `Settings.tsx` Account | done |
| Telefoni e backup | `ui/Settings.kt` BackupSettings | `Settings.tsx` Phones | done |
| Launcher e permessi, presentazione | `ui/Settings.kt` | — | n/a (solo telefono) |

## Transizioni

| Elemento | Spec | Nativo | Web |
|---|---|---|---|
| Sovrapposizioni a tutto schermo | entrata fade 240 + slide 1/6 in 480 Calm; uscita fade 200 + slide 1/8 in 280 | `KansoApp.kt` | `App.tsx` Stack |
| ModalCard | spring 0,78 · 380, scala 0,9 → 1 | `Overlays.kt` | `ui.tsx` ModalCard |
| Scrim del PIN | fade 240 + scale 0,96 in 400 Calm | `Settings.kt` | `ui.tsx` Scrim |
| Pressable | molla 0,6 · 400 (Dueffe 0,42 · 380, Nothing tween 150); Metro tilt 9° | `Components.kt` | `ui.tsx` Pressable |
| Segmented | indicatore con soft (0,82 · 200; Nothing tween 300) | `Settings.kt` | `ui.tsx` Segmented |
| Toggle | pomello con press, colori tween 250 | `Settings.kt` | `ui.tsx` Toggle |
| PinPad | pallini con press, tremolio 420 ms | `Overlays.kt` | `ui.tsx` PinPad |
| Titolo Dueffe | sottolineatura 720 ms, ritardo 260, Reveal | `Components.kt` GoldUnderlined | `ui.tsx` |

## Tema, materiali, tipografia

| Cosa | Nativo | Web |
|---|---|---|
| 10 colori × 5 stili × chiaro/scuro, Alert, DF | `ui/Theme.kt` K, DF | `lib/theme.ts` |
| Tipografie dei 5 stili | `ui/Theme.kt` | `styles.css` `.t-*` (stessi file di `res/font`) |
| backdrop, skin, brass, gold, knob, Groove, cucitura | `ui/Skeuo.kt` | `components/skin.tsx` (trame dagli stessi `Random(seed)` Kotlin) |
| Icone degli slot | `res/drawable*/classic_<stile>_<slot>.png` | `web/public/slots/` (maschera colorata) |

Densità per le trame in pixel: 2,75. Le ombre di `Modifier.shadow` sono approssimate con `box-shadow`.

## Dati

La configurazione è quella di `data/Backup.kt` (`app`, `version`, `prefs.kanso`, `prefs.kanso_calc`, `files`),
salvata intera per account. Ogni chiave scritta dal pannello mantiene il tipo di `data/Prefs.kt`
(`web/src/lib/config.ts` TYPES): un tipo sbagliato farebbe chiudere Kanso al ripristino.

## Non portato

Launcher, notifiche, tempo schermo, widget (modifica), note e calcolatrice (modifica), icone delle app (il
pannello mostra l'iniziale), richieste di permesso, ferie e permessi dalla Home.
