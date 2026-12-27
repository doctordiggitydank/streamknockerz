import React, { useEffect, useMemo, useState } from 'react'
import { get, post, put, del, sessionSecret, cachedUser } from '../shared/api.js'
import { useGameState } from '../shared/useGameState.js'
import { SEGMENT_LABEL, PALETTES } from '../shared/palettes.js'
import { play, primeAudio } from '../shared/sound.js'
import { TIMED_ORDER } from '../bar/constants.js'

/**
 * The Host Panel — The Game Begins palette, clean and modern. Everything a host
 * needs on show night: the OBS web-source link, the question queue with correct
 * answers, one-click scoring, the live controls, and the knock-candidate list.
 */
export function HostPanel() {
  const [status, setStatus] = useState(null)
  const [statusError, setStatusError] = useState(null)
  const [state, , refresh] = useGameState(1000)
  const [feed, setFeed] = useState(null)
  const [candidates, setCandidates] = useState([])
  const [toast, setToast] = useState(null)

  useEffect(() => { primeAudio() }, [])

  const loadStatus = async () => {
    if (!sessionSecret()) { setStatus({ signedIn: false }); return }
    try {
      const s = await get('/host/status')
      setStatus({ ...s, signedIn: true })
    } catch (e) {
      setStatusError(e.message)
      setStatus({ signedIn: false })
    }
  }
  useEffect(() => { loadStatus() }, [])

  useEffect(() => {
    let live = true
    const load = async () => {
      if (!status?.isHost) return
      try { const f = await get('/host/questions'); if (live) setFeed(f) } catch { setFeed(null) }
    }
    load()
    const t = setInterval(load, 2000)
    return () => { live = false; clearInterval(t) }
  }, [status?.isHost, state?.phase])

  useEffect(() => {
    let live = true
    const load = async () => {
      if (!status?.isHost) return
      try { const c = await get('/host/candidates'); if (live) setCandidates(c) } catch { /* ignore */ }
    }
    load()
    const t = setInterval(load, 30000)
    return () => { live = false; clearInterval(t) }
  }, [status?.isHost])

  const act = async (path, body) => {
    try {
      await post(path, body)
      await refresh()
      return true
    } catch (e) {
      showToast(e.message)
      return false
    }
  }

  const showToast = (message) => {
    setToast(message)
    setTimeout(() => setToast(null), 3200)
  }

  const barUrl = `${location.origin}/app/static/streamknockerz/bar.html`

  if (status === null && !statusError) {
    return <div className="hp-loading">Connecting…</div>
  }

  return (
    <div className="hp-root">
      <header className="hp-header">
        <div className="hp-brand">StreamKnockerz <span className="hp-brand-dim">Host Panel</span></div>
        <HostBadge status={status} onSignIn={loadStatus} toast={showToast} />
      </header>

      {status && !status.signedIn && (
        <SignedOutCard onSignIn={loadStatus} toast={showToast} />
      )}
      {status && status.signedIn && !status.isHost && (
        <div className="hp-card hp-center">
          <h2>Hosts only</h2>
          <p>You're signed in as <b>{status.twitchLogin}</b>, but the panel is reserved for the show's two hosts.
            If you believe you should be a host, the primary host can set you from their panel.</p>
        </div>
      )}

      {status?.isHost && (
        <main className="hp-main">
          <section className="hp-column hp-left">
            <CandidatesCard candidates={candidates} />
            <SetupCard state={state} status={status} act={act} loadStatus={loadStatus} toast={showToast} />
            <ObsCard barUrl={barUrl} toast={showToast} />
            <PromosCard toast={showToast} />
          </section>

          <section className="hp-column hp-mid">
            <LiveControls state={state} act={act} />
            <QuestionPanel state={state} feed={feed} act={act} />
          </section>

          <section className="hp-column hp-right">
            <ScoreCard state={state} act={act} />
            <ChatCard login={status.twitchLogin} />
          </section>
        </main>
      )}

      {toast && <div className="hp-toast">{toast}</div>}
    </div>
  )
}

function HostBadge({ status, onSignIn }) {
  if (!status?.signedIn) {
    return <div className="hp-badge dim">Not signed in</div>
  }
  return (
    <div className="hp-badge">
      <span className="hp-badge-name">{status.twitchLogin}</span>
      <span className={'hp-badge-role ' + (status.isHost ? 'host' : 'guest')}>
        {status.isHost ? (status.isPrimary ? 'Primary Host' : 'Second Host') : 'Not a host'}
      </span>
    </div>
  )
}

