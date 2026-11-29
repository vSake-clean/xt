// Podgląd ekranów w Chromium (tylko do sprawdzenia układu, nie jest częścią aplikacji).
//   node scripts/preview.mjs <wyjście.png>
import fs from 'node:fs'
import path from 'node:path'
import { createRequire } from 'node:module'
import { glyphs, ellipsize, wrap } from '../src/common/text.js'
import { badge, when } from '../src/common/store.js'
const require = createRequire(import.meta.url)
const { chromium } = require('playwright')

const root = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..')
const ux = fs.readFileSync(path.join(root, 'src/pages/index/index.ux'), 'utf8')
const tpl = ux.match(/<template>([\s\S]*)<\/template>/)[1]
const css = ux.match(/<style>([\s\S]*)<\/style>/)[1]
const now = new Date(2026, 10, 29, 21, 40).getTime()
const msgs = [
  { p: 'com.whatsapp', a: 'WhatsApp', t: 'Mama', m: 'Kiedy wracasz? Obiad już prawie gotowy 😂', ts: now - 120000 },
  { p: 'com.facebook.orca', a: 'Messenger', t: 'Kasia Nowak', m: 'Widziałeś to, co wysłałam? Zobacz koniecznie!', ts: now - 3600000 },
  { p: 'com.google.android.apps.messaging', a: 'Wiadomości', t: '+48 600 100 200', m: 'Twoja paczka czeka w paczkomacie.', ts: now - 7200000 },
  { p: 'org.telegram.messenger', a: 'Telegram', t: 'Grupa: Klasa 3B', m: 'Jutro sprawdzian z matmy, pamiętajcie!', ts: now - 86400000 * 2 }
]
const listState = { mode: 'list', count: 9, pages: 3, pg: glyphs('1/3', 's'), trashImg: '/common/img/i_trash.png' }
msgs.forEach((m, i) => {
  listState['rv' + i] = true
  listState['rb' + i] = badge(m.p)
  listState['n' + i] = glyphs(ellipsize(m.t, 'b', 222), 'b')
  listState['t' + i] = glyphs(when(m.ts, now), 's')
  listState['p' + i] = glyphs(ellipsize(m.m, 'r', 290), 'r')
})
const long = 'Cześć! Słuchaj, jutro o 17:00 spotykamy się pod szkołą, a potem idziemy razem na pizzę 🍕 do tej nowej knajpy przy rynku. Weź ze sobą trochę kasy, bo ostatnio było drogo. Daj znać, czy będziesz ❤️ Aha, i nie zapomnij o prezencie dla Ani, bo w sobotę ma urodziny.'
const lines = wrap(long, 'r', 330)
const msgState = { mode: 'msg', hb: badge('com.whatsapp'), hs: glyphs(ellipsize('Michał z klasy', 'b', 190), 'b'),
  hm: glyphs('WhatsApp · 21:38', 's'), bpages: Math.ceil(lines.length / 8), bpg: glyphs('1/' + Math.ceil(lines.length / 8), 's'),
  trashImg: '/common/img/i_trash.png' }
for (let k = 0; k < 8; k++) msgState['l' + k] = lines[k] ? glyphs(lines[k], 'r') : []
const empty = { mode: 'list', count: 0, pages: 1, pg: [], trashImg: '/common/img/i_trash.png' }
for (let i = 0; i < 4; i++) empty['rv' + i] = false
const states = [listState, msgState, empty]

const renderer = `
function ev(expr, ctx) { return Function(...Object.keys(ctx), 'return (' + expr + ')')(...Object.values(ctx)) }
function interp(s, ctx) { return s.replace(/\\{\\{([^}]*)\\}\\}/g, (_, e) => { const v = ev(e, ctx); return v == null ? '' : v }) }
function render(node, ctx, out) {
  if (node.nodeType === 3) { return }
  if (node.nodeType !== 1) return
  const f = node.getAttribute('for')
  if (f) {
    const m = f.match(/\\{\\{\\s*(?:\\((\\w+),\\s*(\\w+)\\)\\s+in\\s+)?(.+?)\\s*\\}\\}/)
    const list = ev(m[3], ctx) || []
    list.forEach((item, idx) => {
      const c = Object.assign({}, ctx)
      if (m[1]) { c[m[1]] = idx; c[m[2]] = item } else { c.$item = item; c.$idx = idx }
      emit(node, c, out)
    })
    return
  }
  emit(node, ctx, out)
}
function emit(node, ctx, out) {
  const cond = node.getAttribute('if')
  if (cond && !ev(cond.replace(/^\\{\\{|\\}\\}$/g, ''), ctx)) return
  const tn = node.tagName.toLowerCase(); const tag = (tn === 'image' || tn === 'img') ? 'img' : 'div'
  const el = document.createElement(tag)
  for (const a of node.attributes) {
    if (a.name === 'for' || a.name === 'if' || a.name.startsWith('@')) continue
    let v = interp(a.value, ctx)
    if (a.name === 'src') v = 'src' + v
    el.setAttribute(a.name, v)
  }
  for (const ch of node.childNodes) render(ch, ctx, el)
  out.appendChild(el)
}
`

const html = `<!doctype html><html><head><meta charset="utf-8"><style>
body { margin: 0; background: #444; display: flex; flex-wrap: wrap; gap: 16px; padding: 16px; width: ${3 * 390 + 4 * 16}px }
.screen { width: 390px; height: 450px; overflow: hidden; border-radius: 80px; position: relative }
.screen div { display: flex; box-sizing: border-box; flex-shrink: 0 }
.screen img { display: block; flex-shrink: 0 }
${css}
</style></head><body><template id="t">${tpl}</template><script>${renderer}
const states = ${JSON.stringify(states)}
const t = document.getElementById('t').content.firstElementChild
for (const s of states) { const box = document.createElement('div'); box.className = 'screen'; render(t, s, box); document.body.appendChild(box) }
</script></body></html>`
fs.mkdirSync(path.join(root, '.preview'), { recursive: true })
fs.writeFileSync(path.join(root, '.preview/index.html'), html)
try { fs.symlinkSync(path.join(root, 'src'), path.join(root, '.preview/src')) } catch (e) {}
const browser = await chromium.launch()
const page = await browser.newPage({ viewport: { width: 3 * 390 + 4 * 16, height: 450 + 32 }, deviceScaleFactor: 1 })
await page.goto('file://' + path.join(root, '.preview/index.html'))
await page.waitForTimeout(400)
const bad = await page.evaluate(() => {
  const res = []
  document.querySelectorAll('.screen').forEach((s, si) => {
    const r0 = s.getBoundingClientRect()
    s.querySelectorAll('*').forEach((e) => {
      const r = e.getBoundingClientRect()
      if (r.width && (r.bottom > r0.bottom + 0.5 || r.right > r0.right + 0.5)) res.push(si + ':' + e.className + ' ' + Math.round(r.bottom - r0.top))
      if (e.tagName === 'IMG' && e.naturalWidth === 0) res.push(si + ': brak obrazka ' + e.getAttribute('src'))
    })
  })
  return res
})
console.log(bad.length ? bad.slice(0, 20).join('\n') : 'układ OK')
await page.screenshot({ path: process.argv[2] || path.join(root, 'podglad.png') })
await browser.close()
