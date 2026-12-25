// Builds the store set. Usage: node build.mjs SHOTS_DIR GROUNDS_DIR OUT_DIR
// SHOTS_DIR: PNGs from the store-v2-shots branch. GROUNDS_DIR: the photos after grade.py, in the brand palette. Copy: metinler.json.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { C, title, line, symbol, lockup, picture, cover, rect, save, sharp } from './kit.mjs'
const [SHOTS, PHOTOS, OUT] = process.argv.slice(2)
const here = path.dirname(fileURLToPath(import.meta.url))
const copy = JSON.parse(fs.readFileSync(path.join(here, 'metinler.json'), 'utf8'))
const T = Object.fromEntries(copy.slaytlar.map(s => [s.ad, s]))
const W = 1080, H = 1920, M = 72
const photo = n => path.join(PHOTOS, n + '.jpg')

/** Part of a real screen. y0, y1 and x are written for a 1080 px wide capture, whatever its real size. */
async function ui(name, [x0, y0, x1, y1], place) {
  const file = path.join(SHOTS, name + '.png'), k = (await sharp(file).metadata()).width / 1080
  return picture(file, { crop: [x0 * k, y0 * k, (x1 - x0) * k, (y1 - y0) * k], ...place })
}
/** Symbol, headline, one line of explanation and the sample note: the same skeleton on every picture. */
function head(key, ink, { size = 134, y = 292, soft = ink === C.krem ? C.acikGri : C.gri, note = true, mark = C.kiremit } = {}) {
  const t = T[key], last = y + (t.baslik.length - 1) * size * 0.99
  return [symbol(M - 10, 62, 84, ink, mark !== C.kiremit), note ? line(copy.not, { x: W - M, y: 116, size: 26, fill: soft, anchor: 'end' }) : '',
    title(t.baslik, { y, size, fill: ink, mark }), line(t.alt, { y: Math.round(last + 88), size: 42, fill: soft })].join('\n')
}
const slide = (name, parts) => save(name, W, H, parts.join('\n'), OUT)

// ---------- The chosen direction: Editorial Contrast ----------
const WIDGET = { acik: '3-widget-2', koyu: '3-widget-1' }
const widgetBox = [56.25, 115.5, 1023.75, 987.75] // the widget itself on the home screen, measured in the capture
async function widget(mode, x, y, w) {
  return ui(WIDGET[mode], widgetBox, { x, y, w, r: w * 0.066, shadow: { blur: 44, dy: 26, a: 0.42, color: '#05060A' } })
}
// Istanbul at sunset, graded to Kiremit. The full stop turns Obsidyen here, because Kiremit would vanish on it.
const first = name => (async () => slide(name, [
  await cover(photo('trafik'), { x: 0, y: 0, w: W, h: 1090, focus: [0.5, 0.56], zoom: 1.25 }), head('1-gundem', C.krem, { size: 196, y: 332, soft: C.krem, mark: C.obsidyen }),
  await ui('1-gundem-acik', [0, TOP, 1080, TOP + H - 860], { x: 0, y: 860, w: W, r: [60, 60, 0, 0] })]))()
const second = name => (async () => slide(name, [
  await cover(photo('kumul'), { x: 0, y: 0, w: W, h: H, focus: [0.3, 0.5] }), head('2-widget', C.krem, { soft: C.krem }),
  await widget('acik', 54, 640, 972)]))()
// The feature graphic keeps the logo and the Kiremit full stop on Krem, where both read clearly; the photo carries the colour.
const feature = name => (async () => save(name, 1024, 500, [rect(0, 0, 1024, 500, C.krem), await cover(photo('trafik'), { x: 560, y: 0, w: 464, h: 500, focus: [0.52, 0.6], zoom: 1.12 }),
  lockup(84, 96, 172), title(copy.oneCikan.baslik, { x: 80, y: 282, size: 96, fill: C.obsidyen }), line(copy.not, { x: 84, y: 444, size: 17, fill: C.gri }),
  await ui('1-gundem-acik', [0, TOP, 1080, TOP + 1390], { x: 632, y: 92, w: 320, r: [26, 26, 0, 0], shadow: { blur: 26, dy: 12, a: 0.35, color: '#1A0A06' } })].join('\n'), OUT))()

/** A light screen on cream: rounded on top, running off the lower edge. */
const panel = (name, y0, top) => ui(name, [0, y0, 1080, y0 + (H + 4 - top) * 1080 / (W - 2 * M)], { x: M, y: top, w: W - 2 * M, r: [48, 48, 0, 0], line: '#DEDAD3', shadow: { blur: 34, dy: 22, a: 0.1 } })
/** A dark screen on obsidian: the app's own background is the same #111317, so it needs no frame at all. */
const melt = (name, y0, top) => ui(name, [0, y0, 1080, y0 + H - top], { x: 0, y: top, w: W })

/** One of the app's bottom sheets, from its own top edge down to the lower edge of the picture. */
const sheet = (name, y0, top) => ui(name, [0, y0, 1080, y0 + H - top], { x: 0, y: top, w: W, r: [84, 84, 0, 0] })

/** A photo set lower than the top edge. Above it: the average colour of its own top rows, and the photo fades into that. */
async function sky(name, x0, y, h) {
  const m = await sharp(photo(name)).metadata(), k = h / m.height
  const { channels } = await sharp(await sharp(photo(name)).extract({ left: Math.round(x0), top: 0, width: Math.round(W / k), height: 60 }).toBuffer()).stats()
  const tone = `rgb(${channels.slice(0, 3).map(c => Math.round(c.mean)).join(',')})`
  return [rect(0, 0, W, H, tone), `<linearGradient id="skyg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#000"/><stop offset="1" stop-color="#fff"/></linearGradient>
<mask id="sky" maskUnits="userSpaceOnUse" x="0" y="${y}" width="${W}" height="${h}">${rect(0, y, W, 190, 'url(#skyg)')}${rect(0, y + 189, W, h - 189, '#fff')}</mask>`,
    `<g mask="url(#sky)">${await picture(photo(name), { crop: [x0, 0, W / k, m.height], x: 0, y, w: W, h, kind: 'photo' })}</g>`].join('\n')
}

async function set() {
  const cream = rect(0, 0, W, H, C.krem), night = rect(0, 0, W, H, C.obsidyen)
  await first('1-gundem')
  await second('2-widget')
  await feature('one-cikan')
  await slide('3-ozet', [cream, head('3-ozet', C.obsidyen), await panel('2-ozet-acik', 250, 575)])
  await slide('4-kaynaklar', [night, head('4-kaynaklar', C.krem), await melt('4-kaynaklar-koyu', SOURCES, 740)])
  await slide('5-dinle', [await sky('ruzgar', 470, 316, 1060), head('5-dinle', C.obsidyen),
    await sheet('5-oynatici-tam-acik', PLAYER, 800)])
  await slide('6-bildirimler', [night, head('6-bildirimler', C.krem), await melt('6-gelen-kutusu-koyu', 320, 655)])
  await slide('7-secimler', [cream, head('7-secimler', C.obsidyen, { note: false }), await panel('7-kategoriler', 242, 615)])
  await slide('8-okuma', [await sky('ay', 600, 470, 640), head('8-okuma', C.krem, { note: false }), await sheet('8-yazi-ayarlari-koyu', READING, 860)])
}
// Measured in a 1080 px wide capture: the end of the status bar, the top edge of the player and reading sheets,
// and the heading of the sources sheet, which shares the ground's colour.
const TOP = 105, PLAYER = 684, SOURCES = 1110, READING = 1176
await set()