function SignedOutCard({ onSignIn, toast }) {
  const [busy, setBusy] = useState(false)
  const connect = async () => {
    setBusy(true)
    try {
      // The same popup flow the site uses — one Twitch login counts across the whole
      // Dank Productions board, so this panel never mints a separate account.
      const res = await fetch('/api/rest/oidc/session', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ provider: 'ftm', applicationNameOrId: 'ftm' }),
      })
      if (!res.ok) throw new Error('Could not start the Twitch login (is this instance wired to the provider?)')
      const attempt = await res.json()
      const popup = window.open(attempt.authorizeUrl, 'sk-twitch-connect', 'width=500,height=720')
      const deadline = attempt.expiresAt * 1000
      const poll = setInterval(async () => {
        if (Date.now() > deadline) { clearInterval(poll); popup?.close(); setBusy(false); toast('The Twitch login attempt expired.') ; return }
        try {
          const check = await fetch('/api/rest/oidc/session/' + attempt.id)
          if (check.status === 404) return
          const status = await check.json()
          if (status.status === 'COMPLETE' && status.session) {
            localStorage.setItem('ftm.sessionSecret', status.session.sessionSecret)
            clearInterval(poll)
            popup?.close()
            setBusy(false)
            onSignIn()
          } else if (status.status === 'FAILED' || status.status === 'EXPIRED') {
            clearInterval(poll); popup?.close(); setBusy(false)
            toast(status.reason || 'Twitch login failed.')
          }
        } catch { /* keep polling */ }
      }, 1500)
    } catch (e) {
      setBusy(false)
      toast(e.message)
    }
  }
  return (
    <div className="hp-card hp-center">
      <h2>Sign in to host</h2>
      <p>The panel is Twitch-gated. Sign in with the same account the site uses.</p>
      <button className="hp-btn primary" disabled={busy} onClick={connect}>
        {busy ? 'Waiting for Twitch…' : 'Sign in with Twitch'}
      </button>
      <p className="hp-dim">Dev tip: you can also append <code>?token=&lt;sessionSecret&gt;</code> to this page's URL.</p>
    </div>
  )
}

function ObsCard({ barUrl, toast }) {
  const chatUrl = `${location.origin}/app/static/streamknockerz/chat.html`
  return (
    <div className="hp-card">
      <div className="hp-card-title">OBS Web Sources</div>
      <div className="hp-obs-block">
        <div className="hp-obs-name">Game Bar — 2560 × 500</div>
        <p className="hp-dim">Browser source at the bottom of your canvas; the palette rides the mode switch automatically.</p>
        <div className="hp-obs-row">
          <input className="hp-input" readOnly value={barUrl} onFocus={e => e.target.select()} />
          <button className="hp-btn" onClick={() => {
            navigator.clipboard?.writeText(barUrl).then(
              () => toast('Bar URL copied — paste it into OBS.'),
              () => toast('Copy failed — select the text manually.'),
            )
          }}>Copy</button>
          <a className="hp-btn ghost" href={barUrl} target="_blank" rel="noreferrer">Open</a>
        </div>
      </div>
      <div className="hp-obs-block">
        <div className="hp-obs-name">Chat Display — 660 × 820</div>
        <p className="hp-dim">Browser source showing your Twitch chat, nothing else. Frame is exactly 660 × 820; no border, no chrome.</p>
        <div className="hp-obs-row">
          <input className="hp-input" readOnly value={chatUrl} onFocus={e => e.target.select()} />
          <button className="hp-btn" onClick={() => {
            navigator.clipboard?.writeText(chatUrl).then(
              () => toast('Chat Display URL copied — paste it into OBS.'),
              () => toast('Copy failed — select the text manually.'),
            )
          }}>Copy</button>
          <a className="hp-btn ghost" href={chatUrl} target="_blank" rel="noreferrer">Open</a>
        </div>
      </div>
    </div>
  )
}

