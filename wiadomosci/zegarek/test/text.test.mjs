import assert from 'node:assert/strict'
import { clean, width, glyphs, ellipsize, wrap, has } from '../src/common/text.js'
import { parsePayload, addMessage, parseList, parseBatch, addBatch, when, badge, MAX_MESSAGES } from '../src/common/store.js'
import { GLYPHS } from '../src/common/glyphs.js'

let n = 0
function t(name, fn) { fn(); n++ }

t('polskie znaki są w każdym zestawie', () => {
  for (const set of ['b', 'r', 's']) {
    for (const ch of 'ĄĆĘŁŃÓŚŹŻąćęłńóśźż aZ09?!…') assert.ok(has(set, ch), set + ' ' + ch)
  }
})

t('emoji i obce znaki', () => {
  assert.equal(clean('Hej 😂👍', 'r'), 'Hej xD(y)')
  assert.equal(clean('❤️ ok', 'r'), '<3 ok')
  assert.equal(clean('Café über', 'r'), 'Cafe uber')
  assert.equal(clean('a🦄b', 'r'), 'ab')
  assert.equal(clean('漢', 'r'), '?')
  assert.equal(clean('👍🏽', 'r'), '(y)')
  assert.equal(clean('a\tb\r\nc', 'r'), 'a b \nc')
})

t('obrazki znaków', () => {
  const g = glyphs('Aż', 'b')
  assert.equal(g.length, 2)
  assert.equal(g[0].s, '/common/img/b_41.png')
  assert.equal(g[1].s, '/common/img/b_17c.png')
  assert.equal(g[0].w, GLYPHS.b.w.A)
  assert.equal(width('Aż', 'b'), g[0].w + g[1].w)
})

t('skracanie z wielokropkiem', () => {
  assert.equal(ellipsize('Mama', 'b', 200), 'Mama')
  const e = ellipsize('Bardzo długa nazwa nadawcy wiadomości', 'b', 120)
  assert.ok(e.endsWith('…'))
  assert.ok(width(e, 'b') <= 120)
})

t('zawijanie wierszy', () => {
  const lines = wrap('Cześć! Kiedy wracasz do domu? Obiad jest już gotowy i stygnie na stole.', 'r', 200)
  assert.ok(lines.length >= 3)
  for (const l of lines) assert.ok(width(l, 'r') <= 200, l)
  assert.equal(lines.join(' '), 'Cześć! Kiedy wracasz do domu? Obiad jest już gotowy i stygnie na stole.')
  const long = wrap('a'.repeat(100), 'r', 100)
  for (const l of long) assert.ok(width(l, 'r') <= 100)
  assert.equal(long.join(''), 'a'.repeat(100))
  assert.deepEqual(wrap('raz\ndwa', 'r', 300), ['raz', 'dwa'])
  assert.deepEqual(wrap('', 'r', 300), [''])
})

t('wiadomość od telefonu', () => {
  const m = parsePayload('{"v":1,"id":"x1","p":"com.whatsapp","a":"WhatsApp","t":"Mama","m":"Hej","ts":1000}')
  assert.equal(m.t, 'Mama')
  assert.equal(m.a, 'WhatsApp')
  assert.equal(badge(m.p), '/common/img/a_wa.png')
  assert.equal(badge('com.nieznana'), '/common/img/a_app.png')
  assert.equal(parsePayload('zepsute'), null)
  assert.equal(parsePayload('{"a":"X"}'), null)
  assert.ok(parsePayload('{"m":"bez nadawcy"}').id)
})

t('lista: najnowsze na górze, bez powtórzeń, limit', () => {
  let list = []
  for (let i = 0; i < 40; i++) list = addMessage(list, parsePayload({ id: 'm' + i, t: 'A', m: 'tekst ' + i, ts: i * 100000 }))
  assert.equal(list.length, MAX_MESSAGES)
  assert.equal(list[0].id, 'm39')
  list = addMessage(list, parsePayload({ id: 'm39', t: 'A', m: 'tekst 39', ts: 3900000 }))
  assert.equal(list.filter((x) => x.id === 'm39').length, 1)
  const back = parseList(JSON.stringify(list))
  assert.equal(back.length, MAX_MESSAGES)
  assert.deepEqual(parseList('nie json'), [])
})

t('godzina albo data', () => {
  const now = new Date(2026, 10, 29, 21, 40).getTime()
  assert.equal(when(new Date(2026, 10, 29, 9, 5).getTime(), now), '09:05')
  assert.equal(when(new Date(2026, 10, 28, 9, 5).getTime(), now), '28.11')
})

t('paczka z poprzednimi wiadomościami', () => {
  const raw = JSON.stringify({ id: 'c', t: 'C', m: 'trzecia', ts: 3000, prev: [{ id: 'b', t: 'B', m: 'druga', ts: 2000 }, 'zle', { id: 'a', t: 'A', m: 'pierwsza', ts: 1000 }] })
  const b = parseBatch(raw)
  assert.deepEqual(b.map((m) => m.id), ['c', 'b', 'a'])
  let r = addBatch([parsePayload({ id: 'a', t: 'A', m: 'pierwsza', ts: 1000 })], b)
  assert.deepEqual(r.list.map((m) => m.id), ['c', 'b', 'a'])
  assert.equal(r.fresh, true)
  r = addBatch(r.list, b)
  assert.equal(r.fresh, false)
  assert.equal(r.list.length, 3)
  assert.deepEqual(parseBatch('nie json'), [])
})

console.log('OK:', n, 'testów')
