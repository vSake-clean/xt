# Hak na słuchawki TWS X55

Notatki do przerabiania tanich słuchawek TWS X55. Zebrane 26.12.2026 na podstawie zdjęć płytki i źródeł z sieci.

**Pomysł wyjściowy:** „jailbreak, hack, cokolwiek" na własnych słuchawkach.
**Najciekawszy kierunek:** podmiana dźwięków (np. „Power on, connected") w firmware pchełek.
**Stan:** chip Bluetooth w pchełkach jest jeszcze **nieznany**. Nic nie zostało zrzucone, wgrane ani przelutowane.

## Pliki

| Plik | Co to |
|---|---|
| `zdjecia/plytka-1.jpg`, `plytka-2-najostrzejsze.jpg`, `plytka-3.jpg` | Zdjęcia płytki etui |
| `zdjecia/zblizenie-uklady.jpg` | Zbliżenie na układy (z `plytka-2`) |
| `zdjecia/zblizenie-LX6625.jpg` | Napis na głównym układzie: `LX6625`, `T0109` |
| `zdjecia/zblizenie-LED5-LED6-LED7.jpg` | Widać, że LED5 i LED7 nie są wlutowane |
| `sprawdz-sluchawki.sh` | Odczyt danych połączonych słuchawek (niczego nie zmienia) |
| `PROMPT.md` | Tekst do wklejenia sesji Claude Code działającej na komputerze |

## Płytka ze zdjęć

To płytka **etui ładującego**, nie słuchawek. Nie ma na niej Bluetootha ani dźwięku.

### Widać na zdjęciach

- Napis: `X55_LX6625_V3.3`, data `2025.07.25.`
- **IC1:** `LX6625`, druga linia `T0109`, obudowa 16 nóżek.
- **IC3:** mały układ, 5 nóżek, napisu nie da się odczytać.
- **IC4:** niewlutowany, w tym miejscu siedzi R10 = 0 Ω (zworka).
- **L1:** cewka, przy IC1.
- **R2** = `101` (100 Ω), **R8** i **R9** = `2R2` (2,2 Ω).
- **Wyświetlacz:** cyfry 188, po 4 kreski dla L i R.
- **Piny pchełek:** L+, L-, R-, R+ (sprężynowe).
- **LED1 do LED10:** LED5 i LED7 to puste pola. LED1 częściowo zasłania wyświetlacz.
- **Puste pola:** R1, R3, R12, C1, C6, C7, C8, C9.
- Złącze USB-C na górnej krawędzi.

### Przypuszczenia (niesprawdzone)

- LX6625 to układ „wszystko w jednym" do etui: ładowanie, przetwornica 5 V, wyświetlacz, może też diody. **Dokumentacji nie udało się znaleźć.**
- Podobne układy do etui miewają pamięć OTP (zapis tylko raz): [LY6696 ma 2 KB OTP](https://www.52audio.com/archives/168824.html), [SY8834 ma 8051 i 4 KB OTP](https://www.tkplusemi.com/uploads/SY8834%E5%AE%98%E7%BD%91%E8%B5%84%E6%96%99_1735635654.pdf). Jeśli LX6625 też, własnego softu się na niego nie wgra. Nie jest to reguła: [IP5528 ma pamięć MTP i aktualizację przez USB](http://www.ykkj-ic.com/media_library/application_20241211194357DJTB.pdf).
- R8 i R9 są prawdopodobnie w szereg z zasilaniem lewej i prawej pchełki.

## Pomysły

1. **Łatwy: światełka.** Dolutować LED5 i LED7 albo zmienić kolor wszystkich diod. Polaryzację sprawdzić miernikiem na działającej diodzie.
2. **Średni: własny mózg etui.** Wylutować LX6625, wstawić ESP32-C3 i rysować własne animacje na wyświetlaczu. Ładowanie baterii i pchełek trzeba wtedy zrobić osobno.
3. **Najlepszy: firmware pchełek.** Podmiana dźwięków, może nazwy Bluetooth.

## Krok 1: ustalić chip w pchełkach

X55 sprzedaje wielu producentów z różnymi chipami. W ofertach pojawiają się [AD6983D (JieLi) i AB5656C2 (Bluetrum)](https://www.alibaba.com/product-detail/X55-Sleep-Headset-TWS-Headphones-BT_1601705242495.html), a w kilku innych samo [中科蓝讯, czyli Bluetrum](https://detail.1688.com/offer/871959931422.html?sk=consign).

Połączyć słuchawki z Linuksem przez Bluetooth i uruchomić:

```bash
bash sprawdz-sluchawki.sh
```

| Modalias zawiera | Producent chipu |
|---|---|
| `v05D6` | Zhuhai Jieli (JieLi) |
| `v0642` | Bluetrum |

Jeśli tej linii nie ma albo numer jest inny, trzeba otworzyć pchełkę i odczytać napis z układu. Modalias to tylko wskazówka, napis na układzie jest pewniejszy.

## Krok 2, wariant JieLi

- Narzędzie: [jl-uboot-tool](https://github.com/kagaimiq/jl-uboot-tool). Czyta i zapisuje pamięć przez tryb UBOOT, który siedzi w ROM. Polecenia: `read <adres> <długość> <plik>`, `write <adres> <plik>`, `erase`, `dump`.
- AD6983D należy do rodziny AD698N (BR34). Status w narzędziu: [„Seems to Work", mało testowane](https://deepwiki.com/kagaimiq/jl-uboot-tool/1.2-supported-chips).
- Rozpakowanie firmware: [jl-misctools](https://github.com/troutstar/jl-misctools) (kopia repo kagaimiq).
- [Wejście w tryb UBOOT](https://github.com/kagaimiq/jl-uboot-tool/blob/main/docs/how-to-enter-uboot.md): tuż po starcie chipu wysyłać klucz `0x16EF` liniami USB, aż chip potwierdzi, ściągając D+ i D- do masy na 1 do 2 ms. Potem przełączyć linie na USB komputera.
- Uwaga na sprzeczność: dokumentacja mówi, że zegarem jest D-, a działający kod z opisu niżej używa **D+ jako zegara i D- jako danych**.
- Według JieLi chipy nowsze niż AC697x mają [szeregowe wgrywanie przez LDOIN](https://doc.zh-jieli.com/Tools/zh-cn/dev_tools/forced_upgrade/upgrade_and_download.html), czyli styk ładowania. W [AD6983D](https://www.yunthinker.net/wp-content/uploads/2024/08/AD6983D-Datasheet-V1.0.pdf) nóżka 7 (LDO_IN) ma też UART0. Producent wprost pisze, że [podstawkę robi się zwykle z etui](https://doc.zh-jieli.com/KDocs/master/%E9%9F%B3%E9%A2%91%E6%8A%80%E6%9C%AF%E5%BA%94%E7%94%A8%E6%96%87%E6%A1%A3%E5%85%A5%E5%8F%A3%E6%B1%87%E6%80%BB/JL%E8%93%9D%E7%89%99%E6%B5%8B%E8%AF%95%E7%9B%92%E7%94%A8%E4%BE%8B%E8%AF%B4%E6%98%8E.html), więc ta płytka z pinami może się przydać. Trzeba by odciąć piny od LX6625.

### Wzór: ktoś już to zrobił

[Opis hacka z 31.08.2026](https://tmon.ch/blog/airpods-max-clone) na klonie AirPods Max (picun F8 Pro, chip JL7018F8, **inna rodzina: BR28**):

- Wejście w UBOOT przez ESP32-S3: GPIO4 do D+, GPIO5 do D-, GPIO7 do zewnętrznego podciągnięcia ok. 4,7 kΩ.
- Zrzut 1 MB. W środku `tone/` z 46 plikami MP3 (24 kHz, mono, 24 kb/s).
- Firmware zaszyfrowany XOR-em z 16-bitowym kluczem chipu.
- Przygotowanie nowego dźwięku:
  ```bash
  ffmpeg -i moj.wav -ar 24000 -ac 1 -c:a libmp3lame -b:a 24k -write_xing 0 -id3v2_version 0 -f mp3 power_on.mp3
  ```
- Autor napisał własny skrypt pakujący i najpierw sprawdził, że przepakowanie bez zmian daje identyczny plik.
- Jedna z wersji ucegliła słuchawki. Uratował je oryginalny zrzut.

Rozmiary, adresy i klucz z tamtego opisu **nie pasują automatycznie** do X55.

## Krok 2, wariant Bluetrum

- Narzędzie: [bluetrum-tools](https://github.com/kagaimiq/bluetrum-tools), skrypt `download.py` przez UART lub USB. Testowane tylko na AB560x, z AB5656C może nie zadziałać.
- Przykład: `python3 download.py --port /dev/ttyUSB0`. Najpierw podłączyć UART, uruchomić skrypt, a [zasilanie chipu dać na końcu](https://github.com/kagaimiq/bluetrum-tools/issues/1).
- Pokrewny projekt: [Bluetrum_AB5682_Hacking](https://github.com/atc1441/Bluetrum_AB5682_Hacking).
- [AB5656C](https://www.bluetrum.com/product/showproduct.php?id=106): RISC-V 125 MHz, wewnętrzny flash 1 Mbit (128 KB), więc miejsca na dźwięki jest mało. [Karta AB5656C2](http://www.ch-chip.com/Data/ch-chip/upload/file/20230412/AB5656C2_AataSheet.pdf).

## Bezpieczeństwo

- Najpierw pełny zrzut **każdej pchełki osobno**, dwa razy, i porównanie sum kontrolnych. Dopiero potem jakikolwiek zapis.
- Lutować z odłączoną baterią. Zwarcie ogniwa litowego grozi pożarem.
- Nie podawać 5 V z USB na styk baterii pchełki.

## Do zrobienia

- [ ] Odczytać `Modalias` słuchawek
- [ ] Potwierdzić chip napisem na układzie w pchełce
- [ ] Spisać sprzęt: ESP32, przejściówka USB-UART, lutownica, miernik
- [ ] Zrobić zrzuty obu pchełek
- [ ] Rozpakować zrzut i znaleźć dźwięki
- [ ] Podmienić jeden dźwięk na próbę