function SetupCard({ state, status, act, loadStatus, toast }) {
  const starting = state?.mode === 'GAME'
  const [login, setLogin] = useState('')
  const [rating, setRating] = useState('SPICY')
  const [second, setSecond] = useState('')
  const [secondSet, setSecondSet] = useState(status.secondHostLogin || '')

  useEffect(() => { setSecondSet(status.secondHostLogin || '') }, [status?.secondHostLogin])

  if (starting) {
    return (
      <div className="hp-card">
        <div className="hp-card-title">Game running</div>
        <p className="hp-dim">Guest: <b>{state.guest?.displayName}</b> · Rating: <b>{state.contentRating}</b></p>
      </div>
    )
  }
  return (
    <div className="hp-card">
      <div className="hp-card-title">Start a game</div>
      <label className="hp-label">Guest's Twitch name</label>
      <input className="hp-input" placeholder="e.g. somecoolkid_" value={login} onChange={e => setLogin(e.target.value)} />
      <label className="hp-label">Content rating <span className="hp-dim">(the last question they answer before START)</span></label>
      <div className="hp-chip-row">
        {['MILD', 'SPICY', 'EXTRA_SPICY'].map(r => (
          <button key={r} className={'hp-chip ' + r.toLowerCase() + (rating === r ? ' on' : '')}
            onClick={() => setRating(r)}>{r === 'MILD' ? 'Mild 🌿' : r === 'SPICY' ? 'Spicy 🌶️' : 'Extra Spicy 🌶️🌶️'}</button>
        ))}
      </div>
      <button className="hp-btn primary wide" onClick={async () => {
        if (!login.trim()) { toast('Type the guest\'s Twitch name first.'); return }
        if (await act('/game/start', { guestLogin: login.trim(), contentRating: rating })) {
          toast('Game started — explain the rules, then hit BEGIN ROUNDS.')
          setLogin('')
        }
      }}>START GAME</button>

      {status.isPrimary && (
        <>
          <label className="hp-label">Second host</label>
          <div className="hp-obs-row">
            <input className="hp-input" placeholder="Twitch login (empty = seat open)"
              value={second} onChange={e => setSecond(e.target.value)} />
            <button className="hp-btn" onClick={async () => {
              try {
                await post('/host/second', { secondLogin: second.trim() || null })
                setSecond('')
                await loadStatus()
                toast('Second host set — takes effect immediately.')
              } catch (e) { toast(e.message) }
            }}>Set</button>
          </div>
          <p className="hp-dim">Current: <b>{secondSet || 'no second host set'}</b> · Changes take effect immediately.</p>
        </>
      )}
    </div>
  )
}

function LiveControls({ state, act }) {
  const inGame = state?.mode === 'GAME'
  if (!inGame) return null
  const phase = state.phase
  return (
    <div className="hp-card">
      <div className="hp-card-title">Live controls</div>
      <div className="hp-btn-grid">
        {phase === 'LOBBY' && (
          <button className="hp-btn primary" onClick={() => act('/game/begin')}>▶ BEGIN ROUNDS</button>
        )}
        {state.paused
          ? <button className="hp-btn" onClick={() => act('/game/pause', { paused: false })}>▶ Resume</button>
          : <button className="hp-btn warn" onClick={() => act('/game/pause', { paused: true })}>⏸ Pause show</button>}
        {phase === 'SEGMENT' && (
          <>
            <button className="hp-btn" onClick={() => act('/game/skip')}>⤼ Skip question</button>
            <button className="hp-btn" onClick={() => act('/game/next')}>⤼ Next question</button>
            <button className="hp-btn warn" onClick={() => act('/game/forfeit')}>⚑ Forfeit round</button>
          </>
        )}
        {phase === 'CELEBRATION'
          ? <button className="hp-btn primary" onClick={() => act('/game/guest-left')}>🎉 Guest left the call</button>
          : <button className="hp-btn danger" onClick={() => {
              if (confirm('End the game and WIPE the guest\'s score and stats — as if the call never happened?')) {
                act('/game/end')
              }
            }}>✕ End & wipe</button>}
      </div>
      <p className="hp-dim">Phase: <b>{phase}</b>{state.paused ? ' · PAUSED' : ''}</p>
    </div>
  )
}

