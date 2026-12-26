#!/usr/bin/env bash
# Wypisuje dane polaczonych teraz urzadzen Bluetooth. Tylko odczyt, adresy MAC sa zamazane.
command -v bluetoothctl >/dev/null || { echo "Brak bluetoothctl. Zainstaluj pakiet bluez." >&2; exit 1; }
wynik=$(
  for m in $(bluetoothctl devices | awk '/^Device/{print $2}'); do
    i=$(bluetoothctl info "$m")
    case "$i" in *"Connected: yes"*) echo "$i" ;; esac
  done | sed -E 's/([0-9A-F]{2}:){5}[0-9A-F]{2}/XX/g'
)
[ -n "$wynik" ] || { echo "Zadne urzadzenie nie jest polaczone. Najpierw polacz sluchawki przez Bluetooth." >&2; exit 1; }
echo "$wynik"
echo
case "$wynik" in *v05D6*) echo ">> JieLi (v05D6)" ;; esac
case "$wynik" in *v0642*) echo ">> Bluetrum (v0642)" ;; esac
case "$wynik" in *Modalias:*) ;; *) echo ">> Brak linii Modalias. Trzeba odczytac napis z ukladu w pchelce." ;; esac
