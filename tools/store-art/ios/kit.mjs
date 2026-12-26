// Building blocks for the App Store pictures: brand colours, type, the official symbol and image crops.
// From tools/store-art/v2/kit.mjs of store/visuals-v2 (Android's set); only the output size differs.
// Every picture is an SVG first (editable in Figma, Illustrator or Inkscape), then a PNG.
import fs from 'node:fs'
import path from 'node:path'
import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
const here = path.dirname(fileURLToPath(import.meta.url))
const require = createRequire(process.env.STORE_ART_MODULES ? path.join(process.env.STORE_ART_MODULES, 'x.js') : import.meta.url)
const sharp = require('sharp')
const { Resvg } = require('@resvg/resvg-js')

export const C = { obsidyen: '#111317', krem: '#F4F1EA', kiremit: '#EB4E2D', kagit: '#FFFEFA', gri: '#56514B', acikGri: '#CAC4BD' }
/** Drawn on Android's 1080 px grid, delivered at the 6.9 inch size App Store Connect asks for. */
export const OUT_W = 1320, OUT_H = 2868, K = OUT_W / 1080
const FONTS = process.env.INTER_DIR || '/usr/share/fonts/opentype/inter'
const fontFiles = ['InterDisplay-SemiBold.otf', 'InterDisplay-Medium.otf', 'Inter-Medium.otf', 'Inter-Regular.otf'].map(f => path.join(FONTS, f))
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;')
let uid = 0

/** Headline lines, left aligned. A trailing mark (. or ?) is drawn in Kiremit: the "öz", the one accent of the campaign. On a Kiremit ground it is Obsidyen. */
export function title(lines, { x = 72, y, size = 140, fill, lead = 0.99, track = -0.042, anchor = 'start', mark = C.kiremit }) {
  return lines.map((l, i) => {
    const m = i === lines.length - 1 && l.match(/^(.*?)([.?])$/)
    const body = m ? `${esc(m[1])}<tspan fill="${mark}">${m[2]}</tspan>` : esc(l)
    return `<text x="${x}" y="${Math.round(y + i * size * lead)}" font-family="Inter Display" font-weight="600" font-size="${size}" letter-spacing="${(size * track).toFixed(2)}" fill="${fill}" text-anchor="${anchor}">${body}</text>`
  }).join('\n')
}
export function line(text, { x = 72, y, size = 42, fill, weight = 500, anchor = 'start', family = 'Inter', track = -0.012, opacity = 1 }) {
  return [].concat(text).map((t, i) => `<text x="${x}" y="${y + i * Math.round(size * 1.32)}" font-family="${family}" font-weight="${weight}" font-size="${size}" letter-spacing="${(size * track).toFixed(2)}" fill="${fill}" fill-opacity="${opacity}" text-anchor="${anchor}">${esc(t)}</text>`).join('\n')
}

const brand = path.join(here, '../../../docs/brand')
const inner = f => fs.readFileSync(path.join(brand, f), 'utf8').replace(/<\/?svg[^>]*>/g, '')
/** The approved symbol, straight from docs/brand. Only its ink colour changes, as in the brand's own dark file. mono = one colour, as in the brand's monochrome icon, for a Kiremit ground. */
export function symbol(x, y, h, ink = C.obsidyen, mono = false) {
  const k = h / 100
  const art = inner('gozet-symbol.svg').replaceAll('#111317', ink)
  return `<g transform="translate(${x} ${y}) scale(${k})">${mono ? art.replaceAll(C.kiremit, ink) : art}</g>`
}
/** The approved lockup without its background plate. Artwork box in the 250 x 130 source: x 21.6–224.5, y 36.5–95.9. */
export function lockup(x, y, w, ink = C.obsidyen) {
  const f = ink === C.obsidyen ? 'gozet-lockup-light.svg' : 'gozet-lockup-dark.svg'
  const k = w / 202.9
  return `<g transform="translate(${x} ${y}) scale(${k}) translate(-21.62 -36.53)">${inner(f).replace(/<rect width="250" height="130"[^>]*\/>/, '')}</g>`
}

