# AutoKlik (Android)

Prosty auto‑clicker z **nagrywaniem ruchów**. Na pływającym panelu (nakładka nad innymi
aplikacjami) włączasz nagrywanie, klikasz i przewijasz normalnie, zapisujesz – a potem
AutoKlik odtwarza dokładnie te same ruchy (miejsca, przewinięcia, przytrzymania, odstępy
czasowe) **w kółko**.

## Jak używać

1. Zainstaluj `AutoKlik.apk` i otwórz aplikację.
2. **Włącz usługę dostępności** „AutoKlik” (Ustawienia → Dostępność → Zainstalowane aplikacje).
   Pływający panel pojawi się sam (albo przycisk „Pokaż pływający panel”).
3. Panel:
   - `☰` – przeciągnij panel w inne miejsce,
   - `●` – nagrywaj (ekran ma czerwoną ramkę; klikaj i przewijaj normalnie – każdy ruch trafia do aplikacji pod spodem i jest zapisywany),
   - `■` – **zapisz** nagranie / zatrzymaj odtwarzanie,
   - `▶` – odtwarzaj wybrane nagranie w pętli,
   - `✕` – ukryj panel.
4. W aplikacji widzisz listę nagrań: **Ruchy** (odczyt każdego kroku: gdzie, co, po ilu sekundach),
   **Wybierz**, **Nazwa**, **Usuń**, oraz ustawienia: liczba powtórzeń (0 = bez końca)
   i przerwa między powtórzeniami.

Uwagi: nagrywany jest jeden palec (bez gestów dwoma palcami). Podczas odtwarzania panel
nie przechwytuje dotyku w trakcie gestu, więc ruchy nie „klikną” w panel. Nic nie wychodzi poza telefon.

## Budowanie

Wymaga Android SDK (platform 34, build-tools 34.0.0):

```bash
./gradlew assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk AutoKlik.apk
```
