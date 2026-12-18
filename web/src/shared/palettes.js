// The show's palettes, verbatim from the design (coolors.co links decoded to hex).
// The bar re-dresses itself in the new segment's palette as it slides back up after
// each transition.

export const PALETTES = {
  NON_GAME: ['#ff00c1', '#9600ff', '#4900ff', '#00b8ff', '#00fff9'],
  THE_GAME_BEGINS: ['#17ffc4', '#cc17ff', '#6917d0', '#ff1791', '#17ffee'],
  BRAIN_TWISTERZ: ['#390099', '#9e0059', '#ff0054', '#ff5400', '#ffbd00'],
  OKAY_OR_NO_WAY: ['#072ac8', '#1e96fc', '#a2d6f9', '#fcf300', '#ffc600'],
  ANIMAL_KARAOKE: ['#c21515', '#d6e116', '#2bbb24', '#215dcc'],
  NEVER_HAVE_I_EVER: ['#4c1a57', '#ff3cc7', '#f0f600', '#00e5e8', '#007c77'],
  BURNING_BRIDGES: ['#1be7ff', '#6eeb83', '#e4ff1a', '#e8aa14', '#ff5714'],
  THE_INTERVIEW: ['#f72585', '#b5179e', '#7209b7', '#560bad', '#480ca8', '#3a0ca3', '#3f37c9', '#4361ee', '#4895ef', '#4cc9f0'],
}

export const SEGMENT_PALETTE_KEY = {
  THE_GAME_BEGINS: 'THE_GAME_BEGINS',
  BRAIN_TWISTERZ: 'BRAIN_TWISTERZ',
  OKAY_OR_NO_WAY: 'OKAY_OR_NO_WAY',
  ANIMAL_KARAOKE: 'ANIMAL_KARAOKE',
  NEVER_HAVE_I_EVER: 'NEVER_HAVE_I_EVER',
  BURNING_BRIDGES: 'BURNING_BRIDGES',
  THE_INTERVIEW: 'THE_INTERVIEW',
}

export function paletteFor(state) {
  if (!state || state.mode === 'NONGAME') return PALETTES.NON_GAME
  if (state.phase === 'LOBBY') return PALETTES.THE_GAME_BEGINS
  if (state.phase === 'CELEBRATION') return PALETTES.THE_INTERVIEW
  const key = SEGMENT_PALETTE_KEY[state.segment]
  return PALETTES[key] || PALETTES.NON_GAME
}

/** c[0] = primary, c[1] = secondary, c[c.length-1] = brightest accent. */
export function applyPalette(root, colors) {
  const c = colors || PALETTES.NON_GAME
  const r = root?.style
  if (!r) return
  r.setProperty('--c0', c[0])
  r.setProperty('--c1', c[c.length - 2] || c[1])
  r.setProperty('--c2', c[1] || c[0])
  r.setProperty('--c3', c[2] || c[0])
  r.setProperty('--cHot', c[c.length - 1])
  r.setProperty('--cDeep', c[0])
  // A readable panel background derived from the deep end.
  r.setProperty('--panel', hexA(c[0], 0.22))
  r.setProperty('--panelStrong', hexA(c[0], 0.45))
  r.setProperty('--edge', hexA(c[c.length - 1], 0.65))
}

function hexA(hex, alpha) {
  const n = parseInt(hex.slice(1), 16)
  const r = (n >> 16) & 255, g = (n >> 8) & 255, b = n & 255
  return `rgba(${r},${g},${b},${alpha})`
}

export const SEGMENT_LABEL = {
  THE_GAME_BEGINS: 'The Game Begins',
  BRAIN_TWISTERZ: 'Brain Twisterz',
  OKAY_OR_NO_WAY: 'Okay Or No Way',
  ANIMAL_KARAOKE: 'Animal Karaoke',
  NEVER_HAVE_I_EVER: 'Never Have I Ever',
  BURNING_BRIDGES: 'Burning Bridges',
  THE_INTERVIEW: 'The Interview',
}
