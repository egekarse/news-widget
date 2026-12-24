// The 512 x 512 Play icon from the approved vector. Full square: Play rounds the corners and adds the shadow itself.
// Usage: node icon.mjs OUT.png
import fs from 'node:fs'
import path from 'node:path'
import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
const here = path.dirname(fileURLToPath(import.meta.url))
const require = createRequire(process.env.STORE_ART_MODULES ? path.join(process.env.STORE_ART_MODULES, 'x.js') : import.meta.url)
const { Resvg } = require('@resvg/resvg-js')
const svg = fs.readFileSync(path.join(here, '../../../docs/brand/gozet-icon-light.svg'), 'utf8')
fs.writeFileSync(process.argv[2], new Resvg(svg, { fitTo: { mode: 'width', value: 512 } }).render().asPng())
