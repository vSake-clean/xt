# Wiadomości: powiadomienia z telefonu na Redmi Watch 4

Dwie aplikacje, które razem pokazują na zegarku wiadomości z komunikatorów (WhatsApp, Messenger, SMS, Telegram, Instagram, Snapchat, Discord, Signal i inne):

| Gdzie | Plik | Co robi |
|---|---|---|
| telefon (Android) | [`Wiadomosci.apk`](Wiadomosci.apk) | czyta powiadomienia z wybranych aplikacji i wysyła je na zegarek przez Gadgetbridge |
| zegarek (Redmi Watch 4) | [`Wiadomosci.rpk`](Wiadomosci.rpk) | lista ostatnich 30 wiadomości: ikona aplikacji, nadawca, godzina, treść (po polsku, z przewijaniem) |

![Podgląd: lista, wiadomość, pusta lista](podglad.png)

**Etap 1 (ta wersja): czytanie.** Odpowiadanie z zegarka (klawiatura, gotowe odpowiedzi) będzie w etapie 2. Wymaga ono przesyłania wiadomości z zegarka do telefonu, a tego Gadgetbridge na razie nie obsługuje.

## Jak to działa
1. Aplikacja na telefonie dostaje powiadomienie, np. z WhatsAppa, i wyciąga z niego nadawcę i treść. W rozmowach bierze ostatnią wiadomość, a w grupach tytuł to „Grupa: Nadawca”.
2. Wysyła je do Gadgetbridge (Intent API `SEND_WATCH_APP_MESSAGE`, od wersji 2026.11).
3. Gadgetbridge uruchamia na zegarku aplikację „Wiadomości” i przekazuje jej tekst (`@system.interconnect`).
4. Zegarek otwiera nową wiadomość i zapisuje ją na liście. Zegarek nie rysuje tekstu w aplikacjach, więc każda litera to mały obrazek. Polskie znaki są, a emoji zamieniane są na tekst (😂 → `xD`, ❤️ → `<3`, 👍 → `(y)`).

