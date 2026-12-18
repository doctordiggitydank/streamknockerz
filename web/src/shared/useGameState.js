import { useEffect, useRef, useState } from 'react'
import { get } from './api.js'

/**
 * Polls /state every second — and each poll is a tick of the server's clock, since
 * the state machine advances lazily on read. Returns [state, error, refresh].
 */
export function useGameState(intervalMs = 1000) {
  const [state, setState] = useState(null)
  const [error, setError] = useState(null)
  const timer = useRef(null)

  const refresh = async () => {
    try {
      const s = await get('/state')
      setState(s)
      setError(null)
    } catch (e) {
      setError(e.message || String(e))
    }
  }

  useEffect(() => {
    refresh()
    timer.current = setInterval(refresh, intervalMs)
    return () => clearInterval(timer.current)
  }, [intervalMs])

  return [state, error, refresh]
}

/** The host panel's privileged feed: full questions with correct answers. */
export function useHostFeed(state, intervalMs = 2000) {
  const [feed, setFeed] = useState(null)
  useEffect(() => {
    let live = true
    const load = async () => {
      if (!state || state.mode !== 'GAME' || state.phase !== 'SEGMENT') { setFeed(null); return }
      try {
        const f = await get('/host/questions')
        if (live) setFeed(f)
      } catch { /* host-only: silently empty for non-hosts */ }
    }
    load()
    const t = setInterval(load, intervalMs)
    return () => { live = false; clearInterval(t) }
  }, [state?.phase, state?.mode, state?.currentQuestion?.id, intervalMs])
  return feed
}
