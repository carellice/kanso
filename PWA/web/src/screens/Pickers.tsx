import { useMemo, useState } from 'react'
import { motion } from 'framer-motion'
import { hiddenApps, BUILTINS, encodeSlotApps, list, slotApps, SLOTS, type SlotKey } from '../lib/config.ts'
import { back } from '../lib/nav.ts'
import { setPref, usePrefs, useStore } from '../lib/store.ts'
import { argb, useLook } from '../lib/theme.ts'
import { backdrop, skin } from '../components/skin.tsx'
import { AppBadge, FieldBox, Icon, Muted, Pressable, SlotIcon } from '../components/ui.tsx'

// AppPicker e SlotPicker di Overlays.kt e Classic.kt. Le app sono quelle che i telefoni dell'account hanno inviato.

/** normalize() di Search.kt: minuscolo e senza accenti. */
const normalize = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

export function Header({ title, action, onAction, icon }: { title: string; action: string; onAction: () => void; icon?: React.ReactNode }) {
  return (
    <div className="row" style={{ padding: '16px 16px 0 24px', gap: 14 }}>
      {icon}
      <div className="t-hm grow">{title}</div>
      <Pressable onClick={onAction} style={{ padding: 12, borderRadius: 9999 }}><span className="t-ll">{action}</span></Pressable>
    </div>
  )
}

function Row({ label, detail, leading, checked, onClick, index }: { label: string; detail?: string; leading: React.ReactNode; checked?: boolean; onClick: () => void; index: number }) {
  const l = useLook()
  return (
    <motion.div layout="position" initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ delay: Math.min(index, 12) * 0.015 }}>
      <Pressable scale={0.98} onClick={onClick} className="row" style={{ padding: '10px 8px', borderRadius: 20, gap: 16 }}>
        {leading}
        <div className="grow">
          <div className="t-tm">{label}</div>
          {detail && <div className="t-lm muted">{detail}</div>}
        </div>
        {checked && <Icon name="check" size={22} color={argb(l.c.Shu)} />}
      </Pressable>
    </motion.div>
  )
}

