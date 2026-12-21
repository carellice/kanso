import { useState, type ReactNode } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { api } from '../lib/api.ts'
import {
  bool, hiddenApps, epochDate, encodeShifts, hhmm, list, num, shifts as readShifts, shiftText, str, todayEpochDay, WORK_MODES,
  type Prefs, type Shift, type WorkMode,
} from '../lib/config.ts'
import { navigate } from '../lib/nav.ts'
import { setPref, setPrefs, useStore } from '../lib/store.ts'
import { argb, tween, useLook } from '../lib/theme.ts'
import { skin } from '../components/skin.tsx'
import {
  AppBadge, Divider, Eyebrow, FieldBox, Icon, IconCircle, ModalCard, Muted, NavRow, Note, PillButton, Pressable, Segmented, Toggle,
} from '../components/ui.tsx'

// Le parti delle Impostazioni che vivono in altri file del telefono: Extras.kt (squadra, meteo) e Work.kt.

/** Una riga di risultato: icona o stemma, nome e dettaglio; un tocco la sceglie. */
export function PickRow({ title, detail, leading, onClick }: { title: string; detail: string; leading: ReactNode; onClick?: () => void }) {
  return (
    <Pressable scale={0.98} onClick={onClick} className="row" style={{ padding: '8px 0', borderRadius: 14, gap: 14 }}>
      {leading}
      <div className="grow">
        <div className="t-tm">{title}</div>
        {detail && <div className="t-bm muted">{detail}</div>}
      </div>
    </Pressable>
  )
}

/** Cerca per nome con un campo e il tasto Cerca; mostra i risultati da scegliere, o un messaggio. */
function SearchPick<T>({ placeholder, search, row, onPick }: {
  placeholder: string; search: (q: string) => Promise<T[]>; row: (item: T, pick: () => void) => ReactNode; onPick: (item: T) => void
}) {
  const l = useLook()
  const [query, setQuery] = useState('')
  const [results, setResults] = useState<T[] | null>(null)
  const [busy, setBusy] = useState(false)
  const [failed, setFailed] = useState(false)
  const go = async () => {
    if (!query.trim() || busy) return
    setBusy(true)
    try {
      setResults(await search(query))
      setFailed(false)
    } catch {
      setResults(null)
      setFailed(true)
    }
    setBusy(false)
  }
  return (
    <>
      <div className="row" style={{ gap: 10 }}>
        <div className="grow"><FieldBox value={query} onChange={setQuery} placeholder={placeholder} onEnter={go} /></div>
        <PillButton text={busy ? '…' : 'Cerca'} enabled={!!query.trim() && !busy} onClick={go} />
      </div>
      {failed && <div className="t-bm" style={{ color: argb(l.c.Alert), paddingTop: 8 }}>Ricerca non riuscita: controlla la connessione.</div>}
      {results && (
        <>
          <div style={{ height: 6 }} />
          {results.length === 0 && <Muted>Nessun risultato. Prova a scrivere il nome per intero.</Muted>}
          {results.map((item, i) => <div key={i}>{row(item, () => { onPick(item); setResults(null); setQuery('') })}</div>)}
        </>
      )}
    </>
  )
}

