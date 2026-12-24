// Builds the store set. Usage: node build.mjs SHOTS_DIR PHOTOS_DIR OUT_DIR [yonler|set|hepsi]
// SHOTS_DIR: PNGs from the store-v2-shots branch. PHOTOS_DIR: photos named as in photos.json. Copy: metinler.json.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { C, title, line, symbol, lockup, picture, cover, rect, save, sharp } from './kit.mjs'
const [SHOTS, PHOTOS, OUT, WHAT = 'hepsi'] = process.argv.slice(2)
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
function head(key, ink, { size = 148, y = 300, soft = ink === C.krem ? C.acikGri : C.gri, note = true } = {}) {
  const t = T[key], last = y + (t.baslik.length - 1) * size * 0.99
  return [symbol(M - 10, 62, 84, ink), note ? line(copy.not, { x: W - M, y: 116, size: 26, fill: soft, anchor: 'end' }) : '',
    title(t.baslik, { y, size, fill: ink }), line(t.alt, { y: Math.round(last + 92), size: 42, fill: soft })].join('\n')
}
const slide = (name, parts) => save(name, W, H, parts.join('\n'), OUT)

// ---------- Three directions, first two pictures and the feature graphic each ----------
const feature = {
  async A(name) {
    return save(name, 1024, 500, [rect(0, 0, 1024, 500, C.krem), lockup(96, 108, 168),
      title(copy.oneCikan.baslik, { x: 92, y: 290, size: 104, fill: C.obsidyen }),
      await ui('1-gundem-acik', [0, 72, 1080, 1130], { x: 560, y: 92, w: 420, r: [26, 26, 0, 0], line: '#DEDAD3', shadow: { blur: 22, dy: 14, a: 0.12 } })].join('\n'), OUT)
  },
  async B(name) {
    return save(name, 1024, 500, [rect(0, 0, 1024, 500, C.obsidyen), lockup(96, 108, 168, C.krem),
      title(copy.oneCikan.baslik, { x: 92, y: 290, size: 104, fill: C.krem }),
      await ui('1-gundem-koyu', [0, 72, 1080, 1130], { x: 560, y: 92, w: 420 })].join('\n'), OUT)
  },
  async C(name) {
    return save(name, 1024, 500, [await cover(photo('gozlemevi'), { x: 0, y: 0, w: 1024, h: 500, focus: [0.35, 0.72], zoom: 1.0 }),
      lockup(96, 108, 168, C.krem), title(copy.oneCikan.baslik, { x: 92, y: 290, size: 104, fill: C.krem }),
      await ui('1-gundem-acik', [0, 72, 1080, 1130], { x: 560, y: 92, w: 420, r: [26, 26, 0, 0], shadow: { blur: 26, dy: 12, a: 0.35, color: '#000' } })].join('\n'), OUT)
  },
}
async function directions() {
  await slide('A-1', [rect(0, 0, W, H, C.krem), head('1-gundem', C.obsidyen, { size: 200, y: 340 }),
    await ui('1-gundem-acik', [0, 72, 1080, 1420], { x: M, y: 720, w: W - 2 * M, r: [44, 44, 0, 0], line: '#DEDAD3', shadow: { blur: 34, dy: 22, a: 0.1 } })])
  await slide('A-2', [rect(0, 0, W, H, C.krem), head('2-widget', C.obsidyen),
    await cover(photo('kuzey-isiklari'), { x: M, y: 640, w: W - 2 * M, h: H - 640, focus: [0.62, 0.9], r: [56, 56, 0, 0] }),
    await widget('acik', 120, 750, 840)])
  await feature.A('A-one-cikan')
  await slide('B-1', [rect(0, 0, W, H, C.obsidyen), head('1-gundem', C.krem, { size: 200, y: 340 }),
    await ui('1-gundem-koyu', [0, 72, 1080, 1290], { x: 0, y: 702, w: W })])
  await slide('B-2', [rect(0, 0, W, H, C.obsidyen), head('2-widget', C.krem),
    await cover(photo('gece'), { x: 0, y: 1000, w: W, h: 920, focus: [0.9, 0.4] }),
    rect(0, 1000, W, 500, 'url(#g)'), `<linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${C.obsidyen}"/><stop offset="1" stop-color="${C.obsidyen}" stop-opacity="0"/></linearGradient>`,
    await widget('koyu', 60, 660, 960)])
  await feature.B('B-one-cikan')
  await first('C-1'); await second('C-2'); await feature.C('C-one-cikan')
}

// ---------- The chosen direction: Editorial Contrast ----------
const WIDGET = { acik: '3-widget-2', koyu: '3-widget-1' }
let widgetBox = [61, 67, 1019, 958]
async function widget(mode, x, y, w) {
  return ui(WIDGET[mode], widgetBox, { x, y, w, r: w * 0.066, shadow: { blur: 44, dy: 26, a: 0.42, color: '#05060A' } })
}
const first = name => (async () => slide(name, [
  await cover(photo('gozlemevi'), { x: 0, y: 0, w: W, h: 1120, focus: [0.99, 1] }), head('1-gundem', C.krem, { size: 200, y: 340, soft: C.krem }),
  await ui('1-gundem-acik', [0, 72, 1080, 1090], { x: 0, y: 936, w: W, r: [60, 60, 0, 0] })]))()
const second = name => (async () => slide(name, [
  await cover(photo('kuzey-isiklari'), { x: 0, y: 0, w: W, h: H, focus: [0.62, 0.5] }), head('2-widget', C.krem, { soft: C.krem }),
  await widget('koyu', 54, 640, 972)]))()

async function set() {
  await first('1-gundem'); await second('2-widget')
  await slide('3-ozet', [rect(0, 0, W, H, C.krem), head('3-ozet', C.obsidyen),
    await ui('2-ozet-acik', [0, 72, 1080, 1420], { x: M, y: 650, w: W - 2 * M, r: [44, 44, 0, 0], line: '#DEDAD3', shadow: { blur: 34, dy: 22, a: 0.1 } })])
}
if (WHAT !== 'set') await directions()
if (WHAT !== 'yonler') await set()
