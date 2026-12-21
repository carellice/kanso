import { useEffect, useRef, useState, type ReactNode } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { api } from '../lib/api.ts'
import { bool, hiddenApps, DEFAULT_PHRASES, emptyConfig, linkUrl, list, quickLinks, replyPhrases, str, STYLES, styleOf, THEMES, themeOf, type KansoConfig } from '../lib/config.ts'
import { navigate } from '../lib/nav.ts'
import { forgetUser, replaceConfig, resetSync, setPref, setPrefs, usePrefs, useStore } from '../lib/store.ts'
import { argb, tween, useLook } from '../lib/theme.ts'
import { backdrop } from '../components/skin.tsx'
import {
  Divider, Eyebrow, FieldBox, Label, ModalCard, Muted, NavRow, PageHeader, PillButton, PinPad, Scrim, Section, Segmented, TextBox, Toggle, toast,
} from '../components/ui.tsx'
import { AppRow, TeamSettings, WeatherSettings, WorkSettings } from './Sections.tsx'

const STYLE_TEXT: Record<string, string> = {
  KANSO: 'Inchiostro, carta e un solo accento: essenziale.',
  SKEUO: 'Cuoio cucito, ottone e rilievi, come gli oggetti veri.',
  METRO: 'Nero pieno, riquadri vivi e testo sottile, come Windows Phone.',
  NOTHING: 'Nero OLED, griglia di punti, cifre a matrice e un solo rosso segnale.',
  DUEFFE: 'Fondo quasi nero, superfici calde, testo avorio e un solo accento oro.',
}

/** Pulsanti delle app che D Launcher conosce (QuickToggles.kt): compaiono solo se un telefono le ha. */
const SPECIAL_APPS: [pkg: string, key: string, title: string, subtitle: string, def: boolean][] = [
  ['com.money.app', 'showMoney', 'Money', 'Nuova spesa con un tocco; tieni premuto per aprirla', true],
  ['it.dueffe.home', 'showDueffeHome', 'Dueffe Home', 'Il logo Dueffe in alto a destra: apri Dueffe Home con un tocco', true],
]