const NoApps = () => (
  <Muted style={{ padding: '12px 24px' }}>
    Nessuna app: apri D Launcher su un telefono collegato a questo account (con la versione che invia l'elenco delle app) e torna qui.
  </Muted>
)

export type PickerKind = 'quick' | 'lock' | 'work'
const PICKERS: Record<PickerKind, { key: string; title: string }> = {
  quick: { key: 'quickApps', title: 'Pulsante rapido' },
  lock: { key: 'lockedApps', title: "Blocca un'app" },
  work: { key: 'workTiles', title: 'Aggiungi a Lavoro' },
}

/** Elenco di tutte le app per aggiungerne una ai pulsanti rapidi, alle app bloccate o alla scheda Lavoro. */
export function AppPicker({ kind }: { kind: PickerKind }) {
  const l = useLook()
  const apps = useStore((s) => s.apps)
  const prefs = usePrefs()
  const { key, title } = PICKERS[kind]
  const chosen = list(prefs, key)
  const [query, setQuery] = useState('')
  const shown = apps.filter((a) => !chosen.includes(a.pkg) && !hiddenApps(prefs).includes(a.pkg) && (!query.trim() || normalize(a.label).includes(normalize(query.trim()))))
  return (
    <div className="status-pad" style={{ height: '100%', display: 'flex', flexDirection: 'column', ...backdrop(l, true) }}>
      <Header title={title} action="Chiudi" onAction={back} />
      <div style={{ padding: '12px 20px' }}><FieldBox value={query} onChange={setQuery} placeholder="Filtra le app" /></div>
      <div className="scroll nav-pad" style={{ flex: 1, padding: '0 16px 40px' }}>
        {apps.length === 0 && <NoApps />}
        {shown.map((a, i) => (
          <Row key={a.pkg} index={i} label={a.label} detail={a.category} leading={<AppBadge label={a.label} />}
            onClick={() => { setPref(key, [...chosen, a.pkg].filter((x, j, all) => all.indexOf(x) === j).join(',')); back() }} />
        ))}
      </div>
    </div>
  )
}

/** I dodici slot della Home: un tocco apre la scelta delle app dello slot. */
export function SlotList({ onOpen }: { onOpen: (slot: SlotKey) => void }) {
  const l = useLook()
  const apps = useStore((s) => s.apps)
  const prefs = usePrefs()
  const chosen = slotApps(prefs)
  const name = (pkg: string) => BUILTINS.find((b) => b.id === pkg)?.title ?? apps.find((a) => a.pkg === pkg)?.label ?? pkg
  return (
    <div className="status-pad" style={{ height: '100%', display: 'flex', flexDirection: 'column', ...backdrop(l, true) }}>
      <Header title="Riquadri della Home" action="Fine" onAction={back} />
      <Muted style={{ padding: '4px 24px 12px' }}>Ogni riquadro apre l'app scelta; con più app mostra l'elenco. Se un’app manca, D Launcher usa quella locale equivalente, quando disponibile. Uno spazio lasciato vuoto resta vuoto.</Muted>
      <div className="scroll nav-pad" style={{ flex: 1, padding: '0 16px 40px' }}>
        {SLOTS.map(([key, title], i) => {
          const pkgs = chosen[key]?.filter(pkg => !hiddenApps(prefs).includes(pkg))
          return (
            <Row key={key} index={i} label={title}
              detail={pkgs == null ? 'Predefinita sul dispositivo' : pkgs.length === 0 ? 'Nessuna app' : pkgs.map(name).join(', ')}
              leading={<div style={{ width: 40, height: 40, display: 'flex', alignItems: 'center', justifyContent: 'center', ...skin(l, { radius: 11, elevation: 2 }) }}><SlotIcon slot={key} size={25} /></div>}
              onClick={() => onOpen(key)} />
          )
        })}
      </div>
    </div>
  )
}

/** Le app di uno slot: in cima quelle già scelte all'apertura, che non si spostano mentre si tocca. */
export function SlotPicker({ slot }: { slot: SlotKey }) {
  const l = useLook()
  const apps = useStore((s) => s.apps)
  const prefs = usePrefs()
  const initial = useMemo(() => slotApps(prefs)[slot] ?? [], [slot]) // eslint-disable-line react-hooks/exhaustive-deps
  const [chosen, setChosen] = useState<string[]>(initial)
  const [query, setQuery] = useState('')
  const title = SLOTS.find(([k]) => k === slot)![1]
  const entries = useMemo(() => {
    const q = normalize(query.trim())
    const all = [...BUILTINS.filter((b) => b.slot === slot).map((b) => ({ pkg: b.id, label: b.title, category: '' })), ...apps]
    // Le app scelte ma non più viste sui telefoni restano in elenco, col nome del pacchetto.
    for (const pkg of initial) if (!all.some((a) => a.pkg === pkg)) all.push({ pkg, label: pkg, category: '' })
    return all.filter((a) => !hiddenApps(prefs).includes(a.pkg) && (!q || normalize(a.label).includes(q)))
      .sort((a, b) => (initial.includes(a.pkg) ? initial.indexOf(a.pkg) : 1e9) - (initial.includes(b.pkg) ? initial.indexOf(b.pkg) : 1e9))
  }, [apps, query, initial, slot, prefs])
  const save = (pkgs: string[] | null) => {
    const m = slotApps(prefs)
    if (pkgs == null) delete m[slot]
    else m[slot] = pkgs
    setPref('slotApps', encodeSlotApps(m))
    back()
  }
  return (
    <div className="status-pad" style={{ height: '100%', display: 'flex', flexDirection: 'column', ...backdrop(l, true) }}>
      <Header title={title} action="Fine" onAction={() => save(chosen)} icon={<SlotIcon slot={slot} size={36} />} />
      <Muted style={{ padding: '4px 24px' }}>Con un'app lo slot la apre subito; con più app mostra l'elenco.</Muted>
      <div style={{ padding: '12px 20px' }}><FieldBox value={query} onChange={setQuery} placeholder="Filtra le app" /></div>
      <div className="scroll" style={{ flex: 1, padding: '0 16px 16px' }}>
        {apps.length === 0 && <NoApps />}
        {entries.map((a, i) => {
          const on = chosen.includes(a.pkg)
          const builtin = BUILTINS.find((b) => b.id === a.pkg)
          return (
            <Row key={a.pkg} index={i} label={a.label} checked={on}
              leading={builtin
                ? <div style={{ width: 40, height: 40, display: 'flex', alignItems: 'center', justifyContent: 'center', ...skin(l, { radius: 11, elevation: 2 }) }}><SlotIcon slot={builtin.slot} size={25} /></div>
                : <AppBadge label={a.label} />}
              onClick={() => setChosen(on ? chosen.filter((x) => x !== a.pkg) : [...chosen, a.pkg])} />
          )
        })}
      </div>
      <div className="nav-pad" style={{ display: 'flex', justifyContent: 'center', paddingBottom: 16 }}>
        <Pressable onClick={() => save(null)} style={{ padding: 12, borderRadius: 9999 }}><span className="t-ll muted">Ripristina le app predefinite</span></Pressable>
      </div>
    </div>
  )
}
