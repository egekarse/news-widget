// Builds the App Store set in the design of Android's store set (Editorial Contrast, store/visuals-v2).
// Usage: node build.mjs SHOTS_DIR GROUNDS_DIR OUT_DIR
// SHOTS_DIR: the magaza-*.png screens of [set:magaza]. GROUNDS_DIR: the photos after that branch's grade.py. Copy: metinler.json.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { C, K, OUT_H, title, line, symbol, picture, cover, rect, save, sharp } from './kit.mjs'
const [SHOTS, PHOTOS, OUT] = process.argv.slice(2)
const here = path.dirname(fileURLToPath(import.meta.url))
const copy = JSON.parse(fs.readFileSync(path.join(here, 'metinler.json'), 'utf8'))
const T = Object.fromEntries(copy.slaytlar.map(s => [s.ad, s]))
// The phone is taller than Android's 1080 x 1920 picture, so the head sits a little lower and the screens show more.
const W = 1080, H = OUT_H / K, M = 72, DOWN = 48
// Measured on the screens, in points: the end of the status bar, the widget on the Home Screen and its corner,
// where the story starts, the sheets' top edges, and the parts of the dark screens that melt into the ground.
const PT = 402, TOP = 74, FEED = 950, WIDGET = [26.67, 90, 375.33, 454.33], WIDGET_R = 33 / 349, STORY = 108
const SOURCES = [344, 830], PLAYER = 250, NOTICES = [122, 822], CHOICES = 114, READING = 466
const photo = n => path.join(PHOTOS, n + '.jpg')
const shot = n => path.join(SHOTS, `magaza-${n}.png`)

/** Part of a real screen, in points of the iPhone it was taken on (402 wide, three pixels a point). */
async function ui(name, [x0, y0, x1, y1], place) {
  const m = await sharp(shot(name)).metadata(), k = m.width / PT
  const bottom = Math.min(y1 * k, m.height)
  return picture(shot(name), { crop: [x0 * k, y0 * k, (x1 - x0) * k, bottom - y0 * k], ...place })
}
/** Symbol, headline, one line of explanation and the sample note: the same skeleton on every picture. */
function head(key, ink, { size = 134, y = 292, soft = ink === C.krem ? C.acikGri : C.gri, note = true, mark = C.kiremit } = {}) {
  const t = T[key], first = y + DOWN, last = first + (t.baslik.length - 1) * size * 0.99
  return [symbol(M - 10, 62 + DOWN, 84, ink, mark !== C.kiremit), note ? line(copy.not, { x: W - M, y: 116 + DOWN, size: 26, fill: soft, anchor: 'end' }) : '',
    title(t.baslik, { y: first, size, fill: ink, mark }), line(t.alt, { y: Math.round(last + 88), size: 42, fill: soft })].join('\n')
}
const slide = (name, parts) => save(name, W, H, parts.join('\n'), OUT)

// A little narrower than the head, so the whole of the app's lower bar fits.
const EDGE = 84
/** A light screen on cream: rounded on top, running off the lower edge. */
const panel = (name, y0, top) => ui(name, [0, y0, PT, y0 + (H + 4 - top) * PT / (W - 2 * EDGE)], { x: EDGE, y: top, w: W - 2 * EDGE, r: [48, 48, 0, 0], line: '#DEDAD3', shadow: { blur: 34, dy: 22, a: 0.1 } })
/** A dark screen on obsidian: the app's own background is the same #111317, so it needs no frame at all. */
const melt = (name, y0, y1, top) => ui(name, [0, y0, PT, y1], { x: 0, y: top, w: W })
/** One of the app's bottom sheets, from its own top edge. Without top it stands on the lower edge of the picture; with it, it runs off. */
async function sheet(name, y0, top) {
  const m = await sharp(shot(name)).metadata(), h = (m.height * PT / m.width - y0) * W / PT
  return ui(name, [0, y0, PT, top ? y0 + (H - top) * PT / W : 9999], { x: 0, y: top ?? H - h, w: W, r: [84, 84, 0, 0] })
}
/** A photo set lower than the top edge. Above it: the average colour of its own top rows, and the photo fades into that. */
async function sky(name, x0, y, h) {
  const m = await sharp(photo(name)).metadata(), k = h / m.height
  const { channels } = await sharp(await sharp(photo(name)).extract({ left: Math.round(x0), top: 0, width: Math.round(W / k), height: 60 }).toBuffer()).stats()
  const tone = `rgb(${channels.slice(0, 3).map(c => Math.round(c.mean)).join(',')})`
  return [rect(0, 0, W, H, tone), `<linearGradient id="skyg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#000"/><stop offset="1" stop-color="#fff"/></linearGradient>
<mask id="sky" maskUnits="userSpaceOnUse" x="0" y="${y}" width="${W}" height="${h}">${rect(0, y, W, 190, 'url(#skyg)')}${rect(0, y + 189, W, h - 189, '#fff')}</mask>`,
    `<g mask="url(#sky)">${await picture(photo(name), { crop: [x0, 0, W / k, m.height], x: 0, y, w: W, h, kind: 'photo' })}</g>`].join('\n')
}

const cream = rect(0, 0, W, H, C.krem), night = rect(0, 0, W, H, C.obsidyen)
const slides = {
  // Istanbul at sunset, graded to Kiremit. The full stop turns Obsidyen here, because Kiremit would vanish on it.
  '1-gundem': async n => slide(n, [await cover(photo('trafik'), { x: 0, y: 0, w: W, h: 1200, focus: [0.5, 0.56], zoom: 1.29 }),
    head(n, C.krem, { size: 196, y: 332, soft: C.krem, mark: C.obsidyen }),
    await ui('gundem-acik', [0, TOP, PT, TOP + (H - FEED) * PT / W], { x: 0, y: FEED, w: W, r: [60, 60, 0, 0] })]),
  '2-widget': async n => slide(n, [await cover(photo('kumul'), { x: 0, y: 0, w: W, h: H, focus: [0.3, 0.5] }), head(n, C.krem, { soft: C.krem }),
    await ui('widget', WIDGET, { x: 54, y: 810, w: 972, r: 972 * WIDGET_R, shadow: { blur: 44, dy: 26, a: 0.42, color: '#05060A' } })]),
  '3-ozet': async n => slide(n, [cream, head(n, C.obsidyen), await panel('ozet-acik', STORY, 630)]),
  '4-kaynaklar': async n => slide(n, [night, head(n, C.krem), await melt('kaynaklar-koyu', ...SOURCES, 890)]),
  '5-dinle': async n => slide(n, [await sky('ruzgar', 900, 390, 1300), head(n, C.obsidyen), await sheet('oynatici-acik', PLAYER, 1056)]),
  '6-bildirimler': async n => slide(n, [night, head(n, C.krem), await melt('bildirimler-koyu', ...NOTICES, 752)]),
  '7-secimler': async n => slide(n, [cream, head(n, C.obsidyen, { note: false }), await panel('secimler-acik', CHOICES, 670)]),
  '8-okuma': async n => slide(n, [await sky('ay', 600, 560, 900), head(n, C.krem, { note: false }), await sheet('okuma-koyu', READING)]),
}
for (const [n, make] of Object.entries(slides)) if (!process.argv[5] || n.startsWith(process.argv[5])) await make(n)