export function Settings({ username, version }: { username: string; version: string }) {
  const l = useLook()
  const config = useStore((s) => s.config)
  const loaded = useStore((s) => s.loaded)
  const p = usePrefs()
  const apps = useStore((s) => s.apps)
  const has = (pkg: string) => apps.some((a) => a.pkg === pkg)
  const label = (pkg: string) => apps.find((a) => a.pkg === pkg)?.label ?? pkg
  const [aiSetup, setAiSetup] = useState(false)
  const [addingLink, setAddingLink] = useState(false)
  const [settingPin, setSettingPin] = useState<'apps' | 'change' | null>(null)
  const keys = !!str(p, 'cfAccount') && !!str(p, 'cfToken')
  const style = styleOf(p)

  const sections: [string, ReactNode][] = config ? [
    ['Aspetto', (
      <>
        <Label text="Stile" />
        <Segmented options={['Kanso', 'Skeuo', 'Modern UI', 'Nothing', 'Dueffe']} selected={STYLES.indexOf(style)} onSelect={(i) => setPref('style', STYLES[i])} />
        <div style={{ height: 8 }} />
        <Muted>{STYLE_TEXT[style]}</Muted>
        <div style={{ height: 18 }} />
        <Label text="Tema" />
        <Segmented options={['Sistema', 'Chiaro', 'Scuro']} selected={THEMES.indexOf(themeOf(p))} onSelect={(i) => setPref('theme', THEMES[i])} />
        <div style={{ height: 8 }} />
        <Toggle title="Icone in bianco e nero" subtitle="Nella Libreria: meno colore, meno richiamo" value={bool(p, 'monochrome', true)} onChange={(v) => setPref('monochrome', v)} />
        <Divider />
        <Toggle title="Rotazione orizzontale" subtitle="D Launcher ruota con il telefono, anche in orizzontale" value={bool(p, 'landscape', false)} onChange={(v) => setPref('landscape', v)} />
      </>
    )],
    ['Home', (
      <>
        <NavRow title="Modifica riquadri" subtitle="Scegli le app di ogni riquadro della Home" onClick={() => navigate('slots')} />
        <Divider />
        <Toggle title="Mostra l'orologio" subtitle="Ora e data in alto nella Home" value={bool(p, 'showClock', false)} onChange={(v) => setPref('showClock', v)} />
        <Divider />
        <Toggle title="Compleanni" subtitle="Chi compie gli anni oggi, tra i tuoi contatti, con il promemoria per gli auguri" value={bool(p, 'showBirthdays', false)} onChange={(v) => setPref('showBirthdays', v)} />
        <Divider />
        <Toggle title="Impegni di oggi" subtitle="Gli impegni del calendario di oggi, da scorrere; spariscono quando sono passati" value={bool(p, 'showTodayEvents', false)} onChange={(v) => setPref('showTodayEvents', v)} />
        <Divider />
        <Toggle title="Doppio tocco per bloccare" subtitle="Tocca due volte la Home per spegnere lo schermo" value={bool(p, 'doubleTapLock', false)} onChange={(v) => setPref('doubleTapLock', v)} />
      </>
    )],
    ['Pulsanti rapidi', (
      <>
        <Muted>In alto nella Home, accanto all'orologio. Se sono tanti, scorrono di lato.</Muted>
        <div style={{ height: 6 }} />
        <Toggle title="Torcia" subtitle="Accendi e spegni la torcia" value={bool(p, 'showTorch', true)} onChange={(v) => setPref('showTorch', v)} />
        <Divider />
        <Toggle title="Suoneria" subtitle="Suoneria o vibrazione con un tocco" value={bool(p, 'showRinger', true)} onChange={(v) => setPref('showRinger', v)} />
        <Divider />
        <Toggle title="Rotazione" subtitle="Blocca o sblocca la rotazione dello schermo" value={bool(p, 'showRotation', true)} onChange={(v) => setPref('showRotation', v)} />
        {SPECIAL_APPS.filter(([pkg]) => has(pkg) && !hiddenApps(p).includes(pkg)).map(([, key, title, subtitle, def]) => (
          <div key={key}>
            <Divider />
            <Toggle title={title} subtitle={subtitle} value={bool(p, key, def)} onChange={(v) => setPref(key, v)} />
          </div>
        ))}
        {list(p, 'quickApps').filter(pkg => !hiddenApps(p).includes(pkg)).map((pkg) => (
          <div key={pkg}>
            <Divider />
            <AppRow circle label={label(pkg)} onRemove={() => setPref('quickApps', list(p, 'quickApps').filter((x) => x !== pkg).join(','))} />
          </div>
        ))}
        {quickLinks(p).map((link) => (
          <div key={link.url}>
            <Divider />
            <AppRow circle label={link.name} detail={link.url} onRemove={() => setPref('quickLinks', JSON.stringify(quickLinks(p).filter((x) => x.url !== link.url)))} />
          </div>
        ))}
        <Divider />
        <NavRow title="Aggiungi un'app" subtitle="Un pulsante con l'icona monocromatica dell'app, come nelle notifiche" onClick={() => navigate('picker', { kind: 'quick' })} />
        <Divider />
        <NavRow title="Aggiungi un link" subtitle="Un sito o una PWA installata: si apre con un tocco" onClick={() => setAddingLink(true)} />
        <ModalCard open={addingLink} onDismiss={() => setAddingLink(false)}>
          {addingLink && <LinkCard onDismiss={() => setAddingLink(false)} onAdd={(link) => {
            setPref('quickLinks', JSON.stringify([...quickLinks(p).filter((x) => x.url !== link.url), link]))
            setAddingLink(false)
          }} />}
        </ModalCard>
      </>
    )],
    ['Squadra del cuore', <TeamSettings p={p} />],
    ['Meteo', <WeatherSettings p={p} />],
    ['Intelligenza artificiale', (
      <>
        <Muted>
          Il riassunto delle notifiche (swipe in basso nella Home), le risposte rapide e l'agenda illustrata usano Cloudflare Workers AI con la
          tua chiave personale. Il testo delle notifiche lascia il telefono solo quando premi «Riassumi»; dell'agenda partono solo i titoli degli impegni nuovi.
        </Muted>
        <div style={{ height: 8 }} />
        {!keys ? <NavRow title="Configura l'intelligenza artificiale" subtitle="Ti guido passo per passo: pochi minuti, gratis" onClick={() => setAiSetup(true)} /> : (
          <>
            <NavRow title="Collegata a Cloudflare" subtitle={`Account ${str(p, 'cfAccount').slice(0, 6)}… · tocca per rifare la configurazione`} done onClick={() => setAiSetup(true)} />
            <Divider />
            <NavRow title="Scollega" subtitle="Toglie Account ID e token da tutti i telefoni" onClick={() => setPrefs({ cfAccount: '', cfToken: '' })} />
          </>
        )}
        <Divider />
        <Toggle title="Agenda illustrata"
          subtitle={keys ? "Un'icona per ogni tipo di impegno (compleanni, lavoro, sport…) e i filtri per tipo. Spenta: l'agenda classica"
            : "Un'icona per ogni tipo di impegno e i filtri per tipo. Prima configura l'intelligenza artificiale qui sopra"}
          value={bool(p, 'smartAgenda', false)} onChange={(v) => setPref('smartAgenda', v)} />
      </>
    )],
    ['Lavoro', <WorkSettings p={p} />],
    ['Risposte rapide', <QuickReplies aiReady={keys} />],
    ['App nascoste', <NavRow title="Gestisci app nascoste" subtitle={hiddenApps(p).length ? 'Nascoste: ' + hiddenApps(p).length : 'Scegli quali app togliere dalla Home e dalla ricerca'} onClick={() => navigate('hidden')} />],
    ['Blocco app', (
      <>
        <Toggle title="Blocco app" subtitle="Le app scelte qui sotto si aprono da D Launcher solo col PIN di D Launcher o con impronta o volto" value={bool(p, 'appLock', false)}
          onChange={(on) => (on && !p.pinHash ? setSettingPin('apps') : setPref('appLock', on))} />
        <AnimatePresence initial={false}>
          {bool(p, 'appLock', false) && (
            <motion.div key="lock" initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }} transition={tween(300)} style={{ overflow: 'hidden' }}>
              <Divider />
              <Toggle title="Impronta o volto" subtitle="Sblocca con la biometria del telefono; il PIN resta sempre valido" value={bool(p, 'appLockBiometric', true)} onChange={(v) => setPref('appLockBiometric', v)} />
              {list(p, 'lockedApps').map((pkg) => (
                <div key={pkg}>
                  <Divider />
                  <AppRow label={label(pkg)} onRemove={() => setPref('lockedApps', list(p, 'lockedApps').filter((x) => x !== pkg).join(','))} />
                </div>
              ))}
              <Divider />
              <NavRow title="Blocca un'app" subtitle="Si apre da Home, ricerca e pulsanti rapidi solo dopo lo sblocco" onClick={() => navigate('picker', { kind: 'lock' })} />
              <NavRow title="Cambia PIN" subtitle="Il PIN di D Launcher che sblocca le app bloccate" onClick={() => setSettingPin('change')} />
            </motion.div>
          )}
        </AnimatePresence>
      </>
    )],
  ] : []

  return (
    <div className="scroll status-pad" style={backdrop(l, true)}>
      <div style={{ padding: '0 20px', display: 'flex', flexDirection: 'column', gap: 14, maxWidth: 560, margin: '0 auto' }}>
        <PageHeader eyebrow="D Launcher" title="Impostazioni" trailing={<SaveState />} />
        {loaded && !config && <Start />}
        {sections.map(([title, body]) => <Section key={title} title={title}>{body}</Section>)}
        <Section title="Calcolatrice"><NavRow title="Conta contanti" subtitle="Monete e banconote in euro · conteggio locale" onClick={() => navigate('cash')} /></Section>
        <Section title="Telefoni e backup"><Phones /></Section>
        <Section title="Account"><Account username={username} /></Section>
        <div className="t-lm faint nav-pad" style={{ textAlign: 'center', padding: '24px 0' }}>D Launcher · pannello {version} · open source · nessun tracciamento</div>
      </div>

      <AiSetup open={aiSetup} onClose={() => setAiSetup(false)} />
      <PinSetup open={settingPin != null} onCancel={() => setSettingPin(null)} onDone={async (pin) => {
        try {
          const { salt, hash } = await api<{ salt: string; hash: string }>('/api/pin', { method: 'POST', json: { pin } })
          setPrefs({ pinSalt: salt, pinHash: hash, ...(settingPin === 'apps' ? { appLock: true } : {}) })
          toast('PIN salvato')
        } catch (e) {
          toast((e as Error).message)
        }
        setSettingPin(null)
      }} />
    </div>
  )
}

