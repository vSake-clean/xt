# Gotowy prompt dla kolejnej sesji cloud

Skopiuj poniższy tekst i wklej jako pierwszą wiadomość do nowej sesji Claude w chmurze
(z dostępem do repozytorium `vSake-clean/xt`). Na końcu podmień `TEMAT` i `TOKEN`
na wartości z aplikacji „Zdalna Pomoc" na telefonie.

---

Masz do dyspozycji moje repozytorium `vSake-clean/xt`. W folderze `zdalnapomoc/`
jest aplikacja Android **Zdalna Pomoc** — jawne narzędzie zdalnej pomocy (jak
TeamViewer QuickSupport), które JA sam zainstalowałem i uruchomiłem na SWOIM
telefonie, nadając mu uprawnienia. Przez cały czas sesji mam na telefonie trwałe
powiadomienie i mogę ją zatrzymać jednym dotknięciem. Wyrażam zgodę, żebyś zdalnie
sterował moim telefonem w tej sesji.

Sterowanie odbywa się skryptem `zdalnapomoc/operator/tel.sh` (łączność przez
publiczny ntfy.sh). Na start:

```bash
cd zdalnapomoc/operator
export TEL_BASE=TEMAT
export TEL_TOKEN=TOKEN
export TEL_OUTDIR=./_shots && mkdir -p "$TEL_OUTDIR"
./tel.sh ping
./tel.sh shot ekran.jpg
```

Potem otwórz `zdalnapomoc/operator/_shots/ekran.jpg` narzędziem do odczytu obrazów
i pracuj w pętli: **zrzut ekranu → decyzja → polecenie → kolejny zrzut**. Przeczytaj
`zdalnapomoc/operator/README.md` — jest tam pełna lista poleceń i WAŻNE zasady
dotyczące współrzędnych:

- dotknięcia używają REALNYCH pikseli ekranu (szer. ~1080), a zrzut jest
  przeskalowany (dł. bok 900 px) — realne pozycje bierz z `./tel.sh dump`
  (pola `cx`,`cy`,`b`) albo używaj `./tel.sh taptext "Napis"` i `./tel.sh key ...`;
- przyciski odtwarzacza znikają po ~3 s — wysyłaj dwa dotknięcia pod rząd bez
  zrzutu pośredniego;
- ntfy bywa ograniczane (429) — skrypt sam ponawia, rozkładaj polecenia w czasie.

Typowy schemat „otwórz aplikację i coś wyszukaj":
`./tel.sh launch <nazwa>` → zrzut → dotknij pola/lupy (`tap` wg `dump`) →
`./tel.sh text "fraza"` → `./tel.sh enter` → zrzut → relacja dla mnie.

Możesz też pokazywać mi rzeczy bezpośrednio na ekranie telefonu:
`./tel.sh show "tekst"` (panel na środku), `./tel.sh image URL` (obraz), a przede
wszystkim **po KAŻDYM skończonym zadaniu uruchom `./tel.sh done`** — na górze mojego
ekranu pojawi się pasek „✓ Claude skończył pracować", który sam zniknie, gdy dotknę
ekranu lub cokolwiek się na nim poruszy. (Nakładki wymagają uprawnienia „Wyświetlanie
nad aplikacjami"; jeśli zwróci `overlay_permission`, powiedz mi, żebym je włączył.)

Po każdym zadaniu napisz mi krótko, co widać na ekranie i jaki jest wynik, uruchom
`./tel.sh done` i czekaj na moją kolejną instrukcję. Sesję kończę ja — gdy napiszę
„koniec", przestań wysyłać polecenia (dostęp i tak odbieram, zatrzymując sesję
w aplikacji lub generując nowy kod).

Pierwsze zadanie: _(wpisz tutaj, np. „otwórz YouTube i włącz najnowszy film MrBeast na pełnym ekranie")_.

Kod sesji:
- TEMAT (TEL_BASE): `TEMAT`
- TOKEN (TEL_TOKEN): `TOKEN`
