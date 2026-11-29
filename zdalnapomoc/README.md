# Zdalna Pomoc (Android)

Jawne, oparte na zgodzie narzędzie zdalnej pomocy — jak **TeamViewer QuickSupport**.
Po tym, jak **właściciel telefonu sam** uruchomi aplikację, włączy usługę dostępności
i wystartuje sesję, zaufana zdalna osoba może **dotykać ekranu, przewijać, wpisywać
tekst, uruchamiać aplikacje i robić zrzuty ekranu**. Łączność idzie przez publiczny,
darmowy serwer **ntfy.sh** (bez konta, bez logowania, bez własnego serwera).

Podczas sesji **widzisz na żywo, gdzie i w co klika** zdalny pomocnik: w miejscu
dotknięcia pojawia się pulsujące czerwone kółko, przy przewijaniu — linia, a nad
punktem podpis z tekstem klikanego elementu. Nie trzeba nic włączać poza uprawnieniem
„Wyświetlanie nad innymi aplikacjami".

To **nie** jest ukryte oprogramowanie szpiegujące:
- Sesję uruchamia wyłącznie właściciel, ręcznie, po nadaniu uprawnień.
- Dopóki sesja trwa, w pasku widnieje **trwałe powiadomienie** „● Trwa zdalna sesja pomocy”
  z przyciskiem **ZATRZYMAJ SESJĘ**.
- Ikona i aplikacja są widoczne; nic się nie ukrywa.
- Zatrzymanie sesji lub wyłączenie usługi dostępności **natychmiast** odbiera dostęp.

## Jak używać

1. Zainstaluj `ZdalnaPomoc.apk` i otwórz aplikację.
2. Włącz usługę dostępności (przycisk → Ustawienia dostępności → „Zdalna Pomoc”).
3. Naciśnij **▶ Uruchom sesję**. Pojawia się trwałe powiadomienie.
4. Przekaż zaufanej osobie **kod sesji** (widoczny w aplikacji). Z niego wynikają tematy ntfy:
   - polecenia → `https://ntfy.sh/<temat>-cmd`
   - wyniki    → `https://ntfy.sh/<temat>-res`
   - zrzuty    → `https://ntfy.sh/<temat>-img`
   Każde polecenie musi zawierać pole `token` równe tokenowi z aplikacji.
5. Po zakończeniu naciśnij **■ Zatrzymaj sesję** i/lub **Nowy kod**.

## Protokół poleceń (JSON publikowany na `<temat>-cmd`)

Każde polecenie to jeden obiekt JSON z polem `token` i `cmd`:

| cmd          | pola                                   | działanie                                  |
|--------------|----------------------------------------|--------------------------------------------|
| `tap`        | `x`, `y`                               | dotknięcie punktu                          |
| `longpress`  | `x`, `y`                               | długie przytrzymanie                       |
| `swipe`      | `x1`,`y1`,`x2`,`y2`,`dur`(ms)          | przewinięcie / gest                        |
| `text`       | `value`                                | wpisanie tekstu w aktywne pole             |
| `enter`      | —                                      | zatwierdzenie pola (IME action / szukaj)   |
| `key`        | `value`=`back`/`home`/`recents`/`notifications`/`quicksettings`/`lock`/`power` | akcja globalna |
| `taptext`    | `value`                                | znajdź element po tekście i dotknij go     |
| `launch`     | `pkg` (nazwa pakietu lub część etykiety)| uruchom aplikację                         |
| `apps`       | —                                      | lista uruchamialnych aplikacji → `-res`    |
| `dump`       | —                                      | zrzut widocznych elementów (tekst+pozycje) → `-res` |
| `screenshot` | —                                      | zrzut ekranu (JPEG) → załącznik na `-img`  |
| `done`       | `value` (opcj.)                        | górny pasek „✓ Claude skończył pracować" — znika przy dotknięciu/ruchu ekranu |
| `banner`     | `value`                                | dowolny górny pasek                        |
| `show`       | `value`, `secs`(opcj.)                 | panel z tekstem na środku (dotknij=zamknij)|
| `image`      | `url`, `secs`(opcj.)                   | obraz spod URL na środku ekranu            |
| `clearoverlay`| —                                     | usuń nakładki                              |
| `ping`       | —                                      | test łączności                             |

