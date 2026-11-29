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
| [`rw4kalkulator/`](rw4kalkulator/) | Kalkulator naukowy na zegarek Redmi Watch 4: nawiasy, pierwiastki, potęgi, procenty (HyperOS / Xiaomi Vela) | Quick app Vela (JS, `.rpk`) | [`rw4kalkulator/Kalkulator.rpk`](rw4kalkulator/Kalkulator.rpk) |
| [`swietlik/`](swietlik/) | Świetlik: gra zręcznościowa (tap, przelot między kryształami) na Redmi Watch 4 | Quick app Vela (JS, `.rpk`) | [`swietlik/Swietlik.rpk`](swietlik/Swietlik.rpk) |
| [`dzwieki/`](dzwieki/) | Dźwięki: bardzo ciche dźwięki, memy (prawdziwe nagrania CC0: kliker dla psa, smutna trąbka, bruh i inne; bomba), wibracje i przeglądarka zdjęć na Redmi Watch 4, poziom 1–1000 zapisywany osobno dla każdego (start na 1) | Quick app Vela (JS, `.rpk`) | [`dzwieki/Dzwieki.rpk`](dzwieki/Dzwieki.rpk) |
| [`wiadomosci/`](wiadomosci/) | Wiadomości: powiadomienia z WhatsAppa, Messengera, SMS itd. na Redmi Watch 4 przez Gadgetbridge (aplikacja na telefon + na zegarek) | Android (Java) + quick app Vela (`.rpk`) | [`Wiadomosci.apk`](wiadomosci/Wiadomosci.apk), [`Wiadomosci.rpk`](wiadomosci/Wiadomosci.rpk) |
| [`rw4tarcza/`](rw4tarcza/) | Tarcze na Redmi Watch 4: Nocna, Żółta (po polsku, kroki, kalorie, tętno, stres), Pierścień i Analog (nie wgrywać) | Tarcze Xiaomi (`.bin`) | [`Nocna.bin`](rw4tarcza/Nocna.bin), [`Zolta.bin`](rw4tarcza/Zolta.bin) |
