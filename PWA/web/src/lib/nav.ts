import { useEffect, useSyncExternalStore } from 'react'

// A small back stack in the spirit of Navigation Compose, wired to the browser history
// so the Android back gesture and the browser back button behave like in the app.

// Le Impostazioni sono la radice; sopra, come sovrapposizioni a tutto schermo, le scelte delle app.
export type Route = 'settings' | 'slots' | 'slot' | 'picker' | 'hidden' | 'cash'

export type Params = { id?: number; [key: string]: string | number | undefined }

export type Entry = { key: number; route: Route; params: Params }


let nextKey = 1
let stack: Entry[] = [{ key: nextKey++, route: 'settings', params: {} }]
let snapshot = { stack, popping: false }
const listeners = new Set<() => void>()
const backHandlers: (() => boolean)[] = []
/** Set while the app itself goes back (closing a screen), so BackHandlers don't take it. */
let programmatic = false

function emit(popping: boolean) {
  snapshot = { stack, popping }
  listeners.forEach((l) => l())
}

export function useNav() {
  return useSyncExternalStore(
    (l) => {
      listeners.add(l)
      return () => listeners.delete(l)
    },
    () => snapshot,
  )
}

export const top = () => stack[stack.length - 1]

history.replaceState({ depth: 0 }, '')

window.addEventListener('popstate', (event) => {
  const depth = (event.state as { depth?: number } | null)?.depth ?? 0
  if (depth >= stack.length - 1) return
  const fromApp = programmatic
  programmatic = false
  // A screen can take the back gesture for itself (BackHandler).
  for (let i = fromApp ? -1 : backHandlers.length - 1; i >= 0; i--) {
    if (backHandlers[i]()) {
      history.pushState({ depth: stack.length - 1 }, '')
      return
    }
  }
  stack = stack.slice(0, depth + 1)
  emit(true)
})

export function navigate(route: Route, params: Params = {}) {
  stack = [...stack, { key: nextKey++, route, params }]
  history.pushState({ depth: stack.length - 1 }, '')
  emit(false)
}

export function back() {
  if (stack.length > 1) {
    programmatic = true
    history.back()
  }
}

/** Pops only if [route] is still on top, so double close requests are harmless. */
export function close(route: Route) {
  if (top().route === route) back()
}

/** BackHandler: [handler] returns true when it consumed the back gesture. */
export function useBackHandler(enabled: boolean, handler: () => void) {
  useEffect(() => {
    if (!enabled) return
    const h = () => {
      handler()
      return true
    }
    backHandlers.push(h)
    return () => {
      const i = backHandlers.indexOf(h)
      if (i >= 0) backHandlers.splice(i, 1)
    }
  }, [enabled, handler])
}
