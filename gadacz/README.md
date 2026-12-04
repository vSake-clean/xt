# Gadacz – czat głosowy do Minecrafta (Fabric 26.3)

Mod instalują **tylko gracze**. Serwer nic nie musi mieć: działa na każdym serwerze (także vanilla) i w świecie otwartym dla LAN.
Jeśli dwie osoby mają moda i są na tym samym serwerze, **same się znajdują i mogą gadać**. Nie trzeba niczego klikać.

## Instalacja

### Najprościej: paczka Adrenaline + Gadacz

[`Adrenaline+Gadacz.mrpack`](Adrenaline+Gadacz.mrpack) to paczka wydajnościowa [Adrenaline](https://modrinth.com/modpack/adrenaline)
(Sodium, Lithium, FerriteCore i inne, licencja MIT) z dołożonym Gadaczem. Zawiera już Fabric API.

- **Modrinth App**: *Dodaj instancję → Z pliku* → wybierz `Adrenaline+Gadacz.mrpack`.
- **Prism Launcher**: *Dodaj instancję → Importuj* → wybierz ten plik.

Masz już Adrenaline? Wrzuć tylko `Gadacz.jar` do folderu `mods` tej instancji.

### Ręcznie

1. Zainstaluj [Fabric Loader](https://fabricmc.net/use/) dla Minecrafta **26.3**.
2. Wrzuć do folderu `mods`:
   - [`Gadacz.jar`](Gadacz.jar) (ten mod),
   - [Fabric API](https://modrinth.com/mod/fabric-api) dla 26.3 (0.161 lub nowsze; Fabric Loader 0.19.5 lub nowszy).
3. Uruchom grę. Na macOS przy pierwszym starcie zezwól na dostęp do mikrofonu.

## Sterowanie

| Klawisz | Co robi |
|---|---|
| **V** (przytrzymaj) | mówisz (push-to-talk) |
| **G** (przytrzymaj) | krzyczysz: zasięg 64 bloki |
| **kucanie** + V | szepczesz: zasięg 8 bloków |
| **M** | wycisz / włącz mikrofon |
| **B** | menu Gadacza (zakładki: Mówienie, Głośność, Grupa, Gracze, Urządzenia) |
| **N** | menu od razu na liście graczy |

Klawisze zmienisz w *Opcje → Sterowanie → Gadacz*. Menu otworzysz też przyciskiem **Gadacz** w menu pauzy (Esc).

## Funkcje

- **Głos przestrzenny.** Im dalej gracz, tym ciszej (normalnie 32 bloki), a słychać też, z której strony mówi.
- **Push-to-talk** albo **aktywacja głosem**, przełączane w menu.
- **Szept** (kucanie) i **krzyk** (G).
- **Grupy** z hasłem. Członkowie słyszą się z każdej odległości, inni ich nie słyszą.
- **Rozmowy prywatne 1 na 1** z zaproszeniem `[Odbierz] / [Odrzuć]`.
- **Nie przeszkadzać**: nikt do Ciebie nie zadzwoni.
- **Wyciszanie wybranego gracza** i **suwak głośności** dla każdego osobno (menu → *Gracze*, klawisz N).
  Najedź na nick: widać, czy konto jest potwierdzone (✔/✖) i jak idzie połączenie.
- **Grupę założysz i rozmowę zaczniesz z menu** (zakładka *Grupa*), bez wpisywania komend.
- **Wskaźnik na ekranie**: czy mówisz, wyciszenie, grupa, rozmowa, kto teraz mówi (z twarzą gracza).
  W zakładce *Głośność* wyłączysz go albo przeniesiesz do innego rogu.
- **Osobne głośności**: ogólna, zbliżeniowa, grupa, rozmowa prywatna. Do tego wzmocnienie mikrofonu.
- **Bramka szumów** z podglądem poziomu mikrofonu (cisza i szum klawiatury nie są wysyłane).
- **Test mikrofonu**: słyszysz siebie tak, jak słyszą Cię inni (najlepiej w słuchawkach).
- **Dźwięki** przy wejściu do grupy i wyjściu z niej, przy dzwonieniu i rozłączaniu.
- **Wybór urządzeń**: mikrofon i głośnik.
- Admin serwera **nie ma na nic wpływu**. Wszystko ustawiają gracze.

## Komendy (działają u Ciebie, nie na serwerze)

```
/gadacz                         – stan połączenia i pomoc
/gadacz menu                    – otwiera menu
/gadacz grupa stworz <nazwa> [hasło]
/gadacz grupa dolacz <nazwa> [hasło]
/gadacz grupa wyjdz
/gadacz zadzwon <gracz>
/gadacz odbierz | odrzuc | rozlacz
/gadacz nieprzeszkadzac
```

Grupa to nazwa plus hasło: kto wpisze to samo, jest w tej samej grupie.

## Jak to działa (bez serwera moda)

1. Każdy gracz z modem nasłuchuje na swoim „adresie” na **darmowych, publicznych brokerach MQTT** (`broker.emqx.io`, `broker.hivemq.com`, `test.mosquitto.org`).
2. Gdy mod widzi kogoś na liście graczy (TAB), wysyła mu „cześć” z kluczem szyfrującym.
3. Gracze poznają swoje adresy w internecie (darmowe serwery **STUN** Google i Cloudflare) i **przebijają się przez routery**, żeby głos leciał **bezpośrednio** (UDP).
4. Gdy router na to nie pozwala, głos idzie **przez publiczny broker**. To przekaźnik zapasowy, trochę wolniejszy.
5. Wszystko jest **szyfrowane end-to-end** (X25519 + AES-256-GCM). Brokery widzą tylko szyfrowane bajty.
6. Tożsamość gracza jest sprawdzana przez **serwery Mojang**, więc nikt nie podszyje się pod Twojego kolegę. Konta offline są oznaczone jako *niezweryfikowane*.

Kodek głosu to **Opus** w czystej Javie (Concentus), wbudowany w jar. Działa tak samo na Windows, macOS i Linux.

Stan połączenia z każdym graczem widać w menu → *Gracze*: „bezpośrednio” albo „przez przekaźnik”.

## Ograniczenia

- Działa tylko z **darmowych, publicznych** usług. Jeśli wszystkie trzy brokery padną naraz, gracze się nie znajdą.
  Listę brokerów i serwerów STUN zmienisz w `config/gadacz.json`.
- Przy bardzo restrykcyjnych sieciach (np. szkolnych) połączenie bezpośrednie może się nie udać. Wtedy głos idzie przez przekaźnik i może mieć większe opóźnienie.
- Głos przestrzenny działa w zasięgu, w którym serwer pokazuje innych graczy (zwykle co najmniej 48 bloków).

## Budowanie

Wymaga JDK 25.

```
./gradlew build      # gotowy jar: build/libs/gadacz-1.0.0.jar
./gradlew test       # 251 testów: sieć, przekaźnik, grupy, rozmowy, szyfrowanie, kodek, bufor, ustawienia
./gradlew runClientGameTest   # test w prawdziwej grze: klawisze, menu, układ okien w 4 rozdzielczościach, HUD
```

## Ustawienia

Plik `config/gadacz.json` jest tworzony przy pierwszym uruchomieniu. Prawie wszystko zmienisz też w menu (klawisz B).
Zasięgi (`whisperRange`, `normalRange`, `shoutRange`) i listy `brokers` oraz `stunServers` zmieniasz tylko w pliku.
