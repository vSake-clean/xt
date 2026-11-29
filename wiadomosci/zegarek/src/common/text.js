// Tekst z obrazków pojedynczych znaków (czysty JS, testowalny).
// Zegarek nie rysuje tekstu, więc każda litera to osobny obrazek
// /common/img/<zestaw>_<kod hex>.png o szerokości z GLYPHS.

import { GLYPHS } from './glyphs.js'

const IMG = '/common/img/'

// Popularne emoji zamieniane na tekst, resztę emoji pomijamy.
const EMOJI = {
  0x1F602: 'xD', 0x1F923: 'xD', 0x1F600: ':)', 0x1F603: ':)', 0x1F604: ':D', 0x1F601: ':D',
  0x1F642: ':)', 0x1F60A: ':)', 0x263A: ':)', 0x1F609: ';)', 0x1F61B: ':P', 0x1F61C: ';P',
  0x1F622: ":'(", 0x1F62D: ":'(", 0x1F641: ':(', 0x2639: ':(', 0x1F620: '>:(', 0x1F621: '>:(',
  0x1F618: ':*', 0x1F617: ':*', 0x1F62E: ':O', 0x1F632: ':O', 0x1F610: ':|', 0x1F60E: 'B)',
  0x2764: '<3', 0x1F495: '<3', 0x1F496: '<3', 0x1F497: '<3', 0x1F499: '<3', 0x1F49A: '<3',
  0x1F49B: '<3', 0x1F49C: '<3', 0x1F5A4: '<3', 0x1F90D: '<3', 0x2665: '<3', 0x1F60D: '<3',
  0x1F44D: '(y)', 0x1F44E: '(n)', 0x1F44C: 'OK', 0x1F44B: 'hej', 0x1F64F: 'dzięki',
  0x1F525: '!', 0x1F4AF: '100', 0x2705: 'OK', 0x274C: 'X', 0x1F914: 'hmm', 0x1F644: '-_-',
  0x1F605: ':)', 0x1F606: 'xD', 0x1F607: ':)', 0x1F970: '<3', 0x1F929: ':D', 0x1F973: ':D'
}

// Litery z akcentami spoza polskiego alfabetu -> bez akcentu.
const ACCENTS = {
  'á': 'a', 'à': 'a', 'â': 'a', 'ä': 'a', 'ã': 'a', 'å': 'a', 'č': 'c', 'ç': 'c', 'ď': 'd',
  'é': 'e', 'è': 'e', 'ê': 'e', 'ë': 'e', 'ě': 'e', 'í': 'i', 'ì': 'i', 'î': 'i', 'ï': 'i',
  'ľ': 'l', 'ň': 'n', 'ñ': 'n', 'ô': 'o', 'ö': 'o', 'ò': 'o', 'õ': 'o', 'ő': 'o', 'ř': 'r',
  'š': 's', 'ş': 's', 'ß': 'ss', 'ť': 't', 'ú': 'u', 'ù': 'u', 'û': 'u', 'ü': 'u', 'ů': 'u',
  'ű': 'u', 'ý': 'y', 'ÿ': 'y', 'ž': 'z', 'Á': 'A', 'À': 'A', 'Â': 'A', 'Ä': 'A', 'Č': 'C',
  'Ç': 'C', 'É': 'E', 'È': 'E', 'Ê': 'E', 'Ě': 'E', 'Í': 'I', 'Ö': 'O', 'Ř': 'R', 'Š': 'S',
  'Ú': 'U', 'Ü': 'U', 'Ý': 'Y', 'Ž': 'Z', '“': '„', '″': '"', '′': "'", '×': 'x', '•': '·'
}

export function has(set, ch) {
  return Object.prototype.hasOwnProperty.call(GLYPHS[set].w, ch)
}

// Zamienia tekst na znaki, które zegarek umie pokazać.
export function clean(str, set) {
  set = set || 'r'
  const s = String(str == null ? '' : str)
  let out = ''
  for (let i = 0; i < s.length; i++) {
    let code = s.charCodeAt(i)
    let ch = s.charAt(i)
    if (code >= 0xD800 && code <= 0xDBFF && i + 1 < s.length) {
      code = (code - 0xD800) * 0x400 + (s.charCodeAt(i + 1) - 0xDC00) + 0x10000
      i++
    }
    if (code === 0xFE0F || code === 0x200D || (code >= 0x1F3FB && code <= 0x1F3FF)) continue
    if (EMOJI[code]) {
      out += EMOJI[code]
      continue
    }
    if (code > 0xFFFF || (code >= 0x2600 && code <= 0x27BF)) continue
    if (ch === '\n' || ch === '\r' || ch === '\t') {
      out += ch === '\n' ? '\n' : ' '
      continue
    }
    if (has(set, ch)) out += ch
    else if (ACCENTS[ch] !== undefined && has(set, ACCENTS[ch].charAt(0))) out += ACCENTS[ch]
    else out += '?'
  }
  return out
}

export function width(str, set) {
  const w = GLYPHS[set].w
  let total = 0
  for (let i = 0; i < str.length; i++) total += w[str.charAt(i)] || 0
  return total
}

// Obrazki dla gotowego (oczyszczonego) tekstu: [{ s: ścieżka, w: szerokość }]
export function glyphs(str, set) {
  const w = GLYPHS[set].w
  const out = []
  for (let i = 0; i < str.length; i++) {
    const ch = str.charAt(i)
    if (w[ch] === undefined) continue
    out.push({ s: IMG + set + '_' + ch.charCodeAt(0).toString(16) + '.png', w: w[ch] })
  }
  return out
}

// Skraca tekst do szerokości, dodając "…" na końcu.
export function ellipsize(str, set, maxW) {
  str = clean(str, set).replace(/\s+/g, ' ').trim()
  if (width(str, set) <= maxW) return str
  const dots = '…'
  const avail = maxW - width(dots, set)
  let out = ''
  let w = 0
  const tw = GLYPHS[set].w
  for (let i = 0; i < str.length; i++) {
    const cw = tw[str.charAt(i)] || 0
    if (w + cw > avail) break
    out += str.charAt(i)
    w += cw
  }
  return out.replace(/\s+$/, '') + dots
}

// Zawija tekst do linii o szerokości maxW (słowa, a za długie słowa tnie).
export function wrap(str, set, maxW) {
  const text = clean(str, set)
  const lines = []
  const paras = text.split('\n')
  for (let p = 0; p < paras.length; p++) {
    const words = paras[p].replace(/\s+/g, ' ').trim().split(' ')
    let line = ''
    for (let i = 0; i < words.length; i++) {
      let word = words[i]
      if (!word) continue
      const cand = line ? line + ' ' + word : word
      if (width(cand, set) <= maxW) {
        line = cand
        continue
      }
      if (line) {
        lines.push(line)
        line = ''
      }
      // słowo dłuższe niż linia: tnij na kawałki
      while (width(word, set) > maxW) {
        let cut = ''
        for (let k = 0; k < word.length; k++) {
          if (width(cut + word.charAt(k), set) > maxW) break
          cut += word.charAt(k)
        }
        if (!cut) cut = word.charAt(0)
        lines.push(cut)
        word = word.slice(cut.length)
      }
      line = word
    }
    if (line || paras.length === 1) lines.push(line)
  }
  while (lines.length > 1 && lines[lines.length - 1] === '') lines.pop()
  return lines
}
