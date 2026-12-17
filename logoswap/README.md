# logoswap – podmiana obracającego się logo w filmie

Film `input.mp4` (576×1024, 30 kl./s, 10 s): dwie dłonie wskazują na obracające się w 3D logo
(płaska bryła obracana wokół osi pionowej) na czarnym tle. Skrypt usuwa oryginalne logo
i wstawia w to samo miejsce nowe, obracające się dokładnie w tym samym tempie (kąt wyliczany
z każdej klatki oryginału), z grubością i lustrzanym tyłem.

## Użycie

```bash
python3 swap_logo.py NOWE_LOGO.png input.mp4 output.mp4
# opcjonalnie wymuszenie jednego koloru logo:
python3 swap_logo.py NOWE_LOGO.png input.mp4 output.mp4 --color #D97757
```

- Logo najlepiej PNG z przezroczystym tłem. Jednolite tło (np. białe) jest usuwane automatycznie.
- Wymagania: `python3`, `numpy`, `Pillow`, `ffmpeg`.
- Dźwięk z oryginału jest zachowany.

## Pliki

- `input.mp4` – oryginalny film.
- `swap_logo.py` – skrypt podmiany.
- `test_logo.png`, `test_output.mp4` – test mechaniki na zastępczym logo.
- `logo_source.png` – ikona od użytkownika; `octopus.png` – wycięta ośmiorniczka (8× NEAREST).
- `output.mp4` – gotowy film z ośmiorniczką.
- `tapeta.py` – renderuje tapetę w docelowej rozdzielczości: dłonie z oryginału powiększone i wyostrzone, logo rysowane natywnie (ostry pixel-art), środek logo na 40% wysokości ekranu (`--logo-y`).
- `tapeta_1366x768.mp4` – tapeta pod ekran użytkownika (1366×768), z `tapeta.py`.
- `tapeta_1920x1080.mp4` – wersja pozioma na tapetę (wycięty pas 576×324 wokół środka, powiększony do 1920×1080, bez dźwięku).

## Stan / następne kroki

- [x] Pomiar pozycji, rozmiaru (80×80 px, środek ~286,514) i obrotu oryginału (pół obrotu ≈ 74 klatki).
- [x] Renderer bryły 3D + test na zastępczym logo.
- [x] Naprawione przycięcia: kąt brany był z szerokości logo (zamarzał na ~10 klatek przy ustawieniu na wprost, potem skok). Teraz płynna interpolacja między momentami „na krawędzi”.
- [x] Wycięta ośmiorniczka z ikony (`logo_source.png` → `octopus.png`, tło usunięte, oczy zachowane) i wyrenderowany `output.mp4`.

## Instalacja na KDE Plasma 6 jedną komendą

```bash
bash <(curl -fsSL https://raw.githubusercontent.com/vsake-clean/xt/claude/nice-darwin-sy3n8i/logoswap/install-kde.sh)
```

`install-kde.sh`: instaluje wtyczkę Smart Video Wallpaper Reborn + kodeki (pacman/AUR, dnf, zypper, apt, albo ze źródeł),
pobiera tapetę (1366x768 albo 1920x1080, wykrywane przez `kscreen-doctor`), robi kopię
`~/.config/plasma-org.kde.plasma.desktop-appletsrc`, ustawia tapetę przez `evaluateScript` (qdbus)
i porządkuje ikony (sortMode=1 nazwa, arrangement=1 kolumny, alignment=0 lewo, locked=true).
Opcje: `TAPETA=1920x1080`, `IKONY=0`.
