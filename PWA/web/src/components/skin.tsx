import type { CSSProperties } from 'react'
import { KotlinRandom } from '../lib/kotlinRandom.ts'
import { argb, DF, lerp, type Look } from '../lib/theme.ts'

// Skeuo.kt: i materiali dello stile skeuomorfico, disegnati in codice (grana del cuoio, trama del lino,
// rilievi, incassi e cuciture), e le superfici degli altri stili. Le trame vengono dagli stessi Random(seed)
// di Kotlin, quindi sono le stesse del telefono; le misure in pixel del telefono si dividono per la densità.

const DENSITY = 2.75

function bitmap(size: number, pixels: number[], alpha = 1): string {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = size
  const ctx = canvas.getContext('2d')!
  const img = ctx.createImageData(size, size)
  pixels.forEach((c, i) => {
    img.data[i * 4] = (c >>> 16) & 0xff
    img.data[i * 4 + 1] = (c >>> 8) & 0xff
    img.data[i * 4 + 2] = c & 0xff
    img.data[i * 4 + 3] = Math.round(((c >>> 24) & 0xff) * alpha)
  })
  ctx.putImageData(img, 0, 0)
  return `url(${canvas.toDataURL()})`
}

function noise(size: number, seed: number, pixel: (r: KotlinRandom) => number) {
  const r = new KotlinRandom(seed)
  return Array.from({ length: size * size }, () => pixel(r))
}

type Textures = { pores: string; poresSoft: string; grain: string; linen: string }
let textures: Textures | null = null

/** Le trame, create la prima volta che servono. */
function tex(): Textures {
  if (textures) return textures
  // Punti chiari e scuri casuali: ingranditi e sfumati diventano i pori della pelle.
  const pores = noise(64, 7, (r) => {
    const a = r.nextIntBetween(0, 46)
    return r.nextBoolean() ? (a << 24) >>> 0 : ((a << 24) | 0xF6E9D0) >>> 0
  })
  const grain = noise(96, 11, (r) => ((r.nextIntBetween(0, 30) << 24) | (r.nextBoolean() ? 0 : 0xFFFFFF)) >>> 0)
  // Fili orizzontali e verticali appena irregolari: la tela di lino delle sovrapposizioni.
  const n = 96
  const r = new KotlinRandom(5)
  const rows = Array.from({ length: n }, () => r.nextIntBetween(0, 40))
  const cols = Array.from({ length: n }, () => r.nextIntBetween(0, 40))
  const linen = Array.from({ length: n * n }, (_, i) => {
    const a = Math.trunc((rows[Math.trunc(i / n)] + cols[i % n]) / 2) + r.nextIntBetween(0, 10)
    return ((a << 24) | ((Math.trunc(i / n) + (i % n)) % 2 === 0 ? 0 : 0xF6E9D0)) >>> 0
  })
  textures = { pores: bitmap(64, pores), poresSoft: bitmap(64, pores, 0.35), grain: bitmap(96, grain), linen: bitmap(96, linen) }
  return textures
}

const tile = (px: number, scale: number) => `${(px * scale) / DENSITY}px ${(px * scale) / DENSITY}px`

/** Ombra portata di Modifier.shadow(elevation). */
export const elevation = (dp: number) =>
  `0 ${dp * 0.5}px ${dp * 1.1}px rgba(0,0,0,.36), 0 ${dp * 0.15}px ${dp * 0.4}px rgba(0,0,0,.28)`

/** Modifier.backdrop: lo sfondo pieno di una schermata. */
export function backdrop(l: Look, cloth: boolean): CSSProperties {
  const ink = argb(l.c.Ink)
  // Nothing: nero OLED con la griglia di punti appena visibile, la firma della matrice.
  if (l.nothing) {
    return { backgroundColor: ink, backgroundImage: `radial-gradient(circle, ${argb(l.c.Paper, 0.09)} 1px, transparent 1.2px)`, backgroundSize: '16px 16px', backgroundPosition: '0 0' }
  }
  // Dueffe: fondo quasi nero con due nebulose calde ferme.
  if (l.dueffe) {
    return {
      backgroundColor: ink,
      backgroundImage: 'radial-gradient(60vmax at 15% 5%, rgba(255,184,0,.18), transparent), radial-gradient(55vmax at 90% 85%, rgba(255,216,77,.12), transparent)',
    }
  }
  if (!l.skeuo) return { backgroundColor: ink }
  const t = tex()
  const vignette = `radial-gradient(circle 72vmax at 50% 50%, transparent, rgba(0,0,0,${l.light ? 0.25 : 0.55}))`
  if (cloth) {
    return {
      backgroundColor: l.light ? '#E8DCC6' : '#2A221B',
      backgroundImage: `${vignette}, ${t.linen}`,
      backgroundSize: `auto, ${tile(96, 1.5)}`,
    }
  }
  const [top, bottom] = l.light ? ['#E2C79E', '#B8925F'] : ['#5A3D27', '#2A1C11']
  return {
    backgroundImage: `${vignette}, ${t.grain}, ${t.pores}, radial-gradient(circle 75vmax at 50% 35%, ${top}, ${bottom})`,
    backgroundSize: `auto, ${tile(96, 1)}, ${tile(64, 3.5)}, auto`,
  }
}

type SkinOptions = { color?: number; inset?: boolean; border?: number; elevation?: number; circle?: boolean; radius?: number }

/**
 * Modifier.skin: la superficie di un controllo. Kanso: colore pieno e filo sottile. Skeuo: in rilievo con luce
 * dall'alto e ombra portata, oppure incassata come un campo inciso nel cuoio. Metro: rettangolo piatto.
 */