## Instalacja
1. **Gadgetbridge** 2026.11 lub nowszy, połączony z zegarkiem (klucz: zobacz rozmowę lub [instrukcję Gadgetbridge](https://gadgetbridge.org/basics/pairing/huami-xiaomi-server/)).
2. W Gadgetbridge otwórz ustawienia zegarka (ikona zębatki) i włącz **„Allow messages to watch apps”**.
3. **Na zegarek:** wgraj `Wiadomosci.rpk`. Otwórz plik `.rpk` na telefonie i wybierz Gadgetbridge (instalator aplikacji i tarcz) albo użyj menedżera aplikacji w Gadgetbridge.
4. **Na telefon:** zainstaluj `Wiadomosci.apk`. Android zapyta o zgodę na instalację spoza Sklepu Play.
5. Otwórz „Wiadomości” na telefonie i przejdź kroki:
   - **Dostęp do powiadomień.** Na Androidzie 13+ przełącznik może być wyszarzony. Wtedy: Ustawienia → Aplikacje → Wiadomości → menu ⋮ → **„Zezwól na ustawienia z ograniczeniami”**.
   - **Zegarek.** „Wykryj zegarek” albo wpisz jego adres. Adres jest też w Gadgetbridge, w informacjach o urządzeniu.
   - **Aplikacje.** Zaznacz, z których komunikatorów wysyłać.
   - **„Wyślij wiadomość testową”.** Na zegarku powinna się otworzyć aplikacja z wiadomością „Test z telefonu”.

## Na zegarku
- Lista: 4 wiadomości na stronę, przyciski `◀` `▶`. Dotknięcie otwiera wiadomość.
- Wiadomość: `▲` `▼` albo dotknięcie treści przewija długie wiadomości. `◀` wraca do listy.
- Kosz usuwa po **dwóch** dotknięciach: pierwsze robi go czerwonym, drugie w ciągu 3 sekund usuwa. Na liście czyści wszystko, w wiadomości usuwa tylko ją.
- Każda nowa wiadomość sama otwiera aplikację, bo tak działa Gadgetbridge. Jeśli czytasz akurat inną wiadomość, nowa tylko dopisuje się do listy.
- Zwykłe powiadomienia zegarka z Gadgetbridge nadal przychodzą. Jeśli wolisz tylko jedno, wyłącz w Gadgetbridge powiadomienia dla tych komunikatorów.

## Gdy coś nie działa
**Zwykłe powiadomienia z Gadgetbridge nie przychodzą na zegarek.** Gadgetbridge domyślnie przesyła je tylko wtedy, gdy **ekran telefonu jest wyłączony**. Sprawdź po kolei:
1. Gadgetbridge → Ustawienia → Powiadomienia: włącz **„…also when screen is on”** (po polsku „…także gdy ekran jest włączony”).
2. Ustawienia Androida → Dostęp do powiadomień: Gadgetbridge musi mieć dostęp. Jeśli przełącznik jest wyszarzony, pomoże „Zezwól na ustawienia z ograniczeniami”, jak przy Wiadomościach.
3. Gadgetbridge → Ustawienia → Powiadomienia: opcja **„Do Not Disturb”** blokuje wszystko, gdy telefon jest w trybie „Nie przeszkadzać”.
4. Gadgetbridge → Ustawienia → Powiadomienia → lista aplikacji: komunikatory nie mogą być zablokowane.
5. Wyłącz oszczędzanie baterii dla Gadgetbridge. Na telefonach Xiaomi włącz też „Autostart”.

**Wiadomość testowa dochodzi, a wiadomości z komunikatora nie.** Test omija odczyt powiadomień: aplikacja wysyła go bezpośrednio. Problem jest więc w odczycie powiadomień na telefonie. Od wersji 1.2 aplikacja na telefonie ma:
- **„Odbiór powiadomień: działa od …”**: jeśli tego nie ma, Android nie uruchomił odczytu. Wtedy „Napraw odbiór powiadomień” albo wyłącz i włącz dostęp do powiadomień dla Wiadomości.
- **Dziennik** (krok 6): każde powiadomienie z komunikatora i co się z nim stało (wysłano / pominięto i dlaczego), bez treści. Pusty dziennik po wiadomości z Discorda oznacza, że powiadomienie w ogóle nie dotarło do aplikacji. Najczęściej Discord nie wysyła powiadomień na telefon, gdy jesteś aktywny na komputerze.

**Wiadomości w aplikacji na zegarku przychodzą raz tak, raz nie.** Gadgetbridge najpierw uruchamia aplikację na zegarku, czeka na sygnał „uruchomiona” i dopiero wtedy wysyła tekst. Gdy zegarek tego sygnału nie odeśle, wiadomość czeka w kolejce do następnego uruchomienia. Od wersji 1.1:
- każda wiadomość z telefonu niesie też **2 poprzednie**, więc zgubiona dojdzie z następną (zegarek pomija powtórki);
- zegarek zapisuje wiadomość od razu przy odbiorze i zawsze pokazuje najnowszą;
- wiadomości testowe mają numery („Test #3”), więc widać, które doszły.

Jeśli dalej gubią się wiadomości, przydadzą się logi Gadgetbridge: Ustawienia → włącz „Write log files”, wyślij kilka testów, potem menu → Debug → „Share log”. Logi zawierają treść powiadomień.

## Uwagi
- **Nie testowane jeszcze na zegarku.** Przesyłanie wiadomości do aplikacji na zegarku jest w Gadgetbridge nowe (listopad 2026). Jeśli test nic nie pokaże, sprawdź po kolei: wersję Gadgetbridge, przełącznik „Allow messages to watch apps”, adres zegarka, czy `Wiadomosci.rpk` jest zainstalowany.
- Aplikacja na telefonie nie łączy się z internetem. Wiadomości trafiają tylko do Gadgetbridge i na zegarek.
- APK jest podpisany kluczem debug. Przy aktualizacji z innego komputera może być trzeba najpierw odinstalować starą wersję.

## Budowanie
**Zegarek** (`zegarek/`, Node 18+, Python 3 z Pillow):
```
cd zegarek
npm install
npm test                        # testy tekstu i ekranów
python3 scripts/gen_assets.py   # litery (3 zestawy) i ikony
npm run build && cp dist/*.rpk ../Wiadomosci.rpk
node scripts/preview.mjs ../podglad.png
```

**Telefon** (`telefon/`, JDK 17+, Android SDK 34):
```
cd telefon
echo "sdk.dir=/ścieżka/do/android-sdk" > local.properties
./gradlew assembleDebug && cp app/build/outputs/apk/debug/app-debug.apk ../Wiadomosci.apk
# test logiki bez Androida:
javac -encoding UTF-8 -d /tmp/t app/src/main/java/com/xt/wiadomosci/{Payload,Dedupe}.java test/PayloadTest.java && java -cp /tmp/t PayloadTest
```
Repozytoria w `settings.gradle` wskazują na `repo1.maven.org` (Maven Central). W niektórych sieciach `repo.maven.apache.org` zwraca błędy.

## Pliki
| Plik | Opis |
|---|---|
| `zegarek/src/app.ux` | odbiór wiadomości przez `@system.interconnect` |
| `zegarek/src/pages/index/index.ux` | lista i podgląd wiadomości |
| `zegarek/src/common/text.js` | tekst z obrazków liter: emoji, zawijanie, skracanie |
| `zegarek/src/common/store.js` | format wiadomości, lista 30 ostatnich, godzina |
| `zegarek/scripts/gen_assets.py` | generator liter (`b_`, `r_`, `s_`) i ikon |
| `telefon/.../NotifService.java` | odczyt powiadomień |
| `telefon/.../Sender.java` | wysyłka do Gadgetbridge |
| `telefon/.../MainActivity.java` | ekran ustawień |
| `telefon/.../Payload.java`, `Dedupe.java` | format JSON i pomijanie powtórek |
