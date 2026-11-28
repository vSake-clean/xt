# Operator — zdalne sterowanie telefonem (dla kolejnej sesji cloud)

Ten folder zawiera wszystko, czego potrzebuje **inna sesja Claude w chmurze**, aby
— po podaniu kodu sesji przez właściciela — przejąć jawną, pełną kontrolę nad
telefonem z zainstalowaną aplikacją **Zdalna Pomoc** (`../ZdalnaPomoc.apk`).

To narzędzie JAWNEJ zdalnej pomocy (jak TeamViewer QuickSupport): właściciel sam
instaluje aplikację, włącza usługę dostępności i uruchamia sesję, a przez cały czas
widzi trwałe powiadomienie z przyciskiem „ZATRZYMAJ SESJĘ".

## Szybki start

```bash
# 1. Repozytorium vSake-clean/xt jest już dostępne w sesji; wejdź do operatora:
cd zdalnapomoc/operator

# 2. Ustaw kod sesji podany przez właściciela (pola "Temat" i "Token" z aplikacji):
export TEL_BASE=zp-xxxxxxxxxx
export TEL_TOKEN=xxxxxxxx
export TEL_OUTDIR=./_shots      # gdzie zapisywać zrzuty (opcjonalnie)
mkdir -p "$TEL_OUTDIR"

# 3. Sprawdź łączność i zrób pierwszy zrzut:
./tel.sh ping
./tel.sh shot ekran.jpg
```

Następnie **obejrzyj `ekran.jpg`** (narzędziem Read/obrazkowym) i działaj pętlą:
zrzut → decyzja → polecenie → zrzut.

## Polecenia

| Komenda | Opis |
|---|---|
| `./tel.sh ping` | test łączności (odpowiedź `pong`) |
| `./tel.sh shot [plik.jpg]` | zrzut ekranu → plik |
| `./tel.sh tap X Y` | dotknięcie |
| `./tel.sh longpress X Y` | długie przytrzymanie |
| `./tel.sh swipe X1 Y1 X2 Y2 [DUR]` | przewinięcie / gest |
| `./tel.sh text "tekst"` | wpisanie w aktywne pole |
| `./tel.sh enter` | zatwierdzenie (np. wyszukiwanie) |
| `./tel.sh key back\|home\|recents\|notifications\|quicksettings\|lock\|power` | akcja globalna |
| `./tel.sh taptext "Napis"` | znajdź element po tekście i dotknij |
| `./tel.sh launch pakiet_lub_nazwa` | uruchom aplikację |
| `./tel.sh apps` | lista aplikacji (JSON) |
| `./tel.sh dump` | widoczne elementy z **realnymi** współrzędnymi (JSON) |
| `./tel.sh raw '{"cmd":...}'` | dowolne polecenie |

## KLUCZOWE: współrzędne

- Dotknięcia (`tap`, `swipe`) używają **rzeczywistych pikseli ekranu** telefonu
  (np. szerokość ~1080).
- **Zrzut ekranu jest przeskalowany** (dłuższy bok = 900 px). **Nie** bierz
  współrzędnych wprost z obrazka.
- Realne pozycje bierz z `./tel.sh dump` — każdy element ma `cx`, `cy` (środek)
  i `b` = `"left,top,right,bottom"`. Albo używaj `taptext` (dla elementów z tekstem)
  oraz `key` dla przycisków systemowych.
- Przeliczenie z obrazka na realne: `realX ≈ imgX * (szer_realna / szer_obrazka)`.
  Szerokość realną odczytasz z `dump` (największe `right`, zwykle 1080).

## Wskazówki

- Przyciski odtwarzacza (np. pełny ekran w YouTube) **auto-znikają po ~3 s**.
  Wyślij dwa dotknięcia pod rząd (odsłonięcie + właściwy przycisk) **bez** zrzutu
  pośredniego, potem dopiero zrzut.
- Publiczne IP kontenera bywa ograniczane przez ntfy (HTTP 429). `tel.sh` sam ponawia
  z odczekaniem — po prostu rozkładaj polecenia w czasie.
- Pola wyszukiwania: `launch` aplikacji → dotknij lupy → `text "fraza"` → `enter`.
- Kończ, gdy właściciel powie. On może też zatrzymać sesję przyciskiem w powiadomieniu
  lub wygenerować „Nowy kod" (unieważnia stary).
