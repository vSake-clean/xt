# xt – zbiór aplikacji

Jedno repozytorium, wiele aplikacji. **Każda aplikacja ma własny folder w głównym katalogu (gałąź `main`), a nazwa folderu = nazwa aplikacji.** Cały kod, pliki budowania i gotowe paczki (APK, CRX itp.) danej aplikacji trzymamy wyłącznie w jej folderze.

## Zasady dodawania nowej aplikacji

1. Utwórz folder w katalogu głównym: `<nazwa-aplikacji>/` (małe litery, bez spacji, np. `keycopier`).
2. Cały kod i konfiguracja budowania tylko w tym folderze. Niczego nie dodawaj do katalogu głównego.
3. Gotowy plik do instalacji (np. `.apk`) zapisz w tym samym folderze, np. `keycopier/KeyCopier.apk`.
4. W folderze dodaj krótki `README.md`: co robi aplikacja, jak ją zbudować i zainstalować.
5. Dopisz aplikację do tabeli poniżej.
6. Commity bez dopisywania Claude jako współautora (bez `Co-Authored-By: Claude`).

## Aplikacje

| Folder | Aplikacja | Typ | Gotowa paczka |
|---|---|---|---|
| [`keycopier/`](keycopier/) | Key Copier: odczyt kodu klucza z ekranu telefonu (jak Flipper Zero) | Android (Java) | [`keycopier/KeyCopier.apk`](keycopier/KeyCopier.apk) |
| [`zdalnapomoc/`](zdalnapomoc/) | Zdalna Pomoc: jawne zdalne sterowanie telefonem przez ntfy.sh (jak TeamViewer QuickSupport) | Android (Java) | [`zdalnapomoc/ZdalnaPomoc.apk`](zdalnapomoc/ZdalnaPomoc.apk) |
| [`tiktokneo/`](tiktokneo/) | TikTok Neo: prawdziwa aplikacja TikTok bez reklam, z menu „Hushfeed settings” w Ustawieniach, własną nazwą i ikoną (łatki HushFeed / Morphe) | Android (łatanie oryginalnego APK, Bash) | budowana lokalnie: [`tiktokneo/build.sh`](tiktokneo/build.sh) (APK TikToka nie trafia do repo) |
