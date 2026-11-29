// Lista wiadomości (czysty JS, testowalny).
// Telefon wysyła przez Gadgetbridge tekst JSON:
//   {"v":1,"id":"…","p":"com.whatsapp","a":"WhatsApp","t":"Mama","m":"Kiedy wracasz?","ts":1764450000000}

export const MAX_MESSAGES = 30

const BADGES = {
  'com.whatsapp': 'wa',
  'com.whatsapp.w4b': 'wa',
  'com.facebook.orca': 'ms',
  'com.facebook.mlite': 'ms',
  'org.telegram.messenger': 'tg',
  'org.telegram.messenger.web': 'tg',
  'com.instagram.android': 'ig',
  'com.snapchat.android': 'sc',
  'com.discord': 'dc',
  'org.thoughtcrime.securesms': 'sg',
  'com.google.android.apps.messaging': 'sms',
  'com.samsung.android.messaging': 'sms',
  'com.android.mms': 'sms',
  'com.android.messaging': 'sms'
}

export function badge(pkg) {
  return '/common/img/a_' + (BADGES[pkg] || 'app') + '.png'
}

function str(v, max) {
  return typeof v === 'string' ? v.slice(0, max) : ''
}

// Zamienia tekst od telefonu na wiadomość albo null, gdy to nie wiadomość.
export function parsePayload(text) {
  let o
  try {
    o = typeof text === 'string' ? JSON.parse(text) : text
  } catch (e) {
    return null
  }
  if (!o || typeof o !== 'object') return null
  const msg = {
    id: str(o.id, 80),
    p: str(o.p, 120),
    a: str(o.a, 40) || 'Aplikacja',
    t: str(o.t, 120),
    m: str(o.m, 1000),
    ts: typeof o.ts === 'number' && o.ts > 0 ? o.ts : Date.now()
  }
  if (!msg.t && !msg.m) return null
  if (!msg.id) msg.id = msg.p + '|' + msg.t + '|' + msg.m + '|' + msg.ts
  return msg
}

// Dodaje wiadomość na początek listy, bez powtórzeń, najwyżej MAX_MESSAGES.
export function addMessage(list, msg) {
  const out = [msg]
  for (let i = 0; i < list.length && out.length < MAX_MESSAGES; i++) {
    const m = list[i]
    if (m.id === msg.id) continue
    if (m.p === msg.p && m.t === msg.t && m.m === msg.m && Math.abs(m.ts - msg.ts) < 10000) continue
    out.push(m)
  }
  return out
}

// Telefon dokłada do każdej wiadomości kilka poprzednich ("prev"), żeby
// zgubione po drodze doszły z następną. Zwraca [najnowsza, ...poprzednie].
export function parseBatch(text) {
  let o
  try {
    o = typeof text === 'string' ? JSON.parse(text) : text
  } catch (e) {
    return []
  }
  const out = []
  const main = parsePayload(o)
  if (main) out.push(main)
  if (o && Array.isArray(o.prev)) {
    for (let i = 0; i < o.prev.length && i < 5; i++) {
      const m = parsePayload(o.prev[i])
      if (m) out.push(m)
    }
  }
  return out
}

// Dodaje wiadomości z paczki; zwraca nową listę i czy była w niej nowa.
export function addBatch(list, batch) {
  let fresh = false
  for (let i = batch.length - 1; i >= 0; i--) {
    const m = batch[i]
    let known = false
    for (let k = 0; k < list.length; k++) {
      if (list[k].id === m.id) {
        known = true
        break
      }
    }
    if (!known) {
      if (i === 0) fresh = true
      list = addMessage(list, m)
    }
  }
  // starsze, które doszły później, ustaw według czasu
  list = list.slice().sort(function (a, b) {
    return b.ts - a.ts
  })
  return { list: list, fresh: fresh }
}

export function parseList(text) {
  try {
    const raw = JSON.parse(text)
    if (!Array.isArray(raw)) return []
    const out = []
    for (let i = 0; i < raw.length && out.length < MAX_MESSAGES; i++) {
      const m = parsePayload(raw[i])
      if (m) out.push(m)
    }
    return out
  } catch (e) {
    return []
  }
}

function two(n) {
  return n < 10 ? '0' + n : String(n)
}

// "21:33" dla dzisiejszych, "29.11" dla starszych.
export function when(ts, now) {
  const d = new Date(ts)
  const n = new Date(now || Date.now())
  if (d.getFullYear() === n.getFullYear() && d.getMonth() === n.getMonth() && d.getDate() === n.getDate()) {
    return two(d.getHours()) + ':' + two(d.getMinutes())
  }
  return two(d.getDate()) + '.' + two(d.getMonth() + 1)
}
