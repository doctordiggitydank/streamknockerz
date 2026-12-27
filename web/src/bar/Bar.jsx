import React, { useEffect, useMemo, useRef, useState } from 'react'
import { useGameState } from '../shared/useGameState.js'
import { applyPalette, paletteFor, SEGMENT_LABEL, PALETTES } from '../shared/palettes.js'
import { play, setTickTock, primeAudio } from '../shared/sound.js'
import { LogoScene, PepperScene, FloatingLogo } from './Bar3D.jsx'
import { Fireworks } from './Fireworks.jsx'
import { Starfield } from './Starfield.jsx'
import { PROMOS, TIMED_ORDER } from './constants.js'

/**
 * The Stream Bar — a 2560 x 500 web source in OBS. It occupies the lower 500 pixels
 * of the composition canvas, so the round transition slides it off the BOTTOM edge.
 */
export function Bar() {
  const [state, error, refresh] = useGameState(1000)
  const rootRef = useRef(null)
  const palette = useMemo(() => paletteFor(state), [state?.mode, state?.phase, state?.segment])

  useEffect(() => { applyPalette(rootRef.current, palette) }, [palette])
  useEffect(() => { primeAudio() }, [])

  // ---- sound wiring: every transition in the design's sound list --------------
  const lastEventSeen = useRef(null)
  const lastRevealSeen = useRef(null)
  const lastCountdownPhase = useRef(false)
  const lastTotal = useRef(null)
  const lastPhase = useRef(null)

  useEffect(() => {
    if (!state) return
    const evt = state.lastEvent
    if (evt && evt.at !== lastEventSeen.current) {
      lastEventSeen.current = evt.at
      if (evt.type === 'SKIP') play('skip')
      if (evt.type === 'TIMER_END') play('timerend')
    }
    const reveal = state.currentQuestion?.reveal
    if (reveal && (!lastRevealSeen.current || lastRevealSeen.current.qid !== state.currentQuestion.id)) {
      lastRevealSeen.current = { qid: state.currentQuestion.id }
      if (reveal.chosenIndex !== null && reveal.chosenIndex === reveal.correctIndex) play('point')
      else if (reveal.chosenIndex !== null) play('wrong')
    } else if (!reveal) {
      lastRevealSeen.current = null
    }
    const inCountdown = state.phase === 'COUNTDOWN'
    if (inCountdown && !lastCountdownPhase.current) play('countdown')
    lastCountdownPhase.current = inCountdown
    // freeform/multi points land without a reveal: total-score bumps play the sting
    if (state.totalScore !== lastTotal.current) {
      if (lastTotal.current !== null && state.totalScore > lastTotal.current) {
        const hasReveal = !!state.currentQuestion?.reveal
        if (!hasReveal) play('point')
      }
      lastTotal.current = state.totalScore
    }
    // 10-second tick-tock
    if (state.phase === 'SEGMENT' && state.segmentEndsAt) {
      const remaining = (state.segmentEndsAt - state.serverTime) / 1000
      setTickTock(!state.paused && remaining > 0 && remaining <= 10)
    } else {
      setTickTock(false)
    }
    lastPhase.current = state.phase
  }, [state])

  const scale = useFitScale()
  const content = contentFor(state, error, refresh)

  return (
    <div ref={rootRef} className="sk-root" data-testid="bar">
      <div className="sk-canvas" style={{ transform: `scale(${scale})` }}>
        <Starfield />
        {content}
      </div>
    </div>
  )
}

/** Dev nicety: scale the 2560x500 canvas down on smaller windows. OBS never needs it. */
function useFitScale() {
  const [scale, setScale] = useState(1)
  useEffect(() => {
    const compute = () => setScale(Math.min(1, window.innerWidth / 2560))
    compute()
    window.addEventListener('resize', compute)
    return () => window.removeEventListener('resize', compute)
  }, [])
  return scale
}

