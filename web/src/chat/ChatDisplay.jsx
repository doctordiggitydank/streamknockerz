import React, { useEffect, useState } from 'react'
import { get } from '../shared/api.js'

/**
 * The Chat Display — a standalone browser source (660 x 820) showing the primary
 * host's Twitch chat, nothing else (operator direction, 2026-12-27). The channel
 * comes from the element's configuration (sk.host.primary.login) via the public
 * chatconfig endpoint, so an unsigned OBS source renders it without any session.
 */
export function ChatDisplay() {
  const [channel, setChannel] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    get('/public/chatconfig')
      .then(c => setChannel(c.channel))
      .catch(e => setError(e.message || 'could not reach the element'))
  }, [])

  if (error) {
    return <div className="chat-loading">Chat unavailable ({error})</div>
  }
  if (!channel) {
    return <div className="chat-loading">Loading chat…</div>
  }

  return (
    <iframe
      title="Twitch chat"
      className="chat-frame"
      src={`https://www.twitch.tv/embed/${channel}/chat?parent=${location.hostname}&darkpopout`}
    />
  )
}