const cache = new Map()
async function dataUri(file, crop, outW, kind, blur) {
  const key = JSON.stringify([file, crop, outW, kind, blur])
  if (!cache.has(key)) cache.set(key, (async () => {
    let s = sharp(file)
    if (crop) s = s.extract({ left: Math.round(crop[0]), top: Math.round(crop[1]), width: Math.round(crop[2]), height: Math.round(crop[3]) })
    if (outW) s = s.resize({ width: Math.round(outW), kernel: 'lanczos3' })
    if (blur) s = sharp(await s.png().toBuffer()).blur(blur)
    const buf = kind === 'photo' ? await s.jpeg({ quality: 93, chromaSubsampling: '4:4:4' }).toBuffer() : await s.removeAlpha().png().toBuffer()
    return `data:image/${kind === 'photo' ? 'jpeg' : 'png'};base64,${buf.toString('base64')}`
  })())
  return cache.get(key)
}
/**
 * Places part of a screen or a photo. crop = [x, y, w, h] in the source's pixels; the height follows from the width.
 * r = one radius or [top-left, top-right, bottom-right, bottom-left]. line = hairline colour round the edge.
 */
export async function picture(file, { crop, x, y, w, h, r = 0, kind = 'ui', line: edge, shadow, opacity = 1, blur }) {
  const meta = await sharp(file).metadata()
  crop ||= [0, 0, meta.width, meta.height]
  h ||= w * crop[3] / crop[2]
  const R = Array.isArray(r) ? r : [r, r, r, r]
  const d = `M${x + R[0]} ${y}H${x + w - R[1]}a${R[1]} ${R[1]} 0 0 1 ${R[1]} ${R[1]}V${y + h - R[2]}a${R[2]} ${R[2]} 0 0 1 ${-R[2]} ${R[2]}H${x + R[3]}a${R[3]} ${R[3]} 0 0 1 ${-R[3]} ${-R[3]}V${y + R[0]}a${R[0]} ${R[0]} 0 0 1 ${R[0]} ${-R[0]}Z`
  const id = `k${++uid}`
  const uri = await dataUri(file, crop, w * K, kind, blur)
  return `${shadow ? `<filter id="s${id}" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="${shadow.blur}"/></filter><path d="${d}" transform="translate(0 ${shadow.dy})" fill="${shadow.color || '#1A120B'}" fill-opacity="${shadow.a}" filter="url(#s${id})"/>` : ''}
<clipPath id="${id}"><path d="${d}"/></clipPath><image x="${x}" y="${y}" width="${w}" height="${h}" preserveAspectRatio="none" href="${uri}" clip-path="url(#${id})" opacity="${opacity}"/>${edge ? `<path d="${d}" fill="none" stroke="${edge}" stroke-width="1.5"/>` : ''}`
}
/** Covers a box with a photo, keeping its proportions. focus = [0..1, 0..1]. */
export async function cover(file, { x, y, w, h, focus = [0.5, 0.5], zoom = 1, r = 0 }) {
  const m = await sharp(file).metadata()
  const k = Math.max(w / m.width, h / m.height) * zoom
  const cw = w / k, ch = h / k
  return picture(file, { crop: [(m.width - cw) * focus[0], (m.height - ch) * focus[1], cw, ch], x, y, w, h, r, kind: 'photo' })
}
export const rect = (x, y, w, h, fill, extra = '') => `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${fill}" ${extra}/>`

export async function save(name, w, h, body, outDir) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${OUT_W}" height="${OUT_H}" viewBox="0 0 ${w} ${h}">\n${body}\n</svg>`
  fs.mkdirSync(path.join(outDir, 'svg'), { recursive: true }); fs.mkdirSync(path.join(outDir, 'png'), { recursive: true })
  fs.writeFileSync(path.join(outDir, 'svg', name + '.svg'), svg)
  const png = new Resvg(svg, { font: { loadSystemFonts: false, fontFiles, defaultFontFamily: 'Inter' }, imageRendering: 0, textRendering: 2 }).render().asPng()
  // 24-bit PNG without alpha, as App Store Connect asks for.
  await sharp(png).flatten({ background: '#000' }).removeAlpha().png({ compressionLevel: 9 }).toFile(path.join(outDir, 'png', name + '.png'))
  return path.join(outDir, 'png', name + '.png')
}
export { sharp }