function contentFor(state, error, refresh) {
  if (error && !state) {
    return (
      <div className="sk-fill sk-center">
        <div className="sk-brand">StreamKnockerz</div>
        <div className="sk-sub">Connecting to the game… ({error})</div>
      </div>
    )
  }
  if (!state) return <div className="sk-fill sk-center"><div className="sk-brand">StreamKnockerz</div></div>
  if (state.mode === 'NONGAME') return <NonGame state={state} />
  switch (state.phase) {
    case 'LOBBY': return <Lobby state={state} />
    case 'SEGMENT': return <SegmentView state={state} />
    case 'TRANSITION': return <Transition state={state} />
    case 'COUNTDOWN': return <Countdown state={state} />
    case 'CELEBRATION': return <Celebration state={state} />
    default: return <Lobby state={state} />
  }
}

// ---------------------------------------------------------------- NonGame mode

function NonGame({ state }) {
  const [stats, setStats] = useState(null)
  const [board, setBoard] = useState([])
  const [promos, setPromos] = useState(null)
  const [promoIndex, setPromoIndex] = useState(0)

  useEffect(() => {
    let live = true
    const load = async () => {
      try {
        const [s, b, p] = await Promise.all([
          fetch(api() + '/public/showstats').then(r => r.json()),
          fetch(api() + '/public/leaderboard').then(r => r.json()),
          fetch(api() + '/public/promos').then(r => r.json()).catch(() => null),
        ])
        if (live) {
          setStats(s)
          setBoard(b)
          // The host-managed roster; empty or unreachable falls back to the built-in slate.
          setPromos(Array.isArray(p) && p.length ? p : null)
        }
      } catch { /* the bar never breaks over stats */ }
    }
    load()
    const t = setInterval(load, 15000)
    return () => { live = false; clearInterval(t) }
  }, [])

  useEffect(() => {
    const t = setInterval(() => setPromoIndex(i => i + 1), 20000)
    return () => clearInterval(t)
  }, [])

  const roster = promos ?? PROMOS
  const promo = roster[promoIndex % roster.length]

  return (
    <div className="sk-fill nongame">
      <div className="ng-left">
        <div className="ng-brand">
          <FloatingLogo />
        </div>
        <div className="ng-what">
          <span className="ng-what-head">What is this?</span> The StreamKnockerz knock on a live channel with StreamTogether and put the streamer through six wild rounds! Trivia, Gossip, and more! It only takes fifteen minutes! Want on? Sign up at StreamKnockerz.com
        </div>
      </div>
      <div className="ng-promo" key={promoIndex} style={promo.imageUrl ? { backgroundImage: `url(${promo.imageUrl})` } : undefined}>
        {promo.spotlight
          ? <FriendsTile />
          : promo.channel
            ? <ChannelTile login={promo.channel} fallbackTitle={promo.title} tag={promo.tag} />
            : <>
                {promo.imageUrl && <div className="ng-promo-scrim" />}
                <div className="ng-promo-label">Featured on the board</div>
                <div className="ng-promo-title">{promo.title}</div>
                <div className="ng-promo-tag">{promo.tag}</div>
              </>}
      </div>
      <div className="ng-right">
        <div className="ng-stats">
          <Stat label="Episodes this season" value={stats?.episodes ?? '—'} />
          <Stat label="Guests this season" value={stats?.guests ?? '—'} />
        </div>
        <LeaderboardScroller rows={board} />
      </div>
    </div>
  )
}

function Stat({ label, value }) {
  return (
    <div className="ng-stat">
      <div className="ng-stat-v">{value}</div>
      <div className="ng-stat-l">{label}</div>
    </div>
  )
}

/**
 * The CHANNEL promo tile: the Friends format for a FIXED streamer (operator
 * direction, 2026-12-27) — their channel banner as the background, their avatar,
 * their name, and their Twitch URL. The promo's own tagline stays as the sub-line.
 */
