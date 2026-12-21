import { useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { api } from '../lib/api.ts'
import { argb, tween, useLook } from '../lib/theme.ts'
import { backdrop } from '../components/skin.tsx'
import { FieldBox, KCard, PageHeader, PillButton, Pressable } from '../components/ui.tsx'

/** Entra o crea l'account, con le superfici di D Launcher. Con il codice d'invito impostato all'installazione, lo chiede. */
export function Login({ invite, onDone }: { invite: boolean; onDone: (username: string) => void }) {
  const l = useLook()
  const [register, setRegister] = useState(false)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async () => {
    if (busy) return
    if (register && password !== repeat) return setError('Le due password non coincidono.')
    setBusy(true)
    setError(null)
    try {
      const r = await api<{ username: string }>(register ? '/api/register' : '/api/login', { method: 'POST', json: { username, password, invite: code } })
      onDone(r.username)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  const reveal = { initial: { height: 0, opacity: 0 }, animate: { height: 'auto', opacity: 1 }, exit: { height: 0, opacity: 0 }, transition: tween(300), style: { overflow: 'hidden' } }
  return (
    <div className="scroll status-pad nav-pad" style={backdrop(l, true)}>
      <div style={{ padding: '0 20px 40px', maxWidth: 520, margin: '0 auto' }}>
        <PageHeader eyebrow="D Launcher" title={register ? 'Crea il tuo account' : 'Bentornato'} />
        <KCard>
          <div className="t-bm muted" style={{ marginBottom: 14 }}>
            {register
              ? 'Ogni account ha la sua configurazione di D Launcher: i telefoni collegati la tengono sincronizzata da soli.'
              : 'La configurazione di D Launcher, uguale su tutti i tuoi telefoni.'}
          </div>
          <form onSubmit={(e) => { e.preventDefault(); void submit() }} style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            <FieldBox value={username} onChange={setUsername} placeholder="Nome utente" autoComplete="username" />
            <FieldBox value={password} onChange={setPassword} placeholder="Password" password autoComplete={register ? 'new-password' : 'current-password'} onEnter={submit} />
            <AnimatePresence initial={false}>
              {register && (
                <motion.div key="more" {...reveal}>
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                    <FieldBox value={repeat} onChange={setRepeat} placeholder="Ripeti la password" password autoComplete="new-password" onEnter={submit} />
                    {invite && <FieldBox value={code} onChange={setCode} placeholder="Codice d'invito" onEnter={submit} />}
                  </div>
                </motion.div>
              )}
            </AnimatePresence>
            {error && <div className="t-bm" style={{ color: argb(l.c.Alert) }}>{error}</div>}
            <div style={{ height: 6 }} />
            <PillButton text={busy ? (register ? 'Creo…' : 'Entro…') : register ? 'Crea account' : 'Entra'} enabled={!busy && !!username && !!password} onClick={submit} />
            <button type="submit" hidden />
          </form>
        </KCard>
        <Pressable scale={0.96} onClick={() => { setRegister(!register); setError(null) }} style={{ margin: '18px auto 0', padding: 12, width: 'fit-content' }}>
          <span className="t-ll muted">{register ? 'Hai già un account? Entra' : 'Non hai un account? Creane uno'}</span>
        </Pressable>
      </div>
    </div>
  )
}
