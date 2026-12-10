import { useEffect, useLayoutEffect, useRef, useState, type CSSProperties, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { animate, AnimatePresence, motion, useMotionValue } from 'framer-motion'
import { uiIcons } from '../lib/icons.gen.ts'
import { argb, caseOf, DF, press, Reveal, soft, spring, tween, useLook, type Look } from '../lib/theme.ts'
import { brass, Groove, gold, knob, skin, Stitch } from './skin.tsx'

// I componenti di Components.kt, Settings.kt e Overlays.kt, uno per uno.

export function Icon({ name, size = 24, color }: { name: keyof typeof uiIcons; size?: number; color?: string }) {
  return <svg viewBox="0 0 24 24" width={size} height={size} fill={color ?? 'currentColor'} style={{ flex: 'none', display: 'block' }} dangerouslySetInnerHTML={{ __html: uiIcons[name] }} />
}

/** Modifier.pressable: un leggero affondamento a molla, come un tasto vero. Metro: il tilt di Windows Phone. */
export function Pressable({ scale = 0.94, onClick, style, className, children, disabled }: {
  scale?: number; onClick?: () => void; style?: CSSProperties; className?: string; children?: ReactNode; disabled?: boolean
}) {
  const l = useLook()
  const [down, setDown] = useState(false)
  const on = down && !disabled
  return (
    <motion.div
      className={className}
      role="button"
      style={{ cursor: disabled ? 'default' : 'pointer', transformPerspective: 600, ...style }}
      animate={{ scale: on ? scale : 1, rotateX: on && l.metro ? 9 : 0 }}
      transition={{ scale: press(l), rotateX: tween(on ? 90 : 220) }}
      onPointerDown={() => setDown(true)}
      onPointerUp={() => setDown(false)}
      onPointerLeave={() => setDown(false)}
      onPointerCancel={() => setDown(false)}
      onClick={disabled ? undefined : onClick}
    >
      {children}
    </motion.div>
  )
}

export const Eyebrow = ({ text }: { text: string }) => {
  const l = useLook()
  return <div className="t-ls" style={{ color: argb(l.dueffe ? l.c.Shu : l.c.Muted) }}>{text.toUpperCase()}</div>
}

/** Dueffe: il titolo con la sottolineatura in oro forte, che si traccia all'entrata. */
function GoldUnderlined({ title }: { title: string }) {
  return (
    <div className="t-hl" style={{ position: 'relative', display: 'inline-block', paddingBottom: 6 }}>
      {title}
      <svg style={{ position: 'absolute', left: 0, bottom: -4, width: '62%', height: 10, overflow: 'visible' }} viewBox="0 0 100 10" preserveAspectRatio="none">
        <motion.path d="M0 3 Q50 7 100 1" fill="none" stroke={argb(DF.PrimaryStrong)} strokeWidth={2.6} strokeLinecap="round" vectorEffect="non-scaling-stroke"
          initial={{ pathLength: 0 }} animate={{ pathLength: 1 }} transition={tween(720, Reveal, 260)} />
      </svg>
    </div>
  )
}

export function PageHeader({ eyebrow, title, trailing }: { eyebrow: string; title: string; trailing?: ReactNode }) {
  const l = useLook()
  return (
    <div className="row" style={{ padding: '28px 4px 20px', alignItems: 'flex-end' }}>
      <div className="grow">
        <Eyebrow text={eyebrow} />
        <div style={{ height: 6 }} />
        {l.metro ? <div className="t-hl" style={{ whiteSpace: 'nowrap', overflow: 'hidden' }}>{title.toLowerCase()}</div>
          : l.dueffe ? <GoldUnderlined title={title} /> : <div className="t-hl">{title}</div>}
      </div>
      {trailing}
    </div>
  )
}

export function KCard({ children, style }: { children: ReactNode; style?: CSSProperties }) {
  const l = useLook()
  const r = l.dueffe ? 26 : 28
  return (
    <div style={{ position: 'relative', ...skin(l, { radius: r, color: l.dueffe ? l.c.SurfaceHigh : l.c.Surface }), padding: l.dueffe ? 18 : 22, ...style }}>
      <Stitch l={l} inset={7} corner={28} />
      <div style={{ position: 'relative' }}>{children}</div>
    </div>
  )
}

export function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <KCard>
      <Eyebrow text={title} />
      <div style={{ height: 14 }} />
      {children}
    </KCard>
  )
}