function TeamBadge({ url, size }: { url: string; size: number }) {
  const l = useLook()
  const [broken, setBroken] = useState(false)
  return (
    <div style={{ width: size, height: size, flex: 'none', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
      {url && !broken ? <img src={`${url}/small`} width={size} height={size} alt="" onError={() => setBroken(true)} style={{ objectFit: 'contain' }} />
        : <span style={{ fontSize: size * 0.6, color: argb(l.c.Muted) }}>⚽</span>}
    </div>
  )
}

type Team = { id: string; name: string; league: string; badge: string }
type Place = { name: string; region: string; lat: number; lon: number }

export function TeamSettings({ p }: { p: Prefs }) {
  const teamId = str(p, 'teamId')
  return (
    <>
      <Toggle title="Partite nell'agenda"
        subtitle={teamId ? "Le prossime due in cima all'agenda, col risultato in diretta; un tocco apre la scheda della squadra" : 'Prima scegli la squadra qui sotto'}
        value={bool(p, 'showTeam', false)} onChange={(v) => setPref('showTeam', v)} />
      {bool(p, 'showTeam', false) && (
        <Toggle title="Nel giorno della partita"
          subtitle="Tutte quelle di questo mese e del prossimo, tra gli impegni del loro giorno, invece che in cima all'agenda"
          value={bool(p, 'teamInDay', false)} onChange={(v) => setPref('teamInDay', v)} />
      )}
      <div style={{ height: 8 }} />
      {teamId && (
        <>
          <PickRow title={str(p, 'teamName')} detail="La tua squadra" leading={<TeamBadge url={str(p, 'teamBadge')} size={36} />} />
          <div style={{ height: 6 }} />
        </>
      )}
      <SearchPick<Team>
        placeholder={teamId ? 'Cambia squadra' : 'Nome della squadra'}
        search={(q) => api<Team[]>(`/api/teams?q=${encodeURIComponent(q)}`)}
        row={(t, pick) => <PickRow title={t.name} detail={t.league} leading={<TeamBadge url={t.badge} size={36} />} onClick={pick} />}
        onPick={(t) => setPrefs({ teamId: t.id, teamName: t.name, teamBadge: t.badge, showTeam: true })}
      />
      <div style={{ height: 8 }} />
      <Note>Dati di TheSportsDB: parte solo il nome cercato.</Note>
    </>
  )
}

export function WeatherSettings({ p }: { p: Prefs }) {
  const l = useLook()
  const auto = bool(p, 'weatherAuto', true)
  const place = str(p, 'weatherPlace')
  return (
    <>
      <Toggle title="Meteo accanto all'ora"
        subtitle={bool(p, 'showClock', false) ? "Icona e gradi di adesso, piccoli, a destra dell'orologio" : "Icona e gradi a destra dell'orologio: accendi anche «Mostra l'orologio»"}
        value={bool(p, 'showWeather', false)} onChange={(v) => setPref('showWeather', v)} />
      <div style={{ height: 8 }} />
      <Segmented options={['Posizione attuale', 'Città fissa']} selected={auto ? 0 : 1} onSelect={(i) => setPref('weatherAuto', i === 0)} />
      <div style={{ height: 10 }} />
      {auto ? <Muted>Usa la posizione approssimata del telefono, chiesta solo per il meteo.</Muted> : (
        <>
          {place && <div className="t-tm" style={{ paddingBottom: 8 }}>Città: {place}</div>}
          <SearchPick<Place>
            placeholder={place ? 'Cambia città' : 'Nome della città'}
            search={(q) => api<Place[]>(`/api/places?q=${encodeURIComponent(q)}`)}
            row={(pl, pick) => <PickRow title={pl.name} detail={pl.region} onClick={pick}
              leading={<div style={{ width: 36, height: 36, display: 'flex', alignItems: 'center', justifyContent: 'center' }}><Icon name="wb_sunny" color={argb(l.c.Muted)} /></div>} />}
            // Prefs.saveWeatherPlace salva le coordinate come testo (toString di Double).
            onPick={(pl) => setPrefs({ weatherPlace: pl.name, weatherLat: String(pl.lat), weatherLon: String(pl.lon) })}
          />
        </>
      )}
      <div style={{ height: 8 }} />
      <Note>Dati di Open-Meteo: partono solo le coordinate, arrotondate.</Note>
    </>
  )
}

// --- Lavoro (Work.kt) --------------------------------------------------------------------------

function TimeChip({ label, minutes, onClick }: { label: string; minutes: number; onClick: () => void }) {
  const l = useLook()
  return (
    <Pressable scale={0.97} onClick={onClick} style={{ flex: 1, padding: '12px 16px', ...skin(l, { radius: 18, color: l.c.Surface, inset: true }) }}>
      <div className="t-lm muted">{label}</div>
      <div className="t-tl">{hhmm(minutes)}</div>
    </Pressable>
  )
}

/** Scelta di un orario con i campi ore e minuti (TimeInput di Material 3). */
function TimePick({ title, minutes, onCancel, onPick }: { title: string; minutes: number; onCancel: () => void; onPick: (m: number) => void }) {
  const l = useLook()
  const [h, setH] = useState(String(Math.floor(minutes / 60) % 24).padStart(2, '0'))
  const [m, setM] = useState(String(minutes % 60).padStart(2, '0'))
  const hv = Number(h)
  const mv = Number(m)
  const ok = /^\d{1,2}$/.test(h) && /^\d{1,2}$/.test(m) && hv < 24 && mv < 60
  const field = (v: string, set: (s: string) => void, label: string) => (
    <div style={{ flex: 1 }}>
      <div style={{ height: 72, display: 'flex', alignItems: 'center', ...skin(l, { radius: 18, color: l.c.SurfaceHigh, inset: true }) }}>
        <input className="t-hm" inputMode="numeric" maxLength={2} value={v} onChange={(e) => set(e.target.value.replace(/\D/g, ''))}
          onFocus={(e) => e.target.select()} style={{ textAlign: 'center', fontSize: 40 }} aria-label={label} />
      </div>
      <div className="t-lm muted" style={{ paddingTop: 6 }}>{label}</div>
    </div>
  )
  return (
    <div>
      <Eyebrow text={title} />
      <div style={{ height: 16 }} />
      <div className="row" style={{ gap: 10, alignItems: 'flex-start' }}>
        {field(h, setH, 'Ora')}
        <div className="t-hm" style={{ lineHeight: '72px' }}>:</div>
        {field(m, setM, 'Minuti')}
      </div>
      <div style={{ height: 16 }} />
      <div className="row" style={{ gap: 10 }}>
        <PillButton text="Annulla" filled={false} onClick={onCancel} style={{ flex: 1 }} />
        <PillButton text="Fatto" enabled={ok} onClick={() => onPick(hv * 60 + mv)} style={{ flex: 1 }} />
      </div>
    </div>
  )
}

const DAY_NAMES = ['domenica', 'lunedì', 'martedì', 'mercoledì', 'giovedì', 'venerdì', 'sabato']
const MONTHS = ['gennaio', 'febbraio', 'marzo', 'aprile', 'maggio', 'giugno', 'luglio', 'agosto', 'settembre', 'ottobre', 'novembre', 'dicembre']
const cap = (s: string) => s[0].toUpperCase() + s.slice(1)

/** Impostazioni: orario fisso o turni della settimana, e le app della scheda Lavoro. */
export function WorkSettings({ p }: { p: Prefs }) {
  const l = useLook()
  const apps = useStore((s) => s.apps)
  const mode = (WORK_MODES.some(([m]) => m === str(p, 'workMode')) ? str(p, 'workMode') : 'NONE') as WorkMode
  const days = num(p, 'workDays', 0b0011111)
  const fixed: Shift = { start: num(p, 'workStart', 9 * 60), end: num(p, 'workEnd', 18 * 60) }
  const shifts = readShifts(p)
  const [picking, setPicking] = useState<'start' | 'end' | null>(null)
  const [shiftDay, setShiftDay] = useState<number | null>(null)
  const [week, setWeek] = useState(0)
  const today = todayEpochDay()
  // Il lunedì della settimana scelta: epochDay 0 (1/1/1970) era un giovedì.
  const monday = today - ((today + 3) % 7) + week * 7
  const mondayDate = epochDate(monday)
  const workTiles = list(p, 'workTiles').filter(pkg => !hiddenApps(p).includes(pkg))
  const label = (pkg: string) => apps.find((a) => a.pkg === pkg)?.label ?? pkg
  const reveal = (key: string, children: ReactNode) => (
    <motion.div key={key} initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }} transition={tween(300)} style={{ overflow: 'hidden' }}>
      {children}
    </motion.div>
  )
  return (
    <>
      <Muted>In orario di lavoro la Home mostra Personale | Lavoro, e le app di lavoro si aprono senza attrito.</Muted>
      <div style={{ height: 14 }} />
      <Segmented options={WORK_MODES.map(([, t]) => t)} selected={WORK_MODES.findIndex(([m]) => m === mode)} onSelect={(i) => setPref('workMode', WORK_MODES[i][0])} />
      <AnimatePresence initial={false}>
        {mode === 'FIXED' && reveal('fixed', (
          <>
            <div style={{ height: 16 }} />
            <div className="row" style={{ justifyContent: 'space-between' }}>
              {['L', 'M', 'M', 'G', 'V', 'S', 'D'].map((d, i) => {
                const on = (days & (1 << i)) !== 0
                return (
                  <Pressable key={i} onClick={() => setPref('workDays', days ^ (1 << i))} style={{
                    width: 38, height: 38, borderRadius: 9999, display: 'flex', alignItems: 'center', justifyContent: 'center',
                    ...(on ? { background: argb(l.metro || l.nothing ? l.c.Shu : l.c.Paper) } : { border: `1px solid ${argb(l.c.SurfaceHigher)}` }),
                  }}>
                    <span className="t-ll" style={{ color: argb(on && !l.metro && !l.nothing ? l.c.Ink : l.c.Paper) }}>{d}</span>
                  </Pressable>
                )
              })}
            </div>
            <div style={{ height: 12 }} />
            <div className="row" style={{ gap: 10 }}>
              <TimeChip label="Inizio" minutes={fixed.start} onClick={() => setPicking('start')} />
              <TimeChip label="Fine" minutes={fixed.end} onClick={() => setPicking('end')} />
            </div>
          </>
        ))}
        {mode === 'SHIFTS' && reveal('shifts', (
          <>
            <div style={{ height: 16 }} />
            <div className="row">
              <IconCircle icon="chevron_left" label="Settimana prima" onClick={() => setWeek(week - 1)} />
              <div className="t-tm grow" style={{ textAlign: 'center' }}>
                {week === 0 ? 'Questa settimana' : week === 1 ? 'Prossima settimana' : `Dal ${mondayDate.getDate()} ${MONTHS[mondayDate.getMonth()].slice(0, 3)}`}
              </div>
              <IconCircle icon="chevron_right" label="Settimana dopo" onClick={() => setWeek(week + 1)} />
            </div>
            <div style={{ height: 8 }} />
            {[0, 1, 2, 3, 4, 5, 6].map((i) => {
              const day = monday + i
              const date = epochDate(day)
              const shift = shifts.get(day)
              return (
                <Pressable key={day} scale={0.98} onClick={() => setShiftDay(day)} className="row" style={{ padding: '10px 0', borderRadius: 14 }}>
                  <div className="t-tm grow" style={{ color: argb(day === today ? l.c.Shu : l.c.Paper) }}>{cap(DAY_NAMES[date.getDay()])} {date.getDate()}</div>
                  <div className="t-bl" style={{ color: argb(shift ? l.c.Paper : l.c.Faint) }}>{shift ? shiftText(shift) : 'Riposo'}</div>
                </Pressable>
              )
            })}
            <Note>Imposta i turni ogni settimana: i giorni senza turno sono di riposo.</Note>
          </>
        ))}
        {mode !== 'NONE' && reveal('apps', (
          <>
            <div style={{ height: 8 }} />
            {workTiles.map((pkg) => (
              <div key={pkg}>
                <AppRow label={label(pkg)} onRemove={() => setPref('workTiles', list(p, 'workTiles').filter((x) => x !== pkg).join(','))} />
                <Divider />
              </div>
            ))}
            <NavRow title="Aggiungi un'app di lavoro" subtitle={`${workTiles.length} app nella scheda Lavoro della Home`} onClick={() => navigate('picker', { kind: 'work' })} />
          </>
        ))}
      </AnimatePresence>

      <ModalCard open={picking != null} onDismiss={() => setPicking(null)}>
        {picking && (
          <TimePick title={picking === 'start' ? 'Inizio' : 'Fine'} minutes={picking === 'start' ? fixed.start : fixed.end} onCancel={() => setPicking(null)}
            onPick={(m) => { setPref(picking === 'start' ? 'workStart' : 'workEnd', m); setPicking(null) }} />
        )}
      </ModalCard>
      <ModalCard open={shiftDay != null} onDismiss={() => setShiftDay(null)}>
        {shiftDay != null && <ShiftCard day={shiftDay} shifts={shifts} onDismiss={() => setShiftDay(null)} />}
      </ModalCard>
    </>
  )
}

