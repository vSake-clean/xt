// Test logiki ekranu (index.ux) z atrapami modułów zegarka.
import assert from 'node:assert/strict'
import fs from 'node:fs'
import path from 'node:path'
import os from 'node:os'

const root = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..')
const ux = fs.readFileSync(path.join(root, 'src/pages/index/index.ux'), 'utf8')
const script = ux.match(/<script>([\s\S]*)<\/script>/)[1]
  .replace("import storage from '@system.storage'", 'const storage = globalThis.__mocks.storage')
  .replace("import interconnect from '@system.interconnect'", 'const interconnect = globalThis.__mocks.interconnect')
  .split('../../common/').join(path.join(root, 'src/common/'))
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'wiad-'))
fs.writeFileSync(path.join(tmp, 'page.mjs'), script)

let clock = new Date(2026, 10, 29, 21, 40).getTime()
let timers = []
globalThis.setTimeout = (fn, ms) => { const t = { fn, at: clock + ms, on: true }; timers.push(t); return t }
Date.now = () => clock
function advance(ms) {
  const end = clock + ms
  for (;;) {
    const due = timers.filter((t) => t.on && t.at <= end).sort((a, b) => a.at - b.at)[0]
    if (!due) break
    clock = due.at; due.on = false; due.fn()
  }
  clock = end
}
const store = {}
const conn = { onmessage: null }
globalThis.__mocks = {
  storage: {
    get(o) { o.success(store[o.key] === undefined ? '' : store[o.key]) },
    set(o) { store[o.key] = o.value }
  },
  interconnect: { instance: () => conn }
}
const page = (await import(path.join(tmp, 'page.mjs'))).default

function mount(bus) {
  const vm = Object.assign({}, page, JSON.parse(JSON.stringify(page.private)))
  vm.$app = bus ? { $def: { bus } } : undefined
  vm.onInit()
  return vm
}
function tap(vm, id) { vm.hit(id); vm.hit(id); advance(500) }
function msg(i, extra) {
  return JSON.stringify(Object.assign({ v: 1, id: 'id' + i, p: 'com.whatsapp', a: 'WhatsApp', t: 'Osoba ' + i, m: 'Wiadomość numer ' + i, ts: clock }, extra || {}))
}
const text = (arr) => arr.map((g) => String.fromCharCode(parseInt(g.s.match(/_([0-9a-f]+)\.png$/)[1], 16))).join('')

let n = 0
function t(name, fn) { fn(); n++ }

t('pusto na starcie', () => {
  const vm = mount({ inbox: [], listener: null })
  assert.equal(vm.mode, 'list')
  assert.equal(vm.count, 0)
  assert.equal(vm.rv0, false)
})

t('wiadomość z chwili uruchomienia otwiera się od razu', () => {
  const bus = { inbox: [msg(1, { m: 'Kiedy wracasz? Obiad stygnie 😂' })], listener: null }
  const vm = mount(bus)
  assert.equal(vm.mode, 'msg')
  assert.equal(text(vm.hs), 'Osoba 1')
  assert.equal(text(vm.hm), 'WhatsApp · 21:40')
  assert.equal(vm.hb, '/common/img/a_wa.png')
  assert.ok(text(vm.l0).startsWith('Kiedy wracasz?'))
  assert.equal(JSON.parse(store.msgs).length, 1)
  assert.equal(bus.inbox.length, 0)
})

t('kolejna wiadomość przez listener, zapis i lista', () => {
  const bus = { inbox: [], listener: null }
  const vm = mount(bus)
  advance(10000)
  bus.inbox.push(msg(2, { p: 'com.facebook.orca', a: 'Messenger', t: 'Kasia' }))
  bus.listener()
  assert.equal(vm.mode, 'msg')
  assert.equal(vm.hb, '/common/img/a_ms.png')
  tap(vm, 'back')
  assert.equal(vm.mode, 'list')
  assert.equal(vm.count, 2)
  assert.equal(text(vm.n0), 'Kasia')
  assert.equal(text(vm.n1), 'Osoba 1')
  assert.equal(vm.rb0, '/common/img/a_ms.png')
})

