// The show's sound effects, played by the bar (the design's list). Every file is a
// short one-shot; the pool keeps them retriggerable without clipping each other.

const FILES = {
  countdown: 'sfx/countdown.mp3',       // the 5-second countdown before a timer
  ticktock: 'sfx/ticktock.mp3',         // 10-second warning
  timerend: 'sfx/timerend.wav',         // the round's timer runs out
  point: 'sfx/point.mp3',               // point scored
  wrong: 'sfx/wrong.mp3',               // wrong answer
  skip: 'sfx/skip.wav',                 // question skipped
}

const cache = {}
function el(key) {
  if (!cache[key]) {
    cache[key] = new Audio(FILES[key])
    cache[key].preload = 'auto'
  }
  return cache[key]
}

export function play(key) {
  if (!FILES[key]) return
  try {
    const a = el(key)
    a.currentTime = 0
    a.volume = 0.9
    a.play().catch(() => { /* autoplay rules: first user gesture unlocks */ })
  } catch { /* never let audio kill the bar */ }
}

/** The 10-second tick-tock: loops while the timer sits under ten seconds. */
let ticking = null
export function setTickTock(active) {
  try {
    if (active && !ticking) {
      ticking = el('ticktock')
      ticking.loop = true
      ticking.volume = 0.8
      ticking.play().catch(() => { ticking = null })
    } else if (!active && ticking) {
      ticking.pause()
      ticking.currentTime = 0
      ticking = null
    }
  } catch { /* ignore */ }
}

/**
 * Prime the show audio: warm every effect into the cache, and unlock playback
 * SILENTLY on the first user gesture. The old primer played the point sting
 * audibly — once on load and again on first click — which is the ding the
 * operator heard on panel load (fixed 2026-12-27): priming must never be heard.
 */
export function primeAudio() {
  try { Object.keys(FILES).forEach(key => el(key)) } catch { /* warm what we can */ }
  window.addEventListener('pointerdown', () => {
    try {
      Object.keys(FILES).forEach(key => {
        const a = el(key)
        const wasVolume = a.volume
        a.volume = 0
        const p = a.play()
        if (p) {
          p.then(() => { a.pause(); a.currentTime = 0; a.volume = wasVolume })
            .catch(() => { a.volume = wasVolume })
        } else {
          a.volume = wasVolume
        }
      })
    } catch { /* never let audio kill the bar */ }
  }, { once: true })
}