/** Il turno di un giorno: inizio e fine, oppure riposo. Si parte dal turno già scelto o dall'ultimo dei giorni prima. */
function ShiftCard({ day, shifts, onDismiss }: { day: number; shifts: Map<number, Shift>; onDismiss: () => void }) {
  const l = useLook()
  const initial = shifts.get(day) ?? [1, 2, 3, 4, 5, 6, 7].map((d) => shifts.get(day - d)).find(Boolean) ?? { start: 9 * 60, end: 17 * 60 }
  const [shift, setShift] = useState<Shift>(initial)
  const [picking, setPicking] = useState<0 | 1 | null>(null)
  const date = epochDate(day)
  const save = (s: Shift | null) => {
    const next = new Map(shifts)
    if (s) next.set(day, s)
    else next.delete(day)
    setPref('shifts', encodeShifts(next))
    onDismiss()
  }
  if (picking != null) {
    return <TimePick title={picking === 0 ? 'Inizio' : 'Fine'} minutes={picking === 0 ? shift.start : shift.end} onCancel={() => setPicking(null)}
      onPick={(m) => { setShift(picking === 0 ? { ...shift, start: m } : { ...shift, end: m }); setPicking(null) }} />
  }
  return (
    <div>
      <Eyebrow text={`${DAY_NAMES[date.getDay()]} ${date.getDate()} ${MONTHS[date.getMonth()]}`} />
      <div style={{ height: 16 }} />
      <div className="row" style={{ gap: 10 }}>
        <TimeChip label="Inizio" minutes={shift.start} onClick={() => setPicking(0)} />
        <TimeChip label="Fine" minutes={shift.end} onClick={() => setPicking(1)} />
      </div>
      {shift.end <= shift.start && <div className="t-lm" style={{ color: argb(l.c.Muted), paddingTop: 8 }}>Finisce il giorno dopo.</div>}
      <div style={{ height: 16 }} />
      <div className="row" style={{ gap: 10 }}>
        <PillButton text="Riposo" filled={false} onClick={() => save(null)} style={{ flex: 1 }} />
        <PillButton text="Salva" onClick={() => save(shift)} style={{ flex: 1 }} />
      </div>
    </div>
  )
}

/** Un'app scelta (pulsanti rapidi, blocco, lavoro): l'iniziale, il nome e «Togli». */
export function AppRow({ label, onRemove, circle, detail }: { label: string; onRemove: () => void; circle?: boolean; detail?: string }) {
  const l = useLook()
  return (
    <div className="row" style={{ padding: '6px 0', gap: 14 }}>
      {circle ? (
        <div style={{ width: 40, height: 40, display: 'flex', alignItems: 'center', justifyContent: 'center', ...skin(l, { circle: true, elevation: 2 }) }}>
          <span className="t-tm">{(label.trim()[0] ?? '?').toUpperCase()}</span>
        </div>
      ) : <AppBadge label={label} />}
      {detail ? (
        <div className="grow" style={{ minWidth: 0 }}>
          <div className="t-tm">{label}</div>
          <div className="t-lm muted" style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{detail}</div>
        </div>
      ) : <div className="t-tm grow">{label}</div>}
      <Pressable onClick={onRemove} style={{ padding: 10, borderRadius: 9999 }}>
        <span className="t-ll" style={{ color: argb(l.c.Alert) }}>Togli</span>
      </Pressable>
    </div>
  )
}
