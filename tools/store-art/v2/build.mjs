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
function head(key, ink, { size = 134, y = 292, soft = ink === C.krem ? C.acikGri : C.gri, note = true } = {}) {
  const t = T[key], last = y + (t.baslik.length - 1) * size * 0.99
  return [symbol(M - 10, 62, 84, ink), note ? line(copy.not, { x: W - M, y: 116, size: 26, fill: soft, anchor: 'end' }) : '',
    title(t.baslik, { y, size, fill: ink }), line(t.alt, { y: Math.round(last + 88), size: 42, fill: soft })].join('\n')
}
const slide = (name, parts) => save(name, W, H, parts.join('\n'), OUT)

// ---------- Three directions, first two pictures and the feature graphic each ----------
const feature = {
  async A(name) {
    return save(name, 1024, 500, [rect(0, 0, 1024, 500, C.krem), lockup(96, 108, 168),
      title(copy.oneCikan.baslik, { x: 92, y: 296, size: 98, fill: C.obsidyen }), line(copy.not, { x: 96, y: 450, size: 17, fill: C.gri }),
      await ui('1-gundem-acik', [0, 90, 1080, 1190], { x: 588, y: 92, w: 400, r: [26, 26, 0, 0], line: '#DEDAD3', shadow: { blur: 22, dy: 14, a: 0.12 } })].join('\n'), OUT)
  },
  async B(name) {
    return save(name, 1024, 500, [rect(0, 0, 1024, 500, C.obsidyen), lockup(96, 108, 168, C.krem),
      title(copy.oneCikan.baslik, { x: 92, y: 296, size: 98, fill: C.krem }), line(copy.not, { x: 96, y: 450, size: 17, fill: C.acikGri }),
      await ui('1-gundem-koyu', [0, 90, 1080, 1190], { x: 588, y: 92, w: 400 })].join('\n'), OUT)
  },
  async C(name) {
    return save(name, 1024, 500, [await cover(photo('gozlemevi'), { x: 0, y: 0, w: 1024, h: 500, focus: [0.8, 0.8], zoom: 1.14 }),
      lockup(96, 108, 168, C.krem), title(copy.oneCikan.baslik, { x: 92, y: 296, size: 92, fill: C.krem }), line(copy.not, { x: 96, y: 450, size: 17, fill: C.krem }),
      await ui('1-gundem-acik', [0, 90, 1080, 1430], { x: 652, y: 92, w: 330, r: [26, 26, 0, 0], shadow: { blur: 26, dy: 12, a: 0.35, color: '#000' } })].join('\n'), OUT)
  },
}
async function directions() {
  await slide('A-1', [rect(0, 0, W, H, C.krem), head('1-gundem', C.obsidyen, { size: 200, y: 340 }),
    await ui('1-gundem-acik', [0, 90, 1080, 1476], { x: M, y: 720, w: W - 2 * M, r: [44, 44, 0, 0], line: '#DEDAD3', shadow: { blur: 34, dy: 22, a: 0.1 } })])
  await slide('A-2', [rect(0, 0, W, H, C.krem), head('2-widget', C.obsidyen),
    await cover(photo('kuzey-isiklari'), { x: M, y: 640, w: W - 2 * M, h: H - 640, focus: [0.62, 0.9], r: [56, 56, 0, 0] }),
    await widget('acik', 120, 750, 840)])
  await feature.A('A-one-cikan')
  await slide('B-1', [rect(0, 0, W, H, C.obsidyen), head('1-gundem', C.krem, { size: 200, y: 340 }),
    await ui('1-gundem-koyu', [0, 90, 1080, 1308], { x: 0, y: 702, w: W })])
  await slide('B-2', [rect(0, 0, W, H, C.obsidyen), head('2-widget', C.krem),
    await cover(photo('gece'), { x: 0, y: 1000, w: W, h: 920, focus: [0.9, 0.4] }),
    rect(0, 1000, W, 500, 'url(#g)'), `<linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${C.obsidyen}"/><stop offset="1" stop-color="${C.obsidyen}" stop-opacity="0"/></linearGradient>`,
    await widget('koyu', 60, 660, 960)])
  await feature.B('B-one-cikan')
  await first('C-1'); await second('C-2'); await feature.C('C-one-cikan')
}

// ---------- The chosen direction: Editorial Contrast ----------
const WIDGET = { acik: '3-widget-2', koyu: '3-widget-1' }
const widgetBox = [56.25, 115.5, 1023.75, 987.75] // the widget itself on the home screen, measured in the capture
async function widget(mode, x, y, w) {
  return ui(WIDGET[mode], widgetBox, { x, y, w, r: w * 0.066, shadow: { blur: 44, dy: 26, a: 0.42, color: '#05060A' } })
}
const first = name => (async () => slide(name, [
  await cover(photo('gozlemevi'), { x: 0, y: 0, w: W, h: 1250, focus: [0.985, 1] }), head('1-gundem', C.krem, { size: 196, y: 332, soft: C.krem }),
  await ui('1-gundem-acik', [0, 90, 1080, 1050], { x: 0, y: 960, w: W, r: [60, 60, 0, 0] })]))()
const second = name => (async () => slide(name, [
  await cover(photo('kuzey-isiklari'), { x: 0, y: 0, w: W, h: H, focus: [0.62, 0.3], zoom: 1.16 }), head('2-widget', C.krem, { soft: C.krem }),
  await widget('koyu', 54, 640, 972)]))()

/** A light screen on cream: rounded on top, running off the lower edge. */
const panel = (name, y0, top) => ui(name, [0, y0, 1080, y0 + (H + 4 - top) * 1080 / (W - 2 * M)], { x: M, y: top, w: W - 2 * M, r: [48, 48, 0, 0], line: '#DEDAD3', shadow: { blur: 34, dy: 22, a: 0.1 } })
/** A dark screen on obsidian: the app's own background is the same #111317, so it needs no frame at all. */
const melt = (name, y0, top) => ui(name, [0, y0, 1080, y0 + H - top], { x: 0, y: top, w: W })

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
  await slide('3-ozet', [cream, head('3-ozet', C.obsidyen), await panel('2-ozet-acik', 95, 650)])
  await slide('4-kaynaklar', [night, head('4-kaynaklar', C.krem), await melt('4-kaynaklar-koyu', 392, 640)])
  await slide('5-dinle', [await sky('ruzgar', 470, 340, 1060), head('5-dinle', C.obsidyen),
    await ui('5-oynatici-tam-acik', [0, PLAYER, 1080, PLAYER + 1020], { x: 0, y: 900, w: W, r: [73, 73, 0, 0] })])
  await slide('6-bildirimler', [night, head('6-bildirimler', C.krem), await melt('6-gelen-kutusu-koyu', 250, 700)])
  await slide('7-secimler', [cream, head('7-secimler', C.obsidyen, { note: false }), await panel('7-kategoriler', 262, 650)])
  await slide('8-okuma', [night, head('8-okuma', C.krem), await melt('8-okuma-koyu', 95, 600)])
}
const PLAYER = 659 // top edge of the player sheet in a 1080 px wide capture
if (WHAT !== 'set') await directions()
if (WHAT !== 'yonler') await set()