/** In alto a destra, al posto di «Fine»: se le modifiche sono arrivate al server. */
function SaveState() {
  const l = useLook()
  const saving = useStore((s) => s.saving)
  const error = useStore((s) => s.saveError)
  const text = error ? 'Non salvato' : saving ? 'Salvo…' : 'Salvato'
  return (
    <AnimatePresence mode="wait">
      <motion.div key={text} className="t-ll" title={error ?? undefined} initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={tween(200)}
        style={{ color: argb(error ? l.c.Alert : l.c.Muted), padding: '0 6px 6px' }}>
        {text}
      </motion.div>
    </AnimatePresence>
  )
}

/** Nessun telefono ha ancora inviato la configurazione: si collega quello già configurato, oppure si parte da zero. */
function Start() {
  return (
    <Section title="Per cominciare">
      <Muted>
        Questo account non ha ancora una configurazione. Collega il telefono con D Launcher già configurato (qui sotto, in «Telefoni e backup»):
        la sua configurazione arriva qui. Oppure parti da zero: il primo telefono che colleghi riceverà questa al posto della sua.
      </Muted>
      <div style={{ height: 14 }} />
      <PillButton text="Parti da zero" filled={false} onClick={() => void replaceConfig(emptyConfig())} />
    </Section>
  )
}

