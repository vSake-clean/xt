# EV Kalkulator (Android)

Kalkulator osiągów pojazdu elektrycznego: hulajnoga, rower, skuter/motor, gokart.

**Wpisujesz:**
- napięcie baterii (V),
- moc silnika w W lub kW,
- układ napędu: przód / tył / dwa silniki (każdy z własną mocą).

**Opcjonalnie:** prąd maks. baterii (A), prąd kontrolera na silnik (A), rozmiar koła (cale), pojemność (Ah) oraz wagę pojazdu.

**Tryby:**
- **Koło w powietrzu**: prędkość bez obciążenia.
- **Z obciążeniem**: z twoją wagą (domyślnie 80 kg).

**Pokazuje:**
- prędkość maksymalną,
- czasy 0–10/20/25/30/… km/h, do 90% prędkości maks. i na 100 m,
- wykres prędkości od czasu,
- siłę i moment na kole (przy starcie i przy prędkości maks.),
- obroty koła,
- prąd z baterii,
- szacowany zasięg przy kilku stałych prędkościach.

Wyniki liczą się na żywo, a wpisane dane zapisują się w telefonie.

## Wygląd
Styl karty danych technicznych:
- grafitowe tło i jeden kolor akcentu (bursztyn),
- płaskie wypełnienia, kwadratowe rogi, cienkie linie zamiast kart,
- liczby czcionką Roboto Condensed.

Ekran zawiera:
- prędkościomierz,
- schemat pojazdu, na którym dotknięcie koła dodaje lub zdejmuje silnik,
- szybkie wartości do wyboru pod każdym polem,
- suwak wagi,
- wykres z odczytem palcem,
- pasek z wynikiem przyklejony u góry przy przewijaniu.

Celowo bez gradientów, cieni, ikon, emoji, siatek kafelków i fioletu.

## Model (szacunek)
- Moc szczytowa = V × A kontrolera (na silnik), a bez tego moc z tabliczki silnika. Ogranicza ją prąd baterii, jeśli go podasz. Sprawność napędu to 85%.
- Opory to powietrze (CdA) i toczenie (Crr), dobrane do typu pojazdu.
- Bez KV silnika prędkość bez obciążenia jest szacowana z bilansu mocy (pojazd + 80 kg) × 1,15.
- Silnik ma stałą siłę do ok. 30% tej prędkości, potem stałą moc. Powyżej 80% siła spada do zera.
- Start ograniczony przyczepnością (μ = 0,9).

Gotowe APK: `EVKalkulator.apk` (w tym folderze).

Build: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk` (potrzebny `local.properties` z `sdk.dir`).