export const Label = ({ text }: { text: string }) => <div className="t-tm" style={{ marginBottom: 10 }}>{text}</div>
export const Muted = ({ children, style }: { children: ReactNode; style?: CSSProperties }) => <div className="t-bm muted" style={style}>{children}</div>
export const Note = ({ children }: { children: ReactNode }) => <div className="t-lm faint">{children}</div>
export const Divider = () => <Groove l={useLook()} />

export function PillButton({ text, filled = true, enabled = true, icon, onClick, style }: {
  text: string; filled?: boolean; enabled?: boolean; icon?: keyof typeof uiIcons; onClick: () => void; style?: CSSProperties
}) {
  const l = useLook()
  const bg = filled ? (l.metro ? l.c.Shu : l.c.Paper) : l.nothing ? 0 : l.dueffe ? l.c.Surface : l.c.SurfaceHigh
  const fg = l.dueffe && filled ? DF.OnPrimary : filled && !l.metro ? l.c.Ink : l.c.Paper
  const shape: CSSProperties =
    l.metro ? (filled ? { background: argb(bg) } : { border: `2px solid ${argb(l.c.Paper)}` })
      : l.nothing ? (filled ? { borderRadius: 9999, background: argb(bg) } : { borderRadius: 9999, border: `1px solid ${argb(l.c.SurfaceHigher)}` })
        : l.dueffe ? (filled ? gold(l, 18) : { borderRadius: 18, background: argb(bg), border: `1px solid ${argb(DF.lineStrong(l.light))}` })
          : !l.skeuo ? { borderRadius: 9999, background: argb(bg) }
            : filled ? brass() : skin(l, { circle: true, color: bg, elevation: 3 })
  return (
    <motion.div animate={{ opacity: enabled ? 1 : 0.35 }} transition={tween(300)} style={{ display: 'inline-flex', ...style }}>
      <Pressable scale={l.dueffe ? 0.95 : 0.94} disabled={!enabled} onClick={onClick} style={{
        ...shape, flex: 1, display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 8,
        padding: l.dueffe ? '14px 18px' : '15px 22px', color: argb(fg),
      }}>
        {icon && <Icon name={icon} size={18} />}
        {/* Sull'ottone le lettere sono incise: ombra chiara sotto invece che scura. */}
        <span className="t-ll" style={{ textAlign: 'center', ...(l.skeuo && filled ? { textShadow: '0 0.55px 0 rgba(255,255,255,.6)' } : {}) }}>{caseOf(l, text)}</span>
      </Pressable>
    </motion.div>
  )
}

export function IconCircle({ icon, label, onClick }: { icon: keyof typeof uiIcons; label: string; onClick: () => void }) {
  const l = useLook()
  return (
    <Pressable onClick={onClick} style={{
      width: 44, height: 44, flex: 'none', display: 'flex', alignItems: 'center', justifyContent: 'center',
      ...(l.metro ? { border: `2px solid ${argb(l.c.Paper)}`, borderRadius: 9999 } : skin(l, { circle: true, elevation: 3 })),
    }}>
      <span aria-label={label}><Icon name={icon} size={20} color={argb(l.c.Paper)} /></span>
    </Pressable>
  )
}