function QuickReplies({ aiReady }: { aiReady: boolean }) {
  const p = usePrefs()
  const saved = replyPhrases(p)
  const [text, setText] = useState(saved.join('\n'))
  const clean = (s: string) => s.split('\n').map((x) => x.trim()).filter(Boolean)
  const dirty = clean(text).join('\n') !== saved.join('\n')
  const on = bool(p, 'quickReplies', false)
  const only = bool(p, 'aiRepliesOnly', false)
  const reveal = { initial: { height: 0, opacity: 0 }, animate: { height: 'auto', opacity: 1 }, exit: { height: 0, opacity: 0 }, transition: tween(300), style: { overflow: 'hidden' } }
  return (
    <>
      <Toggle title="Tasto Rispondi"
        subtitle="Nel riassunto delle notifiche (swipe in basso nella Home): rispondi ai messaggi con una frase pronta, senza aprire l'app. Con le chiavi dell'AI, prima ci sono risposte adatte al messaggio"
        value={on} onChange={(v) => setPref('quickReplies', v)} />
      <AnimatePresence initial={false}>
        {on && aiReady && (
          <motion.div key="ai" {...reveal}>
            <Divider />
            <Toggle title="Solo risposte dell'AI" subtitle="Niente frasi preimpostate: solo le risposte scritte sul momento per quel messaggio. Se l'AI non risponde, tornano le frasi"
              value={only} onChange={(v) => setPref('aiRepliesOnly', v)} />
          </motion.div>
        )}
        {on && !(aiReady && only) && (
          <motion.div key="phrases" {...reveal}>
            <div style={{ height: 8 }} />
            <Label text="Frasi, una per riga" />
            <TextBox value={text} onChange={setText} />
            <div style={{ height: 14 }} />
            <div className="row" style={{ gap: 10 }}>
              <PillButton text={dirty ? 'Salva' : 'Salvate'} enabled={dirty} icon={dirty ? undefined : 'check'} onClick={() => {
                const list = clean(text).length ? clean(text) : DEFAULT_PHRASES
                setPref('replyPhrases', list.join('\n'))
                setText(list.join('\n'))
              }} />
              <PillButton text="Predefinite" filled={false} onClick={() => setText(DEFAULT_PHRASES.join('\n'))} />
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </>
  )
}

/** Il link per D Launcher sul telefono, l'ultimo invio e il backup in un file. */
function Phones() {
  const l = useLook()
  const sync = useStore((s) => s.sync)
  const updatedAt = useStore((s) => s.updatedAt)
  const config = useStore((s) => s.config)
  const apps = useStore((s) => s.apps)
  const [confirmReset, setConfirmReset] = useState(false)
  const file = useRef<HTMLInputElement>(null)
  const link = sync ? `${location.origin}/${sync}` : ''
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(link)
      toast('Link copiato')
    } catch {
      toast('Copia non riuscita: tieni premuto il link per copiarlo')
    }
  }
  const exportFile = () => {
    const blob = new Blob([JSON.stringify(config, null, 2)], { type: 'application/json' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob)
    a.download = `kanso-${new Date().toISOString().slice(0, 10)}.json`
    a.click()
    URL.revokeObjectURL(a.href)
  }
  const importFile = async (f: File) => {
    try {
      const data = JSON.parse(await f.text()) as KansoConfig
      if (data?.app !== 'kanso' || typeof data.prefs !== 'object') throw new Error('Non è una configurazione di D Launcher')
      await replaceConfig(data)
      toast('Configurazione importata: i telefoni la ricevono quando torni nel launcher')
    } catch (e) {
      toast((e as Error).message || 'File non valido')
    }
  }
  return (
    <>
      <Muted>
        In D Launcher sul telefono: Impostazioni → Backup e server di casa, incolla questo link e tocca Collega. Le modifiche fatte qui arrivano
        sul telefono quando torni nel launcher; quelle fatte sul telefono arrivano qui quando esci dal launcher.
      </Muted>
      <div style={{ height: 14 }} />
      <div className="t-bl" style={{ userSelect: 'all', WebkitUserSelect: 'all', wordBreak: 'break-all', color: argb(l.c.Paper) }}>{link}</div>
      <div style={{ height: 14 }} />
      <div className="row" style={{ gap: 10, flexWrap: 'wrap' }}>
        <PillButton text="Copia il link" onClick={copy} />
        <PillButton text="Nuovo link" filled={false} onClick={() => setConfirmReset(true)} />
      </div>
      <div style={{ height: 10 }} />
      <div className="t-lm faint">
        {updatedAt ? `Ultima modifica ${new Date(updatedAt).toLocaleString('it-IT', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })}` : 'Nessun telefono collegato finora'}
        {apps.length > 0 && ` · ${apps.length} app dai telefoni`}
      </div>
      <div style={{ height: 18 }} />
      <Divider />
      <div style={{ height: 14 }} />
      <Label text="Backup" />
      <Muted>Il file contiene tutta la configurazione, chiavi dell'AI e PIN compresi: tienilo al sicuro. Importarlo sostituisce la configurazione di questo account e di tutti i suoi telefoni.</Muted>
      <div style={{ height: 14 }} />
      <div className="row" style={{ gap: 10 }}>
        <PillButton text="Esporta" enabled={!!config} onClick={exportFile} />
        <PillButton text="Importa" filled={false} onClick={() => file.current?.click()} />
      </div>
      <input ref={file} type="file" accept="application/json,.json" hidden onChange={(e) => { const f = e.target.files?.[0]; e.target.value = ''; if (f) void importFile(f) }} />

      <ModalCard open={confirmReset} onDismiss={() => setConfirmReset(false)}>
        <Eyebrow text="Nuovo link" />
        <div style={{ height: 10 }} />
        <div className="t-hm">Scollegare i telefoni?</div>
        <div style={{ height: 10 }} />
        <Muted>Il link attuale smette di funzionare: i telefoni collegati non si sincronizzano più finché non incolli quello nuovo. Usalo se il link è finito in mani sbagliate.</Muted>
        <div style={{ height: 20 }} />
        <div className="row" style={{ gap: 10 }}>
          <PillButton text="Annulla" filled={false} onClick={() => setConfirmReset(false)} style={{ flex: 1 }} />
          <PillButton text="Nuovo link" onClick={async () => {
            try { await resetSync(); toast('Nuovo link pronto') } catch (e) { toast((e as Error).message) }
            setConfirmReset(false)
          }} style={{ flex: 1 }} />
        </div>
      </ModalCard>
    </>
  )
}

function Account({ username }: { username: string }) {
  const l = useLook()
  const [sheet, setSheet] = useState<'password' | 'delete' | null>(null)
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [repeat, setRepeat] = useState('')
  const [error, setError] = useState<string | null>(null)
  const close = () => { setSheet(null); setCurrent(''); setNext(''); setRepeat(''); setError(null) }
  const logout = async () => {
    await api('/api/logout', { method: 'POST' }).catch(() => {})
    location.reload()
  }
  const changePassword = async () => {
    if (next !== repeat) return setError('Le due password non coincidono.')
    try {
      await api('/api/account/password', { method: 'POST', json: { current, password: next } })
      toast('Password cambiata')
      close()
    } catch (e) { setError((e as Error).message) }
  }
  const remove = async () => {
    try {
      await api('/api/account/delete', { method: 'POST', json: { password: current } })
      forgetUser()
      location.reload()
    } catch (e) { setError((e as Error).message) }
  }
  return (
    <>
      <Muted>Sei entrato come {username}</Muted>
      <div style={{ height: 6 }} />
      <NavRow title="Cambia password" subtitle="Serve quella attuale" onClick={() => setSheet('password')} />
      <Divider />
      <NavRow title="Esci" subtitle="La configurazione resta sul server e sui telefoni" onClick={logout} />
      <Divider />
      <NavRow title="Elimina account" subtitle="Toglie la configurazione dal server; i telefoni tengono la loro copia" onClick={() => setSheet('delete')} />

      <ModalCard open={sheet != null} onDismiss={close}>
        <Eyebrow text={sheet === 'delete' ? 'Elimina account' : 'Cambia password'} />
        <div style={{ height: 14 }} />
        <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <FieldBox value={current} onChange={setCurrent} placeholder={sheet === 'delete' ? 'Password' : 'Password attuale'} password autoComplete="current-password" />
          {sheet === 'password' && (
            <>
              <FieldBox value={next} onChange={setNext} placeholder="Nuova password" password autoComplete="new-password" />
              <FieldBox value={repeat} onChange={setRepeat} placeholder="Ripeti la nuova password" password autoComplete="new-password" onEnter={changePassword} />
            </>
          )}
        </div>
        {sheet === 'delete' && <div className="t-bm" style={{ color: argb(l.c.Alert), paddingTop: 12 }}>Non si può annullare: il link dei telefoni smette di funzionare.</div>}
        {error && <div className="t-bm" style={{ color: argb(l.c.Alert), paddingTop: 12 }}>{error}</div>}
        <div style={{ height: 20 }} />
        <div className="row" style={{ gap: 10 }}>
          <PillButton text="Annulla" filled={false} onClick={close} style={{ flex: 1 }} />
          {sheet === 'delete'
            ? <PillButton text="Elimina" enabled={!!current} onClick={remove} style={{ flex: 1 }} />
            : <PillButton text="Cambia" enabled={!!current && !!next} onClick={changePassword} style={{ flex: 1 }} />}
        </div>
      </ModalCard>
    </>
  )
}

function PinSetup({ open, onCancel, onDone }: { open: boolean; onCancel: () => void; onDone: (pin: string) => void }) {
  const [first, setFirst] = useState<string | null>(null)
  const cancel = () => { setFirst(null); onCancel() }
  return (
    <Scrim open={open} onDismiss={cancel}>
      {first == null
        ? <PinPad title="Nuovo PIN" subtitle="Scegli 4 cifre" check={() => true} onDone={setFirst} />
        : <PinPad title="Conferma PIN" subtitle="Ripeti le stesse cifre" check={(pin) => pin === first} onDone={(pin) => { setFirst(null); onDone(pin) }} />}
    </Scrim>
  )
}

// --- AiSetup.kt ---------------------------------------------------------------------------------

const SIGN_UP_URL = 'https://dash.cloudflare.com/sign-up'
const WORKERS_AI_URL = 'https://dash.cloudflare.com/?to=/:account/ai/workers-ai'

const STEPS: [string, string][] = [
  ['Crea un account Cloudflare', "D Launcher usa Cloudflare Workers AI per il riassunto delle notifiche, le risposte rapide e l'agenda illustrata. Il piano gratuito basta per centinaia di richieste al giorno e non chiede la carta di credito. Se hai già un account, vai avanti."],
  ["Copia l'Account ID", "Nella dashboard di Cloudflare apri AI → Workers AI e scegli «Use REST API». In alto c'è l'Account ID: 32 lettere e cifre. Copialo e incollalo qui."],
  ['Crea il token', 'Nella stessa pagina tocca «Create a Workers AI API Token», lascia i permessi proposti (Workers AI: Read e Edit) e conferma. Copia il token che compare: Cloudflare lo mostra una volta sola.'],
  ['Prova e salva', 'Faccio una richiesta di prova a Cloudflare. Le chiavi vanno nella configurazione di questo account, quindi su tutti i suoi telefoni e nei backup che esporti.'],
]

/** La configurazione guidata dell'AI: account, Account ID, token e una richiesta di prova prima di salvare. */
function AiSetup({ open, onClose }: { open: boolean; onClose: () => void }) {
  const l = useLook()
  const p = usePrefs()
  const [step, setStep] = useState(0)
  const [account, setAccount] = useState('')
  const [token, setToken] = useState('')
  const [testing, setTesting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const valid = /^[0-9a-fA-F]{32}$/.test(account.trim())
  const close = () => { setStep(0); setToken(''); setError(null); onClose() }
  // Ogni apertura riparte dall'Account ID già salvato, come rememberSaveable(vm.prefs.cfAccount).
  useEffect(() => { if (open) setAccount(str(p, 'cfAccount')) }, [open]) // eslint-disable-line react-hooks/exhaustive-deps
  const test = async () => {
    setTesting(true)
    setError(null)
    try {
      await api('/api/ai/test', { method: 'POST', json: { account, token } })
      setPrefs({ cfAccount: account.trim(), cfToken: token.trim() })
      toast('Intelligenza artificiale collegata')
      close()
    } catch (e) {
      setError((e as Error).message || 'Prova non riuscita.')
    }
    setTesting(false)
  }
  const openUrl = (url: string) => window.open(url, '_blank', 'noopener')
  return (
    <ModalCard open={open} onDismiss={close}>
      <div style={{ padding: 24 }}>
        <Eyebrow text={`Passo ${step + 1} di ${STEPS.length}`} />
        <div style={{ height: 4 }} />
        <div className="t-hm">{STEPS[step][0]}</div>
        <div style={{ height: 10 }} />
        <Muted>{STEPS[step][1]}</Muted>
        <div style={{ height: 16 }} />
        {step === 0 && <PillButton text="Apri Cloudflare" filled={false} icon="open_in_new" onClick={() => openUrl(SIGN_UP_URL)} />}
        {(step === 1 || step === 2) && (
          <>
            <PillButton text="Apri Workers AI" filled={false} icon="open_in_new" onClick={() => openUrl(WORKERS_AI_URL)} />
            <div style={{ height: 12 }} />
            {step === 1
              ? <FieldBox value={account} onChange={(v) => setAccount(v.trim())} placeholder="Account ID" />
              : <FieldBox value={token} onChange={(v) => setToken(v.trim())} placeholder="Token API" password />}
            {step === 1 && account && !valid && <div className="t-lm" style={{ color: argb(l.c.Alert), paddingTop: 6 }}>L'Account ID è fatto di 32 lettere e cifre.</div>}
          </>
        )}
        {step === 3 && (
          <>
            {testing && <div className="t-bm">Provo la connessione…</div>}
            {error && <div className="t-bm" style={{ color: argb(l.c.Alert) }}>{error}</div>}
          </>
        )}
        <div style={{ height: 20 }} />
        <div className="row" style={{ gap: 10 }}>
          <PillButton text={step === 0 ? 'Annulla' : 'Indietro'} filled={false} enabled={!testing} style={{ flex: 1 }}
            onClick={() => (step === 0 ? close() : (setStep(step - 1), setError(null)))} />
          {step < STEPS.length - 1
            ? <PillButton text="Avanti" style={{ flex: 1 }} enabled={step === 1 ? valid : step === 2 ? !!token.trim() : true} onClick={() => setStep(step + 1)} />
            : <PillButton text="Prova e salva" style={{ flex: 1 }} enabled={!testing} onClick={test} />}
        </div>
      </div>
    </ModalCard>
  )
}

/** Nuovo link per i pulsanti rapidi: nome e indirizzo (LinkDialog in Settings.kt). */
function LinkCard({ onDismiss, onAdd }: { onDismiss: () => void; onAdd: (link: { name: string; url: string }) => void }) {
  const [name, setName] = useState('')
  const [url, setUrl] = useState('')
  const full = linkUrl(url)
  const ok = name.trim() !== '' && full != null
  const add = () => { if (ok) onAdd({ name: name.trim(), url: full }) }
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <div className="t-hm">Nuovo link</div>
      <Muted>Se l'indirizzo è di una PWA installata sul telefono, si apre la PWA; altrimenti il browser.</Muted>
      <FieldBox value={name} onChange={setName} placeholder="Nome" />
      <FieldBox value={url} onChange={(v) => setUrl(v.trim())} placeholder="Indirizzo, ad esempio money.casa.lan" onEnter={add} />
      <div className="row" style={{ gap: 10 }}>
        <PillButton text="Aggiungi" enabled={ok} onClick={add} />
        <PillButton text="Annulla" filled={false} onClick={onDismiss} />
      </div>
    </div>
  )
}