export function skin(l: Look, o: SkinOptions = {}): CSSProperties {
  const color = o.color ?? l.c.Surface
  const border = o.border ?? l.c.Line
  const radius = o.circle ? 9999 : (o.radius ?? 0)
  if (l.metro) return o.inset ? { background: argb(color), border: `2px solid ${argb(l.c.Muted)}` } : { background: argb(color) }
  // Nothing: le schede non superano i 16dp di raggio; le pillole restano pillole.
  if (l.nothing) {
    return { borderRadius: o.circle ? 9999 : Math.min(radius, 16), background: argb(o.inset ? l.c.Ink : color), border: `1px solid ${argb(o.inset ? l.c.SurfaceHigher : border)}` }
  }
  if (l.dueffe) {
    return o.inset
      ? { borderRadius: radius, background: argb(l.c.Ink), border: `1px solid ${argb(DF.lineStrong(l.light))}` }
      : { borderRadius: radius, background: `linear-gradient(${argb(color)}, ${argb(lerp(color, l.c.Ink, 0.45))})`, border: `1px solid ${argb(border)}` }
  }
  if (!l.skeuo) return { borderRadius: radius, background: argb(color), border: `1px solid ${argb(border)}` }
  if (o.inset) {
    // Sul cuoio chiaro l'incasso resta chiaro, altrimenti il testo scuro non si legge.
    const [a, b] = l.light ? [lerp(color, 0xFF000000, 0.12), lerp(color, 0xFFFFFFFF, 0.2)] : [lerp(color, 0xFF000000, 0.55), lerp(color, 0xFF000000, 0.3)]
    return {
      borderRadius: radius,
      background: `linear-gradient(rgba(0,0,0,.5), transparent 8px), linear-gradient(${argb(a)}, ${argb(b)})`,
      boxShadow: 'inset 0 1px 0 rgba(0,0,0,.6), inset 0 -1px 0 rgba(255,255,255,.14)',
    }
  }
  const t = tex()
  return {
    borderRadius: radius,
    backgroundImage: `linear-gradient(rgba(255,255,255,.09), transparent 50%), ${t.grain}, ${t.poresSoft}, linear-gradient(${argb(lerp(color, 0xFFFFFFFF, 0.12))}, ${argb(lerp(color, 0xFF000000, 0.22))})`,
    backgroundSize: `auto, ${tile(96, 1)}, ${tile(64, 3.5)}, auto`,
    boxShadow: `inset 0 1px 0 rgba(255,255,255,.26), inset 0 -1px 0 rgba(0,0,0,.5), ${elevation(o.elevation ?? 5)}`,
  }
}

/** Dueffe: oro pieno a 135°, dal primario a un misto col primario forte. */
export const gold = (l: Look, radius = 9999): CSSProperties =>
  ({ borderRadius: radius, background: `linear-gradient(135deg, ${argb(l.c.Shu)}, ${argb(lerp(l.c.Shu, DF.PrimaryStrong, 0.35))})` })

/** Bottone d'ottone lucido, per le azioni principali. */
export function brass(radius = 9999): CSSProperties {
  return {
    borderRadius: radius,
    backgroundImage: `radial-gradient(ellipse 46% 48% at 50% 24%, rgba(255,255,255,.55), rgba(255,255,255,.05) 100%, transparent 101%), ${tex().grain}, linear-gradient(#FBEAC0, #E0B465 33%, #B98532 66%, #D7A851)`,
    backgroundSize: `auto, ${tile(96, 1)}, auto`,
    boxShadow: `inset 0 1px 0 #FFF6DC, inset 0 -1px 0 #7A5420, ${elevation(5)}`,
  }
}

/** Pomello della levetta: metallo spazzolato con riflesso. */
export const knob = (): CSSProperties => ({
  borderRadius: 9999,
  background: 'linear-gradient(#FFFBF2, #E3D5BC, #A9967A)',
  boxShadow: `inset 0 1px 0 rgba(255,255,255,.8), inset 0 -1px 0 rgba(0,0,0,.45), ${elevation(3)}`,
})

/** La cucitura: incavo scuro del foro e filo chiaro appena sopra, a [inset] dal bordo. */
export function Stitch({ l, inset, corner }: { l: Look; inset: number; corner: number }) {
  if (!l.skeuo) return null
  const r = Math.max(corner - inset, 0)
  const rect = (dy: number, color: string) => (
    <rect x={inset} y={inset + dy} rx={r} ry={r} fill="none" stroke={color} strokeWidth={1.6} strokeDasharray="5 3.5"
      style={{ width: `calc(100% - ${inset * 2}px)`, height: `calc(100% - ${inset * 2}px)` }} />
  )
  return (
    <svg aria-hidden style={{ position: 'absolute', inset: 0, width: '100%', height: '100%', pointerEvents: 'none', overflow: 'visible' }}>
      {rect(1, 'rgba(0,0,0,.55)')}
      {rect(0, argb(l.c.Shu, 0.6))}
    </svg>
  )
}

/** Groove: separatore, filo sottile oppure solco inciso (ombra sopra, luce sotto). */
export function Groove({ l }: { l: Look }) {
  return (
    <div style={{
      margin: '4px 0',
      height: l.skeuo ? 2 : 1,
      background: l.skeuo ? 'linear-gradient(rgba(0,0,0,.5) 50%, rgba(255,255,255,.08) 50%)' : argb(l.c.Line),
    }} />
  )
}