/** Row_ di Settings.kt: titolo, sottotitolo e la freccia, oppure il segno di fatto. */
export function NavRow({ title, subtitle, done, onClick }: { title: string; subtitle: string; done?: boolean; onClick: () => void }) {
  const l = useLook()
  return (
    <Pressable scale={0.98} onClick={onClick} className="row" style={{ padding: '10px 0', borderRadius: 14 }}>
      <div className="grow">
        <div className="t-tm">{title}</div>
        {subtitle && <div className="t-bm muted">{subtitle}</div>}
      </div>
      {done ? (
        <div style={{ width: 26, height: 26, borderRadius: 9999, background: argb(l.c.Matcha, 0.18), display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
          <Icon name="check" size={16} color={argb(l.c.Matcha)} />
        </div>
      ) : <Icon name="chevron_right" color={argb(l.c.Muted)} />}
    </Pressable>
  )
}

/** Toggle di Settings.kt, con l'interruttore di ogni stile. */
export function Toggle({ title, subtitle, value, onChange }: { title: string; subtitle: string; value: boolean; onChange: (v: boolean) => void }) {
  const l = useLook()
  const t = press(l)
  const color = tween(250)
  let control: ReactNode
  if (l.metro) {
    // Metro: binario rettangolare bordato, riempito d'accento, e un cursore bianco.
    control = (
      <div style={{ position: 'relative', width: 54, height: 26, flex: 'none' }}>
        <div style={{ position: 'absolute', inset: 0, border: `2px solid ${argb(l.c.Paper)}`, padding: 5 }}>
          <motion.div style={{ width: '100%', height: '100%' }} animate={{ backgroundColor: argb(value ? l.c.Shu : l.c.Ink) }} transition={tween(200)} />
        </div>
        <motion.div style={{ position: 'absolute', top: 0, width: 12, height: '100%', background: argb(l.c.Paper) }} animate={{ x: value ? 42 : 0 }} transition={t} />
      </div>
    )
  } else if (l.skeuo) {
    // Levetta: binario incassato che si colora, pomello di metallo che scorre.
    control = (
      <motion.div style={{ position: 'relative', width: 52, height: 30, flex: 'none', ...skin(l, { circle: true, inset: true, color: value ? l.c.Matcha : l.c.Ink }) }}>
        <motion.div style={{ position: 'absolute', top: 2, width: 26, height: 26, ...knob() }} animate={{ x: value ? 24 : 2 }} transition={t} />
      </motion.div>
    )
  } else {
    control = (
      <motion.div style={{ position: 'relative', width: 48, height: 28, borderRadius: 9999, flex: 'none' }}
        animate={{ backgroundColor: argb(value ? (l.dueffe ? l.c.Shu : l.c.Paper) : l.c.SurfaceHigher) }} transition={color}>
        <motion.div style={{ position: 'absolute', top: 2, width: 24, height: 24, borderRadius: 9999 }}
          animate={{ x: value ? 22 : 2, backgroundColor: argb(value ? (l.dueffe ? DF.OnPrimary : l.c.Ink) : l.c.Muted) }}
          transition={{ x: t, backgroundColor: color }} />
      </motion.div>
    )
  }
  return (
    <Pressable scale={0.98} onClick={() => onChange(!value)} className="row" style={{ padding: '10px 0' }}>
      <div className="grow">
        <div className="t-tm">{title}</div>
        <div className="t-bm muted">{subtitle}</div>
      </div>
      <div style={{ width: 12 }} />
      {control}
    </Pressable>
  )
}

/** Controllo a segmenti con un indicatore che scivola sotto la scelta. */
export function Segmented({ options, selected, onSelect }: { options: string[]; selected: number; onSelect: (i: number) => void }) {
  const l = useLook()
  const indicator: CSSProperties = l.metro ? { background: argb(l.c.Shu) } : l.skeuo ? brass() : l.dueffe ? gold(l) : { borderRadius: 9999, background: argb(l.c.Paper) }
  return (
    <div style={{ height: 46, padding: 4, ...skin(l, { circle: true, color: l.c.SurfaceHigh, inset: true }) }}>
      <div style={{ position: 'relative', height: '100%', display: 'flex' }}>
        <motion.div style={{ position: 'absolute', top: 0, bottom: 0, left: 0, width: `${100 / options.length}%`, ...indicator }}
          animate={{ x: `${selected * 100}%` }} transition={soft(l)} />
        {options.map((o, i) => (
          <Pressable key={o} scale={0.96} onClick={() => onSelect(i)} style={{ flex: 1, minWidth: 0, display: 'flex', alignItems: 'center', justifyContent: 'center', borderRadius: 9999, position: 'relative' }}>
            <FitText className={options.length > 3 ? 't-lm' : 't-ll'} text={caseOf(l, o)}
              color={argb(i === selected && !l.metro ? (l.dueffe ? DF.OnPrimary : l.c.Ink) : l.c.Paper)} />
          </Pressable>
        ))}
      </div>
    </div>
  )
}

/** Con cinque voci una può non entrare: si rimpicciolisce a passi di 0,5 fino a 8 invece di essere tagliata (TextAutoSize.StepBased). */
function FitText({ text, className, color }: { text: string; className: string; color: string }) {
  const ref = useRef<HTMLSpanElement>(null)
  useLayoutEffect(() => {
    const el = ref.current
    if (!el) return
    const fit = () => {
      el.style.fontSize = ''
      let size = parseFloat(getComputedStyle(el).fontSize)
      while (el.scrollWidth > (el.parentElement?.clientWidth ?? 0) && size > 8) {
        size -= 0.5
        el.style.fontSize = `${size}px`
      }
    }
    fit()
    const ro = new ResizeObserver(fit)
    ro.observe(el.parentElement!)
    void document.fonts.ready.then(fit)
    return () => ro.disconnect()
  }, [text, className])
  return (
    <motion.span ref={ref} className={className} style={{ whiteSpace: 'nowrap' }} animate={{ color }} transition={tween(250)}>{text}</motion.span>
  )
}

/** FieldBox di Overlays.kt: campo incassato alto 54. */
export function FieldBox({ value, onChange, placeholder, password, autoComplete, onEnter, inputMode }: {
  value: string; onChange: (v: string) => void; placeholder: string; password?: boolean; autoComplete?: string
  onEnter?: () => void; inputMode?: 'numeric' | 'text'
}) {
  const l = useLook()
  return (
    <div style={{ height: 54, padding: '0 18px', display: 'flex', alignItems: 'center', ...skin(l, { radius: 18, color: l.c.SurfaceHigh, inset: true }) }}>
      <input className="t-bl" value={value} placeholder={placeholder} type={password ? 'password' : 'text'} autoComplete={autoComplete ?? 'off'}
        inputMode={inputMode} onChange={(e) => onChange(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter') onEnter?.() }} />
    </div>
  )
}

/** PhrasesBox: campo su più righe con l'aspetto di FieldBox. */
export function TextBox({ value, onChange }: { value: string; onChange: (v: string) => void }) {
  const l = useLook()
  return (
    <div style={{ padding: '16px 18px', ...skin(l, { radius: 18, color: l.c.SurfaceHigh, inset: true }) }}>
      <textarea className="t-bl" rows={Math.max(4, value.split('\n').length)} value={value} onChange={(e) => onChange(e.target.value)} />
    </div>
  )
}

/** Un'app del telefono: il pannello non ha le icone, ne disegna l'iniziale sulla superficie dello stile. */
export function AppBadge({ label, size = 40 }: { label: string; size?: number }) {
  const l = useLook()
  return (
    <div style={{ width: size, height: size, flex: 'none', display: 'flex', alignItems: 'center', justifyContent: 'center', ...skin(l, { radius: size * 0.28, elevation: 2, color: l.c.SurfaceHigh }) }}>
      <span className="t-tm" style={{ fontSize: size * 0.42 }}>{(label.trim()[0] ?? '?').toUpperCase()}</span>
    </div>
  )
}

/** SlotIcon: l'icona dello slot disegnata per lo stile, una maschera bianca colorata col tema. */
export function SlotIcon({ slot, size }: { slot: string; size: number }) {
  const l = useLook()
  const url = `url(/slots/classic_${l.style.toLowerCase()}_${slot}.png)`
  return <div style={{ width: size, height: size, flex: 'none', background: argb(l.skeuo || l.dueffe ? l.c.Shu : l.c.Paper), WebkitMaskImage: url, maskImage: url, WebkitMaskSize: 'contain', maskSize: 'contain' }} />
}

// --- sovrapposizioni ---------------------------------------------------------------------------

export function Portal({ children }: { children: ReactNode }) {
  return createPortal(children, document.getElementById('overlays')!)
}

/** ModalCard: la scheda che entra a molla (0,78 · 380) sopra un velo, e si chiude toccando fuori. */
export function ModalCard({ open, onDismiss, children }: { open: boolean; onDismiss: () => void; children: ReactNode }) {
  const l = useLook()
  useEscape(open, onDismiss)
  return (
    <Portal>
      <AnimatePresence>
        {open && (
          <motion.div key="modal" style={{ position: 'fixed', inset: 0, display: 'flex', alignItems: 'center', justifyContent: 'center', background: 'rgba(0,0,0,.4)' }}
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={tween(200)} onClick={onDismiss}>
            <motion.div onClick={(e) => e.stopPropagation()}
              initial={{ opacity: 0, scale: 0.9 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0, scale: 0.9 }} transition={spring(0.78, 380)}
              style={{ position: 'relative', margin: 28, width: 'calc(100% - 56px)', maxWidth: 520, maxHeight: 'calc(100% - 56px)', overflowY: 'auto', padding: 26,
                ...skin(l, { radius: 32, color: l.c.SurfaceHigh, elevation: 16 }) }}>
              <Stitch l={l} inset={7} corner={32} />
              <div style={{ position: 'relative' }}>{children}</div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </Portal>
  )
}

/** Scrim: velo a tutto schermo (inchiostro al 90%) che chiude toccando fuori. */
export function Scrim({ open, onDismiss, children }: { open: boolean; onDismiss: () => void; children: ReactNode }) {
  const l = useLook()
  useEscape(open, onDismiss)
  return (
    <Portal>
      <AnimatePresence>
        {open && (
          <motion.div key="scrim" style={{ position: 'fixed', inset: 0, display: 'flex', alignItems: 'center', justifyContent: 'center', background: argb(l.c.Ink, 0.9) }}
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={tween(240)} onClick={onDismiss}>
            <motion.div onClick={(e) => e.stopPropagation()} initial={{ scale: 0.96 }} animate={{ scale: 1 }} transition={tween(400, [0.22, 0.8, 0.2, 1])}>
              {children}
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </Portal>
  )
}

function useEscape(open: boolean, onDismiss: () => void) {
  const cb = useRef(onDismiss)
  cb.current = onDismiss
  useEffect(() => {
    if (!open) return
    const h = (e: KeyboardEvent) => { if (e.key === 'Escape') cb.current() }
    addEventListener('keydown', h)
    return () => removeEventListener('keydown', h)
  }, [open])
}

/** Tastierino per 4 cifre (PinPad): se [check] dice di no, i pallini tremano e si svuotano. */
export function PinPad({ title, subtitle, check, onDone }: { title: string; subtitle: string; check: (pin: string) => boolean; onDone: (pin: string) => void }) {
  const l = useLook()
  const [pin, setPin] = useState('')
  const [error, setError] = useState(false)
  const shake = useMotionValue(0)
  useEffect(() => { setPin(''); setError(false) }, [title])
  useEffect(() => {
    if (pin.length < 4) return
    const t = setTimeout(() => {
      if (check(pin)) onDone(pin)
      else {
        setError(true)
        navigator.vibrate?.(25)
        animate(shake, [0, -28, 24, -18, 12, -6, 0].map((v) => v / 2.75), { duration: 0.42, times: [0, 50, 110, 170, 230, 300, 420].map((t) => t / 420) })
        setPin('')
      }
    }, 120)
    return () => clearTimeout(t)
  }, [pin]) // eslint-disable-line react-hooks/exhaustive-deps
  const keys = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', '<']
  const tap = (k: string) => { setError(false); setPin((p) => (k === '<' ? p.slice(0, -1) : p.length < 4 ? p + k : p)) }
  return (
    <div style={{ padding: 24, display: 'flex', flexDirection: 'column', alignItems: 'center' }}>
      <AnimatePresence mode="wait">
        <motion.div key={title} className="t-hm" initial={{ opacity: 0 }} animate={{ opacity: 1, transition: tween(300) }} exit={{ opacity: 0, transition: tween(150) }}>{title}</motion.div>
      </AnimatePresence>
      <div style={{ height: 6 }} />
      <div className="t-bm" style={{ color: argb(error ? l.c.Alert : l.c.Muted) }}>{error ? 'PIN errato, riprova' : subtitle}</div>
      <div style={{ height: 28 }} />
      <motion.div className="row" style={{ gap: 18, x: shake }}>
        {[0, 1, 2, 3].map((i) => {
          const filled = i < pin.length
          const dot: CSSProperties = !l.skeuo ? { borderRadius: 9999, background: argb(l.c.Paper, filled ? 1 : 0.18) } : filled ? brass() : skin(l, { circle: true, color: l.c.Ink, inset: true })
          return <motion.div key={i} style={{ width: 14, height: 14, ...dot }} animate={{ scale: filled ? 1 : 0.55 }} transition={press(l)} />
        })}
      </motion.div>
      <div style={{ height: 36 }} />
      {[0, 1, 2, 3].map((r) => (
        <div key={r} className="row" style={{ gap: 22, marginBottom: 14 }}>
          {keys.slice(r * 3, r * 3 + 3).map((k, i) => (
            k === '' ? <div key={i} style={{ width: 72, height: 72 }} /> : (
              <Pressable key={i} scale={0.88} onClick={() => tap(k)} style={{
                width: 72, height: 72, display: 'flex', alignItems: 'center', justifyContent: 'center',
                ...(k === '<' ? { borderRadius: 9999 } : skin(l, { circle: true, color: l.c.SurfaceHigh, border: 0, elevation: 4 })),
              }}>
                {k === '<' ? <Icon name="backspace" color={argb(l.c.Muted)} /> : <span className="t-hm">{k}</span>}
              </Pressable>
            )
          ))}
        </div>
      ))}
    </div>
  )
}

/** Il messaggio breve in basso (Toast di Android). */
let showToast: (text: string) => void = () => {}
export const toast = (text: string) => showToast(text)

export function ToastHost() {
  const l = useLook()
  const [text, setText] = useState<string | null>(null)
  useEffect(() => {
    let t: ReturnType<typeof setTimeout>
    showToast = (s) => { setText(s); clearTimeout(t); t = setTimeout(() => setText(null), 3500) }
  }, [])
  return (
    <Portal>
      <AnimatePresence>
        {text && (
          <motion.div key={text} initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }} transition={tween(250)}
            style={{ position: 'fixed', left: 24, right: 24, bottom: 'calc(32px + env(safe-area-inset-bottom))', display: 'flex', justifyContent: 'center', pointerEvents: 'none' }}>
            <div className="t-bm" style={{ padding: '12px 18px', borderRadius: 18, background: argb(l.c.Paper), color: argb(l.c.Ink), maxWidth: 420, textAlign: 'center' }}>{text}</div>
          </motion.div>
        )}
      </AnimatePresence>
    </Portal>
  )
}

export type { Look }