t('nowa wiadomość zawsze pokazuje się od razu', () => {
  const bus = { inbox: [], listener: null }
  const vm = mount(bus)
  advance(10000)
  tap(vm, 'row:1')
  assert.equal(text(vm.hs), 'Osoba 1')
  bus.inbox.push(msg(3, { t: 'Nowy' }))
  bus.listener()
  assert.equal(vm.mode, 'msg')
  assert.equal(text(vm.hs), 'Nowy')
  tap(vm, 'back')
  assert.equal(text(vm.n0), 'Nowy')
})

t('zgubione wiadomości dochodzą z następną (prev), bez powtórek', () => {
  const bus = { inbox: [], listener: null }
  const vm = mount(bus)
  advance(10000)
  const before = vm.count
  const lost1 = JSON.parse(msg(40, { t: 'Zgubiona 1', ts: clock - 2000 }))
  const lost2 = JSON.parse(msg(41, { t: 'Zgubiona 2', ts: clock - 1000 }))
  const main = Object.assign(JSON.parse(msg(42, { t: 'Najnowsza', ts: clock })), { prev: [lost2, lost1] })
  bus.inbox.push(JSON.stringify(main))
  bus.listener()
  assert.equal(text(vm.hs), 'Najnowsza')
  tap(vm, 'back')
  assert.equal(vm.count, before + 3)
  assert.equal(text(vm.n0), 'Najnowsza')
  assert.equal(text(vm.n1), 'Zgubiona 2')
  assert.equal(text(vm.n2), 'Zgubiona 1')
  // ta sama paczka jeszcze raz: nic nowego i nie przeskakuje do wiadomości
  bus.inbox.push(JSON.stringify(main))
  bus.listener()
  assert.equal(vm.count, before + 3)
  assert.equal(vm.mode, 'list')
})

t('po powrocie do aplikacji dociąga zapisane w tle', () => {
  const vm = mount({ inbox: [], listener: null })
  advance(10000)
  const stored = JSON.parse(store.msgs)
  stored.unshift(JSON.parse(msg(50, { t: 'Zapisana w tle', ts: clock + 1000 })))
  store.msgs = JSON.stringify(stored)
  vm.onShow()
  assert.equal(text(vm.n0), 'Zapisana w tle')
})

t('długa wiadomość: strony treści', () => {
  const bus = { inbox: [], listener: null }
  const vm = mount(bus)
  advance(10000)
  bus.inbox.push(msg(4, { m: 'To jest bardzo długa wiadomość. '.repeat(20) }))
  bus.listener()
  assert.ok(vm.bpages >= 2)
  assert.equal(text(vm.bpg), '1/' + vm.bpages)
  const first = text(vm.l0)
  tap(vm, 'down')
  assert.equal(text(vm.bpg), '2/' + vm.bpages)
  assert.notEqual(text(vm.l0), first)
  tap(vm, 'up')
  assert.equal(text(vm.l0), first)
})

t('strony listy i kosz na dwa dotknięcia', () => {
  const bus = { inbox: [], listener: null }
  for (let i = 5; i < 12; i++) bus.inbox.push(msg(i))
  const vm = mount(bus)
  tap(vm, 'back')
  assert.ok(vm.pages >= 3)
  tap(vm, 'next')
  assert.equal(text(vm.pg), '2/' + vm.pages)
  tap(vm, 'clear')
  assert.equal(vm.trashImg, '/common/img/i_trash2.png')
  assert.ok(vm.count > 0)
  tap(vm, 'clear')
  assert.equal(vm.count, 0)
  assert.equal(JSON.parse(store.msgs).length, 0)
  advance(4000)
  assert.equal(vm.trashImg, '/common/img/i_trash.png')
})

t('bez dostępu do app.ux odbiera bezpośrednio', () => {
  const vm = mount(null)
  advance(10000)
  conn.onmessage({ data: msg(20, { t: 'Bezpośrednio' }) })
  assert.equal(text(vm.hs), 'Bezpośrednio')
  conn.onmessage({ data: 'śmieci' })
  assert.equal(vm.mode, 'msg')
  assert.equal(text(vm.hs), 'Bezpośrednio')
})

t('przycisk wstecz zegarka', () => {
  const vm = mount({ inbox: [msg(30)], listener: null })
  assert.equal(vm.onBackPress(), true)
  assert.equal(vm.mode, 'list')
  assert.equal(vm.onBackPress(), false)
})

fs.rmSync(tmp, { recursive: true, force: true })
console.log('OK:', n, 'testów ekranu')
