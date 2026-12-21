import { Cash, Hidden } from './screens/Tools.tsx'
import { useEffect, useMemo, useState, useSyncExternalStore } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { api, authEvents } from './lib/api.ts'
import { styleOf, themeOf, type SlotKey } from './lib/config.ts'
import { navigate, useNav, type Entry } from './lib/nav.ts'
import { flush, refresh, setUser, usePrefs } from './lib/store.ts'
import { applyLook, Calm, look, LookContext, tween } from './lib/theme.ts'
import { ToastHost } from './components/ui.tsx'
import { Login } from './screens/Login.tsx'
import { Settings } from './screens/Settings.tsx'
import { AppPicker, SlotList, SlotPicker, type PickerKind } from './screens/Pickers.tsx'

type Session = { loggedIn: boolean; username: string | null; version: string; invite: boolean }

const dark = matchMedia('(prefers-color-scheme: dark)')
const useSystemDark = () => useSyncExternalStore((l) => { dark.addEventListener('change', l); return () => dark.removeEventListener('change', l) }, () => dark.matches)

export function App() {
  const [session, setSession] = useState<Session | null>(null)
  const [offline, setOffline] = useState(false)
  const p = usePrefs()
  const systemDark = useSystemDark()
  // Il pannello si veste come Kanso: stile e tema sono quelli della configurazione dell'account.
  const mode = themeOf(p)
  const l = useMemo(() => look(styleOf(p), mode === 'LIGHT' || (mode === 'SYSTEM' && !systemDark)), [p, mode, systemDark])
  useEffect(() => applyLook(l), [l])

  useEffect(() => {
    const check = () => api<Session>('/api/session').then((s) => {
      setSession(s)
      setOffline(false)
      if (s.loggedIn && s.username) { setUser(s.username); void refresh(true) }
    }).catch(() => {
      // Senza server si apre con l'ultima configurazione vista, in sola lettura.
      const user = localStorage.getItem('kanso.user')
      if (user) { setUser(user); setSession({ loggedIn: true, username: user, version: '', invite: false }) }
      setOffline(true)
    })
    void check()
    const logout = () => setSession((s) => (s ? { ...s, loggedIn: false } : s))
    authEvents.addEventListener('logout', logout)
    return () => authEvents.removeEventListener('logout', logout)
  }, [])

  useEffect(() => {
    if (!session?.loggedIn) return
    localStorage.setItem('kanso.user', session.username ?? '')
    // Come i telefoni: si riguarda ogni 30 secondi e ogni volta che si torna sul pannello.
    const poll = setInterval(() => void refresh(), 30_000)
    const visible = () => (document.visibilityState === 'visible' ? void refresh() : flush())
    document.addEventListener('visibilitychange', visible)
    addEventListener('pagehide', flush)
    return () => { clearInterval(poll); document.removeEventListener('visibilitychange', visible); removeEventListener('pagehide', flush) }
  }, [session?.loggedIn, session?.username])

  return (
    <LookContext.Provider value={l}>
      <div className="app">
        {session == null ? null : !session.loggedIn
          ? <Login invite={session.invite} onDone={(username) => { setUser(username); setSession({ ...session, loggedIn: true, username }); void refresh(true) }} />
          : <Stack username={session.username ?? ''} version={session.version} />}
        {offline && session?.loggedIn && (
          <div className="t-lm" style={{ position: 'fixed', top: 'calc(env(safe-area-inset-top) + 6px)', left: 0, right: 0, textAlign: 'center', color: 'var(--Muted)' }}>
            Server non raggiungibile: le modifiche non verranno salvate
          </div>
        )}
      </div>
      <ToastHost />
    </LookContext.Provider>
  )
}

/** Le Impostazioni e, sopra, le scelte delle app: entrano dal basso come le sovrapposizioni di Kanso. */
function Stack({ username, version }: { username: string; version: string }) {
  const { stack } = useNav()
  return (
    <>
      <div className="layer"><Settings username={username} version={version} /></div>
      <AnimatePresence>
        {stack.slice(1).map((e) => (
          <motion.div key={e.key} className="layer"
            initial={{ opacity: 0, y: '16.7%' }}
            animate={{ opacity: 1, y: 0, transition: { opacity: tween(240), y: tween(480, Calm) } }}
            exit={{ opacity: 0, y: '12.5%', transition: { opacity: tween(200), y: tween(280) } }}>
            <Screen entry={e} />
          </motion.div>
        ))}
      </AnimatePresence>
    </>
  )
}

function Screen({ entry }: { entry: Entry }) {
  switch (entry.route) {
    case 'hidden': return <Hidden />
    case 'cash': return <Cash />
    case 'slots': return <SlotList onOpen={(slot) => navigate('slot', { slot })} />
    case 'slot': return <SlotPicker slot={entry.params.slot as SlotKey} />
    case 'picker': return <AppPicker kind={entry.params.kind as PickerKind} />
    default: return null
  }
}