function ChannelTile({ login, fallbackTitle, tag }) {
  const [channel, setChannel] = useState(null)
  useEffect(() => {
    let live = true
    fetch(api() + '/public/channel?login=' + encodeURIComponent(login))
      .then(r => (r.ok ? r.json() : null))
      .then(c => { if (live) setChannel(c) })
      .catch(() => { /* the tile keeps its text styling */ })
    return () => { live = false }
  }, [login])

  const name = channel?.displayName || fallbackTitle
  return (
    <>
      {channel?.bannerUrl && (
        <img className="ng-friend-banner" src={channel.bannerUrl} alt="" referrerPolicy="no-referrer"
          onError={e => { e.currentTarget.style.display = 'none' }} />
      )}
      <div className="ng-promo-scrim strong" />
      <div className="ng-friend-row">
        {channel?.avatarUrl
          ? <img className="ng-friend-avatar" src={channel.avatarUrl} alt="" referrerPolicy="no-referrer"
              onError={e => { e.currentTarget.style.visibility = 'hidden' }} />
          : <div className="ng-friend-avatar ng-friend-avatar-empty">{name[0]?.toUpperCase()}</div>}
        <div className="ng-friend-meta">
          <div className="ng-promo-label">Featured on the board</div>
          <div className="ng-promo-title">{name}</div>
          <div className="ng-friend-url">Twitch.tv/{channel?.twitchLogin || login}</div>
          {tag && <div className="ng-promo-tag">{tag}</div>}
        </div>
      </div>
    </>
  )
}

/**
 * The "StreamKnockerz Friends" spotlight tile: a random streamer from the season
 * leaderboard, each time the slot comes around (the key={promoIndex} remount
 * above triggers a fresh fetch per activation). Background is the streamer's
 * channel banner, zoomed to fit and darkened; foreground is their avatar, name,
 * Twitch URL, score, and the episode that earned it.
 */
function FriendsTile() {
  const [friend, setFriend] = useState(null)
  useEffect(() => {
    let live = true
    fetch(api() + '/public/friend')
      .then(r => (r.ok ? r.json() : null))
      .then(f => { if (live && f && f.twitchLogin) setFriend(f) })
      .catch(() => { /* the tile keeps its invitation copy */ })
    return () => { live = false }
  }, [])

  return (
    <>
      {friend?.bannerUrl && (
        <img className="ng-friend-banner" src={friend.bannerUrl} alt="" referrerPolicy="no-referrer"
          onError={e => { e.currentTarget.style.display = 'none' }} />
      )}
      <div className="ng-promo-scrim strong" />
      <div className="ng-friend-row">
        {friend?.avatarUrl
          ? <img className="ng-friend-avatar" src={friend.avatarUrl} alt="" referrerPolicy="no-referrer"
              onError={e => { e.currentTarget.style.visibility = 'hidden' }} />
          : <div className="ng-friend-avatar ng-friend-avatar-empty">
              {(friend?.displayName || '?')[0]?.toUpperCase()}
            </div>}
        <div className="ng-friend-meta">
          <div className="ng-promo-label">StreamKnockerz Friends</div>
          {friend ? (
            <>
              <div className="ng-promo-title">{friend.displayName}</div>
              <div className="ng-friend-url">Twitch.tv/{friend.twitchLogin}</div>
              {friend.totalScore != null
                ? <div className="ng-friend-stat">
                    Score {friend.totalScore} · Season {friend.season}, Episode {String(friend.episodeNumber).padStart(2, '0')}
                  </div>
                : <div className="ng-friend-stat">Future friend — sign up at StreamKnockerz.com</div>}
            </>
          ) : (
            <>
              <div className="ng-promo-title">Could be you</div>
              <div className="ng-promo-tag">Play the show and land on this board.</div>
            </>
          )}
        </div>
      </div>
    </>
  )
}

function LeaderboardScroller({ rows }) {
  const list = rows.length ? rows : [{ displayName: 'Season board — be the first name up there', totalScore: '' }]
  return (
    <div className="ng-board">
      <div className="ng-board-head">Season Leaderboard</div>
      <div className="ng-board-scroll">
        <div className="ng-board-track">
          {[...list, ...list].map((r, i) => (
            <div className="ng-board-row" key={i}>
              <span className="ng-board-rank">{rows.length ? `#${i % rows.length + 1}` : '★'}</span>
              <span className="ng-board-name">{r.displayName}</span>
              <span className="ng-board-score">{r.totalScore !== '' ? r.totalScore : ''}</span>
            </div>
          ))}
        </div>
      </div>
    </div>
  )
}

