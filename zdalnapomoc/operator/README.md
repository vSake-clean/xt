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
| `./tel.sh done ["tekst"]` | **górny pasek „✓ Claude skończył pracować"** — znika przy dotknięciu ekranu lub jakimkolwiek ruchu na nim (uruchamiaj po każdym skończonym zadaniu) |
| `./tel.sh banner "tekst"` | dowolny górny pasek (jak wyżej, własny tekst) |
| `./tel.sh show "tekst" [sek]` | panel z tekstem na środku ekranu (dotknij, by zamknąć) |
| `./tel.sh image URL [sek]` | wyświetl obraz spod URL na środku ekranu |
| `./tel.sh clearoverlay` | usuń nakładki |
| `./tel.sh raw '{"cmd":...}'` | dowolne polecenie |

**Nakładki (`done`, `banner`, `show`, `image`)** wymagają na telefonie uprawnienia
„Wyświetlanie nad innymi aplikacjami" (ekran 3 w aplikacji). Bez niego zwracają
`{"ok":false,"err":"overlay_permission"}`. Obraz do `image` musi być pod publicznym
URL (np. załącznik ntfy: wrzuć plik `curl -T plik.png -H "Filename: a.png" https://ntfy.sh/<temat>-img`
i użyj zwróconego `attachment.url`).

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
- **Po każdym skończonym zadaniu** uruchom `./tel.sh done` — na górze ekranu
  właściciela pojawi się pasek „✓ Claude skończył pracować", który sam zniknie,
  gdy właściciel dotknie ekranu lub cokolwiek się na nim poruszy.
- Kończ, gdy właściciel powie. On może też zatrzymać sesję przyciskiem w powiadomieniu
  lub wygenerować „Nowy kod" (unieważnia stary).
