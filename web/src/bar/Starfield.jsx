import React, { useEffect, useRef } from 'react'

// The Game Bar's living backdrop: a quiet drift-and-twinkle starfield behind every
// mode's content. Deliberately dim — it reads as texture, never as a focal element,
// and it lets each segment's palette glows wash over it without competing.
export function Starfield() {
  const ref = useRef(null)

  useEffect(() => {
    const canvas = ref.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    const W = 2560
    const H = 500
    const dpr = Math.min(window.devicePixelRatio || 1, 2)
    canvas.width = W * dpr
    canvas.height = H * dpr
    ctx.scale(dpr, dpr)

    const rand = (a, b) => a + Math.random() * (b - a)
    // Operator direction: the field reads MORE present — more stars, brighter,
    // a few hero stars with a soft halo — while staying a backdrop.
    const stars = Array.from({ length: 220 }, () => ({
      x: rand(0, W),
      y: rand(0, H),
      r: rand(0.5, 2.2) + (Math.random() < 0.08 ? 0.8 : 0),
      base: rand(0.25, 0.85),          // resting brightness
      amp: rand(0.12, 0.5),            // twinkle depth
      twinkle: rand(0.4, 1.6),         // twinkle speed, rad/s
      phase: rand(0, Math.PI * 2),
      drift: rand(5, 14),              // px/s, gentle leftward
      tint: Math.random() < 0.82 ? '#ffffff' : (Math.random() < 0.5 ? '#9fd0ff' : '#c9a7ff'),
    }))

    let raf
    let last = performance.now()
    const frame = (now) => {
      const dt = Math.min(0.05, (now - last) / 1000)
      last = now
      const t = now / 1000
      ctx.clearRect(0, 0, W, H)
      for (const s of stars) {
        s.x -= s.drift * dt
        if (s.x < -4) { s.x = W + 4; s.y = rand(0, H) }
        const a = Math.max(0.08, Math.min(1, s.base + Math.sin(t * s.twinkle + s.phase) * s.amp))
        ctx.fillStyle = s.tint
        if (s.r > 1.6) {
          // soft halo under the hero stars
          ctx.globalAlpha = a * 0.25
          ctx.beginPath()
          ctx.arc(s.x, s.y, s.r * 2.6, 0, Math.PI * 2)
          ctx.fill()
        }
        ctx.globalAlpha = a
        ctx.beginPath()
        ctx.arc(s.x, s.y, s.r, 0, Math.PI * 2)
        ctx.fill()
      }
      ctx.globalAlpha = 1
      raf = requestAnimationFrame(frame)
    }
    raf = requestAnimationFrame(frame)
    return () => cancelAnimationFrame(raf)
  }, [])

  return <canvas ref={ref} className="sk-starfield" aria-hidden="true" />
}