function api() {
  const p = new URLSearchParams(location.search)
  // The board's legacy serve-prefix mount wins over the element's rs.root — same
  // priority rule as the shared chunk's API_BASE and the website's SK_API.
  return (p.get('api') || '/app/rest/streamknockerz')
}

// -------------------------------------------------------------------- Lobby

function Lobby({ state }) {
  return (
    <div className="sk-fill lobby">
      <div className="lobby-left">
        <div className="sk-brand small">StreamKnockerz</div>
        <div className="lobby-head">The Game Begins</div>
        <div className="lobby-line">The rules are simple: six rounds, the clock is the boss, and every
          answer is a point. Stay loose — some rounds are pure chaos.</div>
        <GuestChip guest={state.guest} big />
      </div>
      <div className="lobby-3d">
        <LogoScene />
      </div>
      <div className="lobby-right">
        <div className="rating-pick">
          <div className="rating-head">Tonight's content rating</div>
          <div className={'rating-chip ' + (state.contentRating || '').toLowerCase()}>{ratingLabel(state.contentRating)}</div>
        </div>
        <div className="lobby-hint">Waiting for the hosts to kick things off…</div>
      </div>
    </div>
  )
}

function ratingLabel(rating) {
  switch (rating) {
    case 'MILD': return 'MILD 🌿'
    case 'SPICY': return 'SPICY 🌶️'
    case 'EXTRA_SPICY': return 'EXTRA SPICY 🌶️🌶️'
    default: return '—'
  }
}

function GuestChip({ guest, big }) {
  if (!guest) return null
  return (
    <div className={'guest-chip' + (big ? ' big' : '')}>
      {guest.imageUrl
        ? <img className="guest-pic" src={guest.imageUrl} alt="" referrerPolicy="no-referrer" />
        : <div className="guest-pic guest-pic-empty">{(guest.displayName || '?')[0]?.toUpperCase()}</div>}
      <div className="guest-meta">
        <a className="guest-name" href={guest.twitchUrl} target="_blank" rel="noreferrer">{guest.displayName}</a>
        <div className="guest-url">{guest.twitchUrl?.replace('https://www.', '')}</div>
      </div>
    </div>
  )
}

// ------------------------------------------------------------------- Segment