Polecenia nakładek (`done`, `banner`, `show`, `image`) wymagają uprawnienia
„Wyświetlanie nad innymi aplikacjami".

Wyniki wracają na `<temat>-res` jako JSON (`{"ok":true,...}`). Duże wyniki (`dump`,
`apps`) i zrzuty ekranu wysyłane są jako **załączniki ntfy**; w wyniku jest pole `url`.

### Przykład (sterowanie z komputera)

```bash
B=<temat>; TK=<token>
# zrzut ekranu
curl -d "{\"token\":\"$TK\",\"cmd\":\"screenshot\"}" https://ntfy.sh/$B-cmd
# odczytaj adres zrzutu i pobierz
curl -s "https://ntfy.sh/$B-img/json?poll=1" | tail -1
# dotknij punktu
curl -d "{\"token\":\"$TK\",\"cmd\":\"tap\",\"x\":540,\"y\":1200}" https://ntfy.sh/$B-cmd
# otwórz aplikację i wpisz tekst
curl -d "{\"token\":\"$TK\",\"cmd\":\"launch\",\"pkg\":\"chrome\"}" https://ntfy.sh/$B-cmd
curl -d "{\"token\":\"$TK\",\"cmd\":\"text\",\"value\":\"pogoda\"}" https://ntfy.sh/$B-cmd
curl -d "{\"token\":\"$TK\",\"cmd\":\"enter\"}" https://ntfy.sh/$B-cmd
```

## Tryb tunelu (szybki, bez ntfy i jego limitów)

Aplikacja ma lokalny serwer HTTP na `127.0.0.1:8080` (tylko pętla zwrotna, nic nie
jest wystawione na zewnątrz). Właściciel może go wystawić przez tunel, np. Cloudflare
Tunnel w Termuxie/Debianie:

```bash
cloudflared tunnel --url http://localhost:8080 --protocol http2   # albo operator/run-tunel.sh
```

Skrypt wypisze adres `https://….trycloudflare.com` (zmienia się przy każdym starcie).
Polecenia idą wprost, a wynik wraca w odpowiedzi na to samo żądanie:

```bash
export TEL_URL=https://xxxx.trycloudflare.com TEL_TOKEN=<token>
operator/tel.sh ping
operator/tel.sh shot ekran.jpg       # zrzut wraca w odpowiedzi (jpg_b64)
curl -d '{"token":"<token>","cmds":[{"cmd":"tap","x":540,"y":1200},{"cmd":"text","value":"hej"},{"cmd":"enter"}]}' $TEL_URL/cmd
```

- `POST /cmd` przyjmuje pojedyncze polecenie albo paczkę `cmds` (wykonywaną po kolei,
  wyniki w `{"results":[…]}`).
- Zły token → 401; po 10 błędnych próbach w minutę → 429.
- Tryb ntfy działa jak dotąd równolegle (bez `TEL_URL` skrypt `tel.sh` używa ntfy).
- Uwaga: APK jest podpisane innym kluczem debug niż poprzednie — przed instalacją
  odinstaluj starą wersję.

## Sterowanie z innej sesji cloud

Folder [`operator/`](operator/) zawiera skrypt `tel.sh`, instrukcję i gotowy prompt,
dzięki którym inna sesja Claude w chmurze może — po podaniu kodu sesji — przejąć
sterowanie telefonem. Zobacz [`operator/README.md`](operator/README.md) i
[`operator/PROMPT.md`](operator/PROMPT.md).

## Prywatność i bezpieczeństwo

- Tematy ntfy.sh są publiczne — **kod sesji i token to Twój sekret**. Udostępnij go
  tylko zaufanej osobie i wygeneruj nowy po zakończeniu (przycisk „Nowy kod”).
- Polecenia bez prawidłowego `token` są odrzucane.
- Minimalny Android: 11 (API 30, wymagane do zrzutów ekranu przez usługę dostępności).

## Budowanie

Wymaga Android SDK (platform 34, build-tools 34.0.0). W katalogu aplikacji:

```bash
./gradlew assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
cp app/build/outputs/apk/debug/app-debug.apk ZdalnaPomoc.apk
```

Gotowe APK: `ZdalnaPomoc.apk` (w tym folderze).
