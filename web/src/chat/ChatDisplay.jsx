import React, { useEffect, useRef, useState } from 'react'
import { get } from '../shared/api.js'

/**
 * The Chat Display — a standalone browser source (660 x 820) showing the primary
 * host's Twitch chat with NO Twitch overlays (operator direction, 2026-12-27):
 * a custom renderer over Twitch's anonymous IRC gateway (wss://irc-ws...,
 * read-only justinfan connections — no credentials an element shouldn't hold).
 *
 * Required by the operator:
 *  - the game bar's font stack (Inter / system),
 *  - emoji (plain UTF-8 pass-through, the system font renders them),
 *  - Twitch emotes (rendered from IRCv3 emote tags at their CODE-POINT ranges),
 *  - Shared Chat (messages from the shared session arrive natively; those
 *    carrying a source-room-id get a small "shared" marker).
 */

const IRC_URL = 'wss://irc-ws.chat.twitch.tv:443'
const MAX_LINES = 60

const emoteUrl = id => `https://static-cdn.jtvnw.net/emoticons/v2/${id}/default/dark/1.0`

/** Twitch's default username colors, picked deterministically for colorless users. */
const FALLBACK_COLORS = ['#ff7ce4', '#00fff9', '#7dff70', '#ffd166', '#9fd0ff', '#ff5f57']
const colorFor = login => {
  let h = 0
  for (const c of login || '?') h = (h * 31 + c.charCodeAt(0)) >>> 0
  return FALLBACK_COLORS[h % FALLBACK_COLORS.length]
}

/** Minimal IRC-with-tags parser for the few messages the display cares about. */
function parseIrc(raw) {
  let tags = {}
  let rest = raw
  if (rest.startsWith('@')) {
    const sp = rest.indexOf(' ')
    for (const pair of rest.slice(1, sp).split(';')) {
      const eq = pair.indexOf('=')
      if (eq > 0) tags[pair.slice(0, eq)] = pair.slice(eq + 1)
    }
    rest = rest.slice(sp + 1)
  }
  if (rest.startsWith(':')) {
    const sp = rest.indexOf(' ')
    rest = rest.slice(sp + 1)
  }
  const sp = rest.indexOf(' ')
  return {
    tags,
    command: sp === -1 ? rest : rest.slice(0, sp),
    params: sp === -1 ? '' : rest.slice(sp + 1),
  }
}

/** Twitch tag-value unescape: \s -> space, \: -> ;, \\ -> backslash. */
function unescapeTag(value) {
  return value
    .replace(/\\u005C/g, '\\')
    .replace(/\\/g, '\u0000')
    .replace(/\u0000s/g, ' ')
    .replace(/\u0000:/g, ';')
    .replace(/\u0000/g, '\\')
}

/**
 * Split message text into text/emote segments. Twitch's emote ranges are
 * CODE-POINT indices — slicing the JS string directly corrupts emoji messages.
 */
function segmentsOf(text, emotesTag) {
  const cps = Array.from(text)
  const ranges = []
  if (emotesTag) {
    for (const part of emotesTag.split('/')) {
      const [id, positions] = part.split(':')
      if (id == null || !positions) continue
      for (const range of positions.split(',')) {
        const [a, b] = range.split('-').map(Number)
        if (!Number.isNaN(a) && !Number.isNaN(b)) ranges.push({ id, start: a, end: b })
      }
    }
  }
  ranges.sort((x, y) => x.start - y.start)
  const segments = []
  let at = 0
  for (const r of ranges) {
    if (r.start > at) segments.push({ type: 'text', text: cps.slice(at, r.start).join('') })
    segments.push({ type: 'emote', id: r.id, text: cps.slice(r.start, r.end + 1).join('') })
    at = r.end + 1
  }
  if (at < cps.length) segments.push({ type: 'text', text: cps.slice(at).join('') })
  return segments
}

export function ChatDisplay() {
  const [channel, setChannel] = useState(null)
  const [error, setError] = useState(null)
  const [lines, setLines] = useState([])
  const wsRef = useRef(null)

  useEffect(() => {
    get('/public/chatconfig')
      .then(c => setChannel(c.channel))
      .catch(e => setError(e.message || 'could not reach the element'))
  }, [])

  useEffect(() => {
    if (!channel) return
    let disposed = false
    let ws = null
    let reconnectTimer = null

    const push = line => setLines(prev => [...prev.slice(-(MAX_LINES - 1)), line])

    const handle = raw => {
      if (raw.startsWith('PING')) {
        ws.send('PONG :tmi.twitch.tv')
        return
      }
      const msg = parseIrc(raw)
      if (msg.command === 'PRIVMSG') {
        const text = msg.params.slice(msg.params.indexOf(':') + 1)
        const action = text.startsWith('\u0001ACTION ')
        const body = action ? text.slice(8, text.indexOf('\u0001') === -1 ? undefined : text.indexOf('\u0001')) : text
        const login = (msg.prefix || '').split('!')[0]
        const name = unescapeTag(msg.tags['display-name'] || login)
        const shared = !!msg.tags['source-room-id']
        push({
          key: msg.tags['id'] || `${Date.now()}-${Math.random()}`,
          name,
          color: msg.tags['color'] || colorFor(login),
          action,
          shared,
          segments: segmentsOf(body, msg.tags['emotes']),
        })
      } else if (msg.command === 'USERNOTICE') {
        const system = unescapeTag(msg.tags['system-msg'] || '')
        if (system) push({ key: msg.tags['id'] || `${Date.now()}-${Math.random()}`, system })
      }
    }

    const connect = () => {
      if (disposed) return
      ws = new WebSocket(IRC_URL)
      wsRef.current = ws
      ws.onopen = () => {
        ws.send('CAP REQ :twitch.tv/tags')
        ws.send(`NICK justinfan${Math.floor(10000 + Math.random() * 89999)}`)
        ws.send(`JOIN #${channel}`)
      }
      ws.onmessage = ev => {
        for (const raw of String(ev.data).split('\r\n')) {
          if (raw) handle(raw)
        }
      }
      ws.onclose = () => {
        if (!disposed) reconnectTimer = setTimeout(connect, 3000)
      }
      ws.onerror = () => ws.close()
    }
    connect()

    return () => {
      disposed = true
      clearTimeout(reconnectTimer)
      try { ws?.close() } catch { /* already gone */ }
    }
  }, [channel])

  return (
    <div className="chat-root">
      {error && <div className="chat-system">Chat unavailable ({error})</div>}
      {!error && !channel && <div className="chat-system">Loading chat…</div>}
      {lines.map(line => (
        <div className={'chat-line' + (line.system ? ' chat-system' : '')} key={line.key}>
          {line.system
            ? <span>{line.system}</span>
            : <>
                {line.shared && <span className="chat-shared">shared</span>}
                <span className="chat-name" style={{ color: line.color }}>{line.name}</span>
                <span className="chat-sep">{line.action ? ' ' : ': '}</span>
                <span className={'chat-text' + (line.action ? ' chat-action' : '')}>
                  {line.segments.map((s, i) =>
                    s.type === 'emote'
                      ? <img key={i} className="chat-emote" src={emoteUrl(s.id)} alt={s.text} />
                      : <React.Fragment key={i}>{s.text}</React.Fragment>
                  )}
                </span>
              </>
        }
      </div>
      ))}
    </div>
  )
}