function SegmentView({ state }) {
  const q = state.currentQuestion
  const segLabel = SEGMENT_LABEL[state.segment] || state.segment
  const remaining = state.segmentEndsAt ? Math.max(0, Math.ceil((state.segmentEndsAt - state.serverTime) / 1000)) : null
  const total = state.segmentEndsAt && state.segmentStartedAt
    ? Math.max(1, (state.segmentEndsAt - state.segmentStartedAt) / 1000) : 1
  const elapsedPct = remaining == null ? 0 : Math.min(100, Math.max(0, ((total - remaining) / total) * 100))
  const mmss = (s) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`

  return (
    <div className="sk-fill segment">
      <div className="seg-timerbar">
        <div className="seg-timerbar-fill" style={{ width: `${elapsedPct}%` }} />
      </div>
      <div className="seg-top">
        <GuestChip guest={state.guest} />
        <div className="seg-center">
          <div className="seg-name">{segLabel}</div>
          <div className="seg-q">{q ? q.text : '…'}</div>
        </div>
        <div className="seg-right">
          <div className="seg-timer">{remaining != null ? mmss(remaining) : '—'}</div>
          <div className="seg-roundscore">
            <span className="seg-score-label">Round</span>
            <span className="seg-score-v">{state.roundScores?.[state.segment] ?? 0}</span>
            <span className="seg-score-label">Game</span>
            <span className="seg-score-v hot">{state.totalScore}</span>
          </div>
          <div className={'rating-chip small ' + (state.contentRating || '').toLowerCase()}>
            {ratingLabel(state.contentRating)}
          </div>
        </div>
      </div>
      {q && (
        <div className={'seg-answers' + (q.type !== 'MULTIPLE_CHOICE' ? ' freeform' : '')}>
          {q.type === 'MULTIPLE_CHOICE' && (q.choices || []).map((c, i) => {
            const revealed = !!q.reveal
            const isCorrect = revealed && q.reveal.correctIndex === i
            const isChosen = revealed && q.reveal.chosenIndex === i
            return (
              <div key={i} className={'ans' + (revealed ? (isCorrect ? ' correct' : isChosen ? ' chosen-wrong' : ' dim') : '')}>
                <span className="ans-key">{'ABCD'[i] || i + 1}</span>
                <span className="ans-text">{c}</span>
              </div>
            )
          })}
          {q.type === 'MULTI' && (
            <div className="ans multi-note">
              <span className="ans-text">Name up to {q.multiCap || 1} — a point per name!</span>
            </div>
          )}
          {q.type === 'FREEFORM' && (
            <div className="ans multi-note">
              <span className="ans-text">Bring your best noise — effort is everything.</span>
            </div>
          )}
        </div>
      )}
      {state.guest?.twitchLogin && (
        <div className="pepper-wrap">
          <PepperScene rating={state.contentRating} />
        </div>
      )}
      {state.paused && <div className="paused-badge">PAUSED</div>}
    </div>
  )
}

// ---------------------------------------------------------------- Transition

function Transition({ state }) {
  // The choreography, exactly as designed: the bar slides down and out of the screen
  // over 5 seconds, hides for 10, then slides back up into frame over 5 seconds —
  // wearing the NEW segment's palette and round information. The timer then starts.
  const elapsed = state.transitionEndsAt ? (state.transitionEndsAt - 20000) : state.serverTime
  const now = state.serverTime
  const t = Math.max(0, Math.min(20000, now - elapsed))
  const nextSeg = TIMED_ORDER[state.segmentIndex] // the ended one's index points at the next
  const nextLabel = SEGMENT_LABEL[nextSeg] || ''
  const nextPalette = PALETTES[nextSeg] || PALETTES.NON_GAME

  let y = 0
  if (t < 5000) y = (t / 5000) * 110
  else if (t < 15000) y = 110
  else y = 110 - ((t - 15000) / 5000) * 110

  const backUp = t >= 15000
  const style = { transform: `translateY(${y}%)` }

  return (
    <div className="sk-transition-holder">
      <div className={'sk-canvas-inner transition' + (backUp ? ' back-up' : '')} style={style}>
        {backUp ? <NextUpCard nextLabel={nextLabel} palette={nextPalette} state={state} /> : <div className="sk-fill" />}
      </div>
    </div>
  )
}

function NextUpCard({ nextLabel, palette, state }) {
  const c = palette
  return (
    <div className="sk-fill nextup" style={{
      background: `linear-gradient(100deg, ${c[0]}, ${c[Math.min(2, c.length - 1)]})`,
    }}>
      <div className="nextup-inner">
        <div className="nextup-kicker">Next round</div>
        <div className="nextup-title">{nextLabel}</div>
        <GuestChip guest={state.guest} />
      </div>
    </div>
  )
}

// ----------------------------------------------------------------- Countdown

function Countdown({ state }) {
  const remaining = state.countdownEndsAt ? Math.max(0, Math.ceil((state.countdownEndsAt - state.serverTime) / 1000)) : 0
  return (
    <div className="sk-fill countdown">
      <div className="cd-number" key={remaining}>{remaining > 0 ? remaining : 'GO'}</div>
      <div className="cd-side">
        <div className="seg-name">{SEGMENT_LABEL[state.segment]}</div>
        <GuestChip guest={state.guest} />
      </div>
    </div>
  )
}

// --------------------------------------------------------------- Celebration

function Celebration({ state }) {
  return (
    <div className="sk-fill celebration">
      <Fireworks />
      <div className="cele-inner">
        <div className="cele-score-label">Final score</div>
        <div className="cele-score">{state.totalScore}</div>
        <div className="cele-thanks">Thanks For Playing StreamKnockerz</div>
        <GuestChip guest={state.guest} big />
        <div className="cele-hint">Stick around — the bar rolls the leaderboard and promos until the next knock.</div>
      </div>
    </div>
  )
}
