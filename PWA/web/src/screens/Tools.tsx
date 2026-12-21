import { useState, type ReactNode } from 'react'
import { hiddenApps } from '../lib/config.ts'
import { back } from '../lib/nav.ts'
import { setPref, usePrefs, useStore } from '../lib/store.ts'
import { useLook } from '../lib/theme.ts'
import { backdrop } from '../components/skin.tsx'
import { Divider, FieldBox, Muted, PillButton, Segmented, Toggle } from '../components/ui.tsx'
import { Header } from './Pickers.tsx'

function Tool({ title, children, controls }: { title: string; children: ReactNode; controls: ReactNode }) {
  const look = useLook()
  return (
    <div className="status-pad" style={{ height: '100%', display: 'flex', flexDirection: 'column', ...backdrop(look, true) }}>
      <div style={{ width: '100%', maxWidth: 560, margin: '0 auto' }}>
        <Header title={title} action="Fine" onAction={back} />
        <div style={{ padding: '10px 20px', display: 'grid', gap: 12 }}>{controls}</div>
      </div>
      <div className="scroll nav-pad" style={{ flex: 1 }}>
        <div style={{ maxWidth: 560, margin: '0 auto', padding: '0 20px 36px' }}>{children}</div>
      </div>
    </div>
  )
}

const fold = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

export function Hidden() {
  const apps = useStore(s => s.apps)
  const hidden = hiddenApps(usePrefs())
  const [query, search] = useState('')
  const [only, filter] = useState(0)
  const q = fold(query.trim())
  // Keep packages that no connected device currently reports removable.
  const available = new Map(apps.map(a => [a.pkg, a.label]))
  for (const pkg of hidden) if (!available.has(pkg)) available.set(pkg, pkg)
  const shown = [...available].filter(([pkg, label]) => (!only || hidden.includes(pkg)) && fold(label + ' ' + pkg).includes(q))
  return (
    <Tool title="App nascoste" controls={<>
      <FieldBox value={query} onChange={search} placeholder="Cerca per nome o pacchetto" />
      <Segmented options={['Tutte', 'Nascoste (' + hidden.length + ')']} selected={only} onSelect={filter} />
    </>}>
      <Muted>Attiva un interruttore per nascondere l’app dalla Home e dalla ricerca dei dispositivi sincronizzati con D Launcher 1.64 o successivo. Disattivalo per mostrarla di nuovo.</Muted>
      {shown.length === 0 && <Muted style={{ marginTop: 20 }}>{available.size === 0 ? 'Apri D Launcher su un telefono collegato per caricare le app.' : only && !hidden.length ? 'Nessuna app nascosta' : 'Nessuna app trovata'}</Muted>}
      {shown.map(([pkg, label]) => (
        <div key={pkg} style={{ overflowWrap: 'anywhere' }}>
          <Divider />
          <Toggle title={label} subtitle={(hidden.includes(pkg) ? 'Nascosta' : 'Visibile') + (label === pkg ? '' : ' · ' + pkg)}
            value={hidden.includes(pkg)} onChange={on => setPref('hiddenApps', on ? [...hidden, pkg] : hidden.filter(v => v !== pkg))} />
        </div>
      ))}
    </Tool>
  )
}

const cuts = [1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000, 20000, 50000]
const format = new Intl.NumberFormat('it-IT', { style: 'currency', currency: 'EUR' })
const euro = (cents: number) => format.format(cents / 100)
const label = (cut: number) => cut < 100 ? cut + ' cent' : cut / 100 + ' €'

export function Cash() {
  const user = useStore(s => s.user)
  const key = 'kanso.cash.cuts.' + user
  const [hidden, hide] = useState<number[]>(() => {
    try {
      const stored = JSON.parse(localStorage.getItem(key) || '[]')
      const valid = cuts.filter(c => Array.isArray(stored) && stored.includes(c))
      return valid.length === cuts.length ? [] : valid
    } catch { return [] }
  })
  const [pieces, change] = useState<Record<number, string>>({})
  const [mode, select] = useState(0)
  const visible = cuts.filter(c => !hidden.includes(c))
  const subtotal = (c: number) => c * Number(pieces[c] || 0)
  const total = visible.reduce((n, c) => n + subtotal(c), 0)
  const columns = { display: 'grid', gridTemplateColumns: '1fr minmax(78px, 1fr) 1.5fr', gap: 8, alignItems: 'center', textAlign: 'right' as const }
  return (
    <Tool title="Conta contanti" controls={<>
      <div className="row" style={{ justifyContent: 'space-between', flexWrap: 'wrap' }}>
        <output className="t-hm">{euro(total)}</output>
        <PillButton text="Azzera" filled={false} onClick={() => { if (confirm('Azzerare tutti i pezzi?')) change({}) }} />
      </div>
      <Segmented options={['Conteggio', 'Tagli visibili']} selected={mode} onSelect={select} />
    </>}>
      <Muted>{mode ? 'I tagli nascosti sono esclusi dal totale. Lascia almeno un taglio visibile.' : 'Le quantità restano qui fino alla chiusura del conteggio.'}</Muted>
      {!mode && <div className="t-lm muted" style={{ ...columns, marginTop: 16 }}><span style={{ textAlign: 'left' }}>Taglio</span><span>Pezzi</span><span>Subtotale</span></div>}
      {(mode ? cuts : visible).map(c => (
        <div key={c}>
          <Divider />
          {mode ? (visible.length === 1 && visible[0] === c ? <div className="t-tm">{label(c)} · Ultimo taglio visibile</div> :
            <Toggle title={label(c)} subtitle={c < 500 ? 'Moneta' : 'Banconota'} value={!hidden.includes(c)}
              onChange={on => {
                const next = on ? hidden.filter(n => n !== c) : [...hidden, c]
                hide(next)
                try { localStorage.setItem(key, JSON.stringify(next)) } catch { /* private browsing */ }
              }} />) :
            <div style={columns}>
              <label htmlFor={'cut-' + c} style={{ textAlign: 'left' }}>{label(c)}</label>
              <input id={'cut-' + c} inputMode="numeric" placeholder="0" maxLength={6} value={pieces[c] || ''}
                style={{ width: '100%', padding: '10px 4px', border: '1px solid currentColor', borderRadius: 12, textAlign: 'center' }}
                onChange={e => { if (/^[0-9]{0,6}$/.test(e.target.value)) change({ ...pieces, [c]: e.target.value }) }} />
              <span style={{ fontVariantNumeric: 'tabular-nums', overflowWrap: 'anywhere' }}>{euro(subtotal(c))}</span>
            </div>}
        </div>
      ))}
    </Tool>
  )
}
