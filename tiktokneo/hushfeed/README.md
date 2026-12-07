# TikTok Neo (wariant HushFeed): łatanie oryginalnego TikToka

<img src="icon.png" width="96" align="right" alt="ikona TikTok Neo">

**TikTok Neo** to **prawdziwa aplikacja TikTok** na Androida: oryginalny plik od TikToka,
do którego dokładane są łatki (patche) z otwartego projektu
**[HushFeed](https://github.com/SysAdminDoc/HushFeed)** (GPL-3.0). Robi to patcher
**[Morphe](https://github.com/MorpheApp/morphe-desktop)**, następca ReVanced.
Nie jest to strona w przeglądarce ani nakładka. Działa jak TikTok, bo to jest TikTok.

- **Nazwa i ikona:** pod ikoną widać **„TikTok Neo”**, a ikona to fioletowa nutka
  z [`icon.png`](icon.png). Wewnątrz aplikacji nadal jest napis „TikTok”.
- **Konto:** logujesz się normalnie (e-mail, telefon albo Google). Polubienia,
  obserwowani, wiadomości i historia są na Twoim koncie TikTok, więc wszystko jest
  zsynchronizowane jak w oficjalnej aplikacji.
- **Dodatkowe menu w ustawieniach:** Profil → ☰ → **Ustawienia i prywatność** →
  pierwszy wiersz **„Hushfeed settings”**. Skrót: przytrzymaj **„Dla Ciebie”** u góry feedu.
- **Reklamy:** w menu jest **Feed filter → ukrywanie reklam** (włączone domyślnie).
  Reklamy są odfiltrowywane z feedu, więc nie da się na nie przewinąć.
  Dodatkowo usuwana jest reklama na starcie aplikacji („Skip the splash ad”) i
  reklamy w komentarzach („Hide comment popup ads”).

Domyślnie `build.sh` dokłada **tylko** łatki od reklam, menu ustawień, nazwy i ikony
(plus poprawkę logowania przez Google). Reszta TikToka zostaje bez zmian.

## Instalacja A: tylko telefon (najprościej)

1. Zainstaluj **Morphe Manager** (wersja 2.10.2 lub nowsza) ze strony <https://morphe.software>.
2. Dodaj źródło łatek HushFeed: otwórz na telefonie
   <https://morphe.software/add-source?github=SysAdminDoc%2Fhushfeed>
   albo w Managerze: **Sources → + →** wklej `https://github.com/SysAdminDoc/hushfeed`.
3. Pobierz na telefon ikonę [`icon.png`](icon.png) (np. do folderu Pobrane).
4. Sprawdź w Managerze albo w [README HushFeed](https://github.com/SysAdminDoc/HushFeed),
   którą wersję TikToka obsługują łatki (stan na 7.12.2026: **48.1.3**). Pobierz
   **oryginalny** TikTok w tej wersji z APKMirror, najlepiej jako **BUNDLE (.apkm)**.
5. W Managerze: Ustawienia → Patcher → zostaw włączone „Use embedded VM”.
6. Wybierz TikTok, wskaż pobrany plik, przełącz na tryb **Expert** i zaznacz:
   - `Settings`, `Feed filter`, `Skip the splash ad`, `Hide comment popup ads`, `Fix Google login`
   - `Change app name` → **App name:** `TikTok Neo`
   - `Custom launcher icon` → **Icon picture:** wskaż pobrany `icon.png`,
     **Icon style:** `Black background`
7. **Odinstaluj oficjalnego TikToka** (ma inny podpis, nie da się zainstalować na nim).
   Konto zostaje na serwerach TikToka. Zainstaluj spatchowany plik i zaloguj się.
8. **Nie resetuj klucza podpisu w Managerze**, bo aktualizacje muszą mieć ten sam podpis.

Jeśli ikona się nie zmieni, a łatałeś plik `.apkm`, powtórz z wersją `.apk`.

## Instalacja B: komputer z Linuksem (`build.sh`)

Wymagania: Java 21+ (`sudo apt install openjdk-21-jre`), `curl`, opcjonalnie `adb`.

```bash
cd tiktokneo/hushfeed
./build.sh --sprawdz                   # pobiera Morphe + łatki HushFeed i pokazuje wymaganą wersję TikToka
# pobierz oryginalny TikTok w tej wersji jako zwykłe .apk (APKMirror), np. do ~/Pobrane/tiktok.apk
./build.sh ~/Pobrane/tiktok.apk        # → tiktokneo/hushfeed/TikTok-Neo.apk
./build.sh --instaluj ~/Pobrane/tiktok.apk   # to samo + instalacja przez USB (adb)
```

Opcje:

| Opcja / zmienna | Działanie |
|---|---|
| `--pelny` | pełny domyślny zestaw łatek HushFeed zamiast samego blokowania reklam |
| `--instaluj` | instalacja przez `adb install -r` |
| `APP_NAME="..."` | inna nazwa pod ikoną (domyślnie `TikTok Neo`; pusta = bez zmiany) |
| `ICON=/sciezka.png` | inna ikona, kwadratowy PNG 432–1024 px (pusta = oryginalna nutka TikToka) |
| `HUSHFEED_TAG=v0.87.0` | przypięcie wersji łatek (domyślnie najnowsza) |
| `MORPHE_TAG=...` | przypięcie wersji patchera |
| `PATCHES_MPP=...`, `MORPHE_JAR=...` | użycie już pobranych plików (bez internetu) |

Co robi skrypt:

1. Pobiera z oficjalnych wydań na GitHubie `morphe-desktop-*-all.jar` i `patches-*.mpp`
   (HushFeed) i sprawdza sumę SHA-256 łatek, jeśli wydanie ją publikuje.
2. Sprawdza, czy w paczce są łatki `Settings` i `Feed filter`. Opcjonalne
   (`Skip the splash ad`, `Hide comment popup ads`, `Fix Google login`, `Skip passkey sign-in`,
   `Change app name`, `Custom launcher icon`) dokłada tylko wtedy, gdy są w paczce.
3. Nazwa: `Change app name` z opcją `appName=TikTok Neo`. Ikona: `Custom launcher icon`
   z `iconPicture=icon.png` na czarnym tle.
4. Przy pierwszym uruchomieniu tworzy **Twój własny klucz podpisu** w
   `~/.config/tiktokneo/`. **Zachowaj ten folder**, bo każda kolejna wersja musi być
   podpisana tym samym kluczem, inaczej aktualizacja wymaga odinstalowania.
5. Łata TikToka w trybie `--exclusive` (tylko wybrane łatki) i zapisuje `TikTok-Neo.apk`.

Na komputerze użyj zwykłego `.apk`. Plik `.apkm` też jest przyjmowany, ale wtedy
HushFeed nie potrafi podmienić ikony (skrypt ją pomija i ostrzega).

## Ikona

[`icon.png`](icon.png) to dostarczony obrazek przeskalowany do 1024×1024 px.
Nutka zajmuje środek, bo ekran główny przycina ikony do swojego kształtu (koło,
zaokrąglony kwadrat) i pokazuje tylko środkowe 2/3 obrazka.

## Aktualizacje

Gdy HushFeed wyda łatki pod nowszą wersję TikToka: pobierz tę wersję TikToka i uruchom
`./build.sh` jeszcze raz (albo „Patch” w Managerze). Nowy plik instaluje się na starym
bez utraty logowania, o ile podpis jest ten sam. **Nie aktualizuj TikToka ze Sklepu Play**,
bo to oficjalna wersja z reklamami i innym podpisem.

## Ważne

- Regulamin TikToka nie dopuszcza zmodyfikowanych aplikacji. Według HushFeed nikt nie
  zgłosił dotąd bana konta, ale mogą pojawiać się CAPTCHA. Używasz na własne ryzyko.
- Logowanie przez **Facebooka** w zmodyfikowanej wersji nie działa (e-mail, telefon i Google tak).
  Płatności i licytacje LIVE mogą nie działać.
- **Nie instaluj gotowych, cudzych „TikTok mod APK”.** Łatasz zawsze swój oryginalny plik.
- W repo **nie ma gotowego APK**. Zawiera on kod TikToka, którego nie wolno nam rozpowszechniać,
  i jest podpisany Twoim prywatnym kluczem. Dlatego paczkę buduje się lokalnie: `build.sh`
  albo Morphe Manager. `TikTok-Neo.apk`, `work/` i klucze są w `.gitignore`.

## Podobne projekty (przegląd z 7.12.2026)

| Projekt | Co to jest | Uwagi |
|---|---|---|
| [HushFeed](https://github.com/SysAdminDoc/HushFeed) | Łatki Morphe do TikToka (ok. 160 łatek), menu „Hushfeed settings” w Ustawieniach | **użyty tutaj**; aktywnie rozwijany (v0.87.0), TikTok 48.1.3 |
| [ReVanced Patches](https://github.com/ReVanced/revanced-patches) | Oficjalne łatki ReVanced, m.in. TikTok „Feed filter” i „Settings” | wsparcie TikToka bywa w tyle; od TikToka 43.x ustawienia przeszły na Compose |
| [niposch/revanced-tiktok-patches](https://github.com/niposch/revanced-tiktok-patches) | Niezależne łatki ReVanced: „Hide ads”, „Hide Shop videos” | tylko TikTok 47.1.4, bez menu ustawień |
| [icysymmetra/tiktok-patches-for-morphe](https://ossinsight.io/analyze/icysymmetra/tiktok-patches-for-morphe) | Kanał deweloperski oparty na HushFeed | TikTok 47.4.3 |
| [mentalblank/Tiktok-Revanced](https://github.com/mentalblank/Tiktok-Revanced), [thelok1s/tiktok-rv](https://github.com/thelok1s/tiktok-rv) | Automatyczne buildy gotowych APK | gotowe cudze APK, lepiej łatać samemu |
| [ProxiTok](https://github.com/pablouser1/ProxiTok), [OffTiktok](https://github.com/MarsHeer/offtiktok) | Alternatywne strony/klienty TikToka bez reklam | to nie jest aplikacja TikTok i nie ma pełnego konta (polubienia, obserwowani) |
