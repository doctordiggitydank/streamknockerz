import React, { useEffect, useRef } from 'react'

/**
 * Fireworks for the celebration screen — code-driven particles (the design's call:
 * no Blender time needed here). A burst pops every ~900ms while the screen holds.
 */
export function Fireworks() {
  const ref = useRef(null)
  useEffect(() => {
    const canvas = ref.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    let raf = 0
    let alive = true
    const W = 2560, H = 500
    canvas.width = W; canvas.height = H
    const HUES = [320, 280, 240, 190, 160] // the interview palette's range
    const parts = []
    const burst = () => {
      const x = W * (0.15 + Math.random() * 0.7)
      const y = H * (0.15 + Math.random() * 0.5)
      const hue = HUES[Math.floor(Math.random() * HUES.length)]
      const n = 46 + Math.floor(Math.random() * 30)
      for (let i = 0; i < n; i++) {
        const a = (i / n) * Math.PI * 2
        const speed = 2 + Math.random() * 4.5
        parts.push({
          x, y,
          vx: Math.cos(a) * speed,
          vy: Math.sin(a) * speed - 1.5,
          life: 1,
          hue: hue + Math.random() * 30 - 15,
          size: 1.5 + Math.random() * 2.5,
        })
      }
    }
    burst()
    const timer = setInterval(() => { if (alive) burst() }, 900)
    let last = performance.now()
    const loop = (t) => {
      if (!alive) return
      const dt = Math.min(0.05, (t - last) / 1000)
      last = t
      ctx.clearRect(0, 0, W, H)
      for (let i = parts.length - 1; i >= 0; i--) {
        const p = parts[i]
        p.x += p.vx
        p.y += p.vy
        p.vy += 7 * dt
        p.vx *= 0.99
        p.life -= dt * 0.75
        if (p.life <= 0) { parts.splice(i, 1); continue }
        ctx.globalAlpha = Math.max(0, p.life)
        ctx.fillStyle = `hsl(${p.hue}, 100%, ${55 + p.life * 25}%)`
        ctx.beginPath()
        ctx.arc(p.x, p.y, p.size, 0, Math.PI * 2)
        ctx.fill()
      }
      raf = requestAnimationFrame(loop)
    }
    raf = requestAnimationFrame(loop)
    return () => {
      alive = false
      cancelAnimationFrame(raf)
      clearInterval(timer)
    }
  }, [])
  return <canvas ref={ref} className="fireworks" />
}