function QuestionPanel({ state, feed, act }) {
  const current = feed?.current
  const next = feed?.next || []
  if (state?.mode !== 'GAME' || state.phase !== 'SEGMENT') {
    return (
      <div className="hp-card">
        <div className="hp-card-title">Questions</div>
        <p className="hp-dim">{state?.mode === 'GAME' ? `Phase: ${state.phase} — no question up right now.` : 'Start a game to see the queue.'}</p>
      </div>
    )
  }
  return (
    <div className="hp-card">
      <div className="hp-card-title">Questions</div>
      {current && (
        <div className="hp-q current">
          <div className="hp-q-tag">On the bar now · {current.type === 'MULTIPLE_CHOICE' ? 'Multiple choice' : current.type === 'MULTI' ? `Multi (max ${current.multiCap})` : 'Freeform'}</div>
          <div className="hp-q-text">{current.text}</div>
          {current.type === 'MULTIPLE_CHOICE' && (
            <div className="hp-q-choices">
              {(current.choices || []).map((c, i) => (
                <button key={i} className={'hp-choice' + (i === current.correctIndex ? ' correct' : '')}
                  onClick={() => act('/game/answer', { choiceIndex: i })}>
                  <span className="hp-choice-key">{'ABCD'[i]}</span>{c}
                </button>
              ))}
            </div>
          )}
          {current.type === 'FREEFORM' && (
            <div className="hp-btn-grid">
              <button className="hp-btn primary" onClick={() => act('/game/judge', { point: true })}>✓ Point</button>
              <button className="hp-btn" onClick={() => act('/game/judge', { point: false })}>✕ No Point</button>
            </div>
          )}
          {current.type === 'MULTI' && (
            <div className="hp-btn-grid">
              <button className="hp-btn primary" onClick={() => act('/game/judge', { point: true })}>✓ Point (+1 per name)</button>
              <button className="hp-btn" onClick={() => act('/game/judge', { point: false })}>✕ No Point → next</button>
            </div>
          )}
        </div>
      )}
      <div className="hp-q-tag next-tag">Next up</div>
      {next.length === 0 && <p className="hp-dim">That's the whole round's list — the timer will close it out.</p>}
      {next.map((q, i) => (
        <div className="hp-q" key={q.id || i}>
          <div className="hp-q-text dim">{i + 1}. {q.text}</div>
          {q.type === 'MULTIPLE_CHOICE' && (
            <div className="hp-q-next-answers">
              {(q.choices || []).map((c, j) => (
                <span key={j} className={'hp-mini-choice' + (j === q.correctIndex ? ' correct' : '')}>
                  <span className="hp-choice-key">{'ABCD'[j]}</span>{c}
                </span>
              ))}
            </div>
          )}
        </div>
      ))}
    </div>
  )
}

function ScoreCard({ state, act }) {
  if (state?.mode !== 'GAME') return null
  return (
    <div className="hp-card">
      <div className="hp-card-title">Score</div>
      <div className="hp-score-row">
        <div className="hp-score-box">
          <div className="hp-score-l">Round</div>
          <div className="hp-score-v">{state.roundScores?.[state.segment] ?? 0}</div>
        </div>
        <div className="hp-score-box hot">
          <div className="hp-score-l">Game</div>
          <div className="hp-score-v">{state.totalScore}</div>
        </div>
      </div>
      <div className="hp-btn-grid">
        <button className="hp-btn" onClick={() => act('/game/adjust', { delta: -1 })}>−1</button>
        <button className="hp-btn" onClick={() => act('/game/adjust', { delta: 1 })}>+1</button>
      </div>
      <p className="hp-dim">Asked so far: {state.questionsAsked} · Round: {SEGMENT_LABEL[state.segment] || state.phase}</p>
    </div>
  )
}

function CandidatesCard({ candidates }) {
  return (
    <div className="hp-card">
      <div className="hp-card-title">Knock candidates</div>
      <p className="hp-dim">Signed up this season, haven't played yet. LIVE NOW gets highlighted.</p>
      {candidates.length === 0 && <p className="hp-dim">No candidates yet — the sign-up form feeds this list.</p>}
      <div className="hp-candidates">
        {candidates.map(c => (
          <div key={c.twitchLogin} className={'hp-candidate' + (c.live === true ? ' live' : '')}>
            <span className="hp-cand-name">{c.displayName}</span>
            {c.live === true && <span className="hp-live">● LIVE</span>}
            {c.liveUnknown && <span className="hp-dim" title="Twitch couldn't tell us">live?</span>}
          </div>
        ))}
      </div>
    </div>
  )
}

/**
 * The NonGame promo manager (design: "a page where I can manage them myself").
 * The bar cycles these in the arranged order — 20 seconds each, NonGame only.
 * An image URL dresses the tile; without one the tile stays a text card.
 */
