# TikTok Neo

<img src="ikona.png" width="96" align="right" alt="ikona TikTok Neo">

Własna aplikacja na Androida (nasz kod), która wyświetla **prawdziwego TikToka**, czyli
mobilną stronę tiktok.com na Twoim koncie, i **sama wycina z niej reklamy**. Nie zawiera
ani nie zmienia kodu aplikacji TikTok. Działa na tej samej zasadzie co przeglądarka
z blokerem reklam.

Gotowa paczka: [`TikTokNeo.apk`](TikTokNeo.apk)

## Instalacja (bez komputera, bez terminala)

1. Pobierz `TikTokNeo.apk` na telefon i otwórz plik.
2. Jeśli Android zapyta, zezwól na instalację z tego źródła, potem **Zainstaluj**.
3. Otwórz **TikTok Neo** → **Profil** → **Zaloguj się** (e-mail, telefon albo nazwa użytkownika).

Oficjalnego TikToka nie trzeba odinstalowywać, bo to osobna aplikacja.

## Co robi

- **Twoje konto:** logujesz się na swoje konto TikTok, więc polubienia, obserwowani,
  komentarze i wiadomości są zsynchronizowane.
- **Bez reklam:** na starcie każdej strony aplikacja wstrzykuje skrypt, który przechwytuje
  dane feedu (odpowiedzi `fetch`/`XHR` i dane wbudowane w stronę) i **usuwa filmy
  oznaczone jako reklama, zanim strona je dostanie**. Reklam nie ma więc w feedzie i nie da
  się na nie przewinąć. Zapasowo chowa też film z etykietą „Sponsorowane”, gdyby taki się
  prześlizgnął.
- **Menu TikTok Premium**, które otworzysz na trzy sposoby:
  - **fioletowy przycisk z koroną** na ekranie TikToka (przeciągnij go palcem, żeby przesunąć),
  - ☰ (lewy górny róg) → **TikTok Premium**,
  - przytrzymaj ikonę aplikacji → **Premium**.

  W menu: blokowanie reklam (domyślnie włączone) z licznikiem ukrytych reklam, ukrywanie
  zachęt „Otwórz aplikację”, włączanie i wyłączanie przycisku z koroną, odświeżenie
  TikToka oraz wylogowanie z wyczyszczeniem danych.
- Linki do filmów TikToka z innych aplikacji można otwierać w TikTok Neo.
- Linki spoza TikToka otwierają się w przeglądarce, a przyciski „otwórz w aplikacji
  TikTok” nie wyrzucają z TikTok Neo.

## Ograniczenia

- W środku jest **interfejs mobilnej strony TikToka**, nie natywnej aplikacji. Wygląda
  bardzo podobnie (pionowy feed, dolny pasek), ale części funkcji dostępnych tylko
  w aplikacji (nagrywanie z efektami, LIVE, część narzędzi twórcy) może brakować.
- **Logowanie przez Google** Google blokuje w aplikacjach z wbudowaną przeglądarką. Użyj
  e-maila, telefonu albo nazwy użytkownika.
- Jeśli TikTok zmieni sposób oznaczania reklam w danych, filtr może coś przepuścić do
  czasu poprawki.
- Aplikacja nie była jeszcze uruchamiana na fizycznym telefonie. Skrypt sprawdzono na
  prawdziwej stronie TikToka w przeglądarce Chromium, a APK zbudowano i zweryfikowano.

## Legalność

- To nasz własny kod. TikTok jest wyświetlany jak w przeglądarce, a jego aplikacji nie
  kopiujemy ani nie zmieniamy. Blokowanie reklam po swojej stronie jest legalne, tak jak
  bloker reklam w przeglądarce.
- Ikona to własny projekt, nie logo TikToka.
- „TikTok” to znak towarowy TikTok/ByteDance. TikTok Neo nie jest z nimi powiązany.

## Budowanie

Wymaga Android SDK (platform 34, build-tools 34.0.0). W tym folderze:

```bash
./gradlew assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
cp app/build/outputs/apk/debug/app-debug.apk TikTokNeo.apk
```

## Struktura

| Plik | Co robi |
|---|---|
| `app/src/main/assets/neo.js` | filtr reklam, wpis „TikTok Premium” w menu ☰, ukrywanie zachęt do aplikacji |
| `MainActivity.java` | WebView z TikTokiem, przycisk Premium z koroną, nawigacja, wysyłanie i pobieranie plików, wstrzykiwanie skryptu |
| `SettingsActivity.java` | menu TikTok Premium |
| `Prefs.java` | zapis ustawień i licznika, budowa skryptu z konfiguracją |
| `ikona.png` | ikona aplikacji (1024×1024) |
| [`hushfeed/`](hushfeed/) | inna droga: łatanie oryginalnego TikToka łatkami HushFeed, które robisz sam na swoim pliku |