function PromosCard({ toast }) {
  const [promos, setPromos] = useState(null)
  const [form, setForm] = useState({ title: '', tag: '', imageUrl: '', spotlight: false, channel: '' })
  const [busy, setBusy] = useState(false)

  const load = async () => {
    try { setPromos(await get('/promos')) } catch { /* not signed in as a host yet */ }
  }

  useEffect(() => { load() }, [])

  const run = async (fn, ok) => {
    setBusy(true)
    try {
      await fn()
      await load()
      if (ok) toast(ok)
    } catch (e) {
      toast(e.message)
    } finally {
      setBusy(false)
    }
  }

  const move = async (index, delta) => {
    const ids = promos.map(p => p.id)
    const j = index + delta
    if (j < 0 || j >= ids.length) return
    ;[ids[index], ids[j]] = [ids[j], ids[index]]
    await run(() => put('/promos/reorder', { ids }))
  }

  const add = async () => {
    if (!form.title.trim()) { toast('A promo needs a title.'); return }
    await run(async () => {
      await post('/promos', form)
      setForm({ title: '', tag: '', imageUrl: '', spotlight: false, channel: '' })
    }, 'Promo added — it joins the end of the rotation.')
  }

  const toggle = (p) => run(() => put(`/promos/${p.id}`, { active: !p.active }))
  const remove = (p) => run(() => del(`/promos/${p.id}`), `Removed "${p.title}".`)

  return (
    <div className="hp-card">
      <div className="hp-card-title">Promos</div>
      <p className="hp-dim">What the bar rotates in NonGame mode — 20 seconds each, in this order.</p>
      {promos == null && <p className="hp-dim">Loading…</p>}
      {promos != null && promos.length === 0 && <p className="hp-dim">Empty — the bar falls back to its built-in slate.</p>}
      {promos != null && promos.length > 0 && (
        <div className="hp-promos">
          {promos.map((p, i) => (
            <div key={p.id} className={'hp-promo' + (p.active ? '' : ' off')}>
              <span className="hp-promo-n">{i + 1}</span>
              <span className="hp-promo-main">
                <span className="hp-promo-title">{p.title}{p.imageUrl ? ' 🖼' : ''}{p.spotlight ? ' 🎲' : ''}{p.channel ? ' 📺' : ''}</span>
                {p.tag && <span className="hp-promo-tag">{p.tag}</span>}
              </span>
              <span className="hp-promo-actions">
                <button className="hp-btn ghost" disabled={busy || i === 0} onClick={() => move(i, -1)} title="Up">▲</button>
                <button className="hp-btn ghost" disabled={busy || i === promos.length - 1} onClick={() => move(i, 1)} title="Down">▼</button>
                <button className="hp-btn ghost" disabled={busy} onClick={() => toggle(p)} title={p.active ? 'Hide from rotation' : 'Show in rotation'}>
                  {p.active ? '●' : '○'}
                </button>
                <button className="hp-btn danger" disabled={busy} onClick={() => remove(p)} title="Delete">×</button>
              </span>
            </div>
          ))}
        </div>
      )}
      <div className="hp-promo-add">
        <input className="hp-input" placeholder="Title" value={form.title}
          onChange={e => setForm(f => ({ ...f, title: e.target.value }))} />
        <input className="hp-input" placeholder="Tagline (optional)" value={form.tag}
          onChange={e => setForm(f => ({ ...f, tag: e.target.value }))} />
        <input className="hp-input" placeholder="Image URL (optional — dresses the tile)" value={form.imageUrl}
          onChange={e => setForm(f => ({ ...f, imageUrl: e.target.value }))} />
        <input className="hp-input" placeholder="Twitch channel login (optional — Friends-format tile with banner + avatar)" value={form.channel}
          onChange={e => setForm(f => ({ ...f, channel: e.target.value }))} />
        <label className="hp-check">
          <input type="checkbox" checked={form.spotlight}
            onChange={e => setForm(f => ({ ...f, spotlight: e.target.checked }))} />
          Friends spotlight — features a random streamer from the season board (title shown on the tile)
        </label>
        <button className="hp-btn primary wide" disabled={busy} onClick={add}>Add promo</button>
      </div>
    </div>
  )
}

function ChatCard({ login }) {
  if (!login) return null
  return (
    <div className="hp-card chat">
      <div className="hp-card-title">Your Twitch chat</div>
      <iframe
        title="Twitch chat"
        src={`https://www.twitch.tv/embed/${login}/chat?parent=${location.hostname}&darkpopout`}
        className="hp-chat"
      />
    </div>
  )
}
