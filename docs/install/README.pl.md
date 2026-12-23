# Instalacja

[English](README.md) · **Polski** · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Українська](README.uk.md)

[← Wróć do opisu](../readme/README.pl.md)

Są trzy sposoby. Dwa pierwsze działają już dziś. Trzeci wymaga zbudowanego systemu, którego jeszcze nie ma.

| | | |
|---|---|---|
| **1. Na komputerze** | Dwa telefony w okienkach. Twojemu telefonowi nic się nie stanie. | działa |
| **2. Pojedyncze aplikacje na telefonie z Androidem** | Karbyn SMS, Karbyn Call, Notatki, Sejf, Safe Share i ekran główny na Androidzie 13 lub nowszym. | działa |
| **3. Cały system na Pixelu** | Zastępuje Androida i kasuje telefon. | jeszcze niedostępne |

## 1. Na komputerze

Potrzebny jest Windows 10 lub 11 z procesorem Intel albo AMD, 16 GB pamięci i 25 GB wolnego miejsca na dysku.

1. [Pobierz projekt jako plik ZIP](../../../../archive/refs/heads/main.zip) i go rozpakuj. Nie do folderu w chmurze, takiego jak OneDrive.
2. Zainstaluj Pythona, jeśli go nie masz. Otwórz menu Start, wpisz `cmd`, naciśnij Enter i wklej:

   ```
   winget install Python.Python.3.12
   ```
3. Kliknij dwukrotnie `start.cmd` w rozpakowanym folderze. Jeśli Windows ostrzega przed nieznanym plikiem, wybierz *Więcej informacji*, a potem *Uruchom mimo to*.
4. W oknie pojawi się odnośnik do licencji narzędzi Androida. Wpisz `yes`, jeśli ją akceptujesz.
5. Poczekaj. Pierwszy start pobiera około 2 GB i tworzy dwa telefony. Następne są dużo szybsze.
6. Otworzą się dwa okna: Ala i Ola. Nie zamykaj czarnego okna, bo to ono przenosi między nimi wiadomości.

Co wypróbować:

- Napisz z Ali do Oli w Karbyn SMS i zadzwoń w Karbyn Call. Pierwszy start już je ze sobą połączył. Mikrofon emulatora jest wyłączony, dopóki nie włączysz go w jego menu.
- Odbierz internet Torowi w Zaporze i zobacz, jak traci połączenie.
- Przytrzymaj przycisk w Tarczy. Telefon się zrestartuje.

Na Linuksie uruchom `sh start.sh`. Tego jeszcze nikt nie sprawdził. Żeby wszystko usunąć, skasuj folder.

## 2. Pojedyncze aplikacje na telefonie z Androidem

Na telefonie zostaje jego Android. Potrzebny jest Android 13 lub nowszy.

1. Otwórz na telefonie [najnowsze wydanie](../../../../releases/latest) i dotknij plików, które chcesz pobrać.
2. Otwórz pobrany plik. Android zapyta, czy przeglądarka może instalować aplikacje: zezwól i wróć.
3. Przy Karbyn SMS niektóre telefony blokują dostęp do SMS-ów aplikacjom spoza Sklepu Play. Otwórz *Ustawienia > Aplikacje > Karbyn SMS*, dotknij trzech kropek i wybierz *Zezwól na ustawienia z ograniczeniami*.
4. Żeby używać ekranu głównego, naciśnij przycisk ekranu głównego i wybierz *Karbyn Home*.

| | |
|---|---|
| `Karbyn-SMS` | Parowanie przez skanowanie. Obie osoby potrzebują tej aplikacji i SMS-ów w abonamencie. |
| `Karbyn-Call` | Wymaga Karbyn-SMS i [serwera pośredniego](../calls.md#relay). |
| `Karbyn-Notes` | Działa samodzielnie. |
| `Karbyn-Vault` | Działa samodzielnie, także na Androidzie 8 i nowszych. |
| `Karbyn-SafeShare` | Działa samodzielnie. Pojawia się w menu udostępniania. |
| `Karbyn-Home` | Działa samodzielnie. |

Tarcza, Zapora i Karbyn Store muszą być częścią systemu, dlatego ich tu nie ma. Na zwykłym Androidzie brakuje też ochrony samego systemu. Pliki są podpisane kluczem wersji pokazowej. Późniejszą wersję trzeba będzie może zainstalować od nowa, a to skasuje dane tych aplikacji.

Żeby sprawdzić pobrany plik, porównaj go z `SHA256SUMS.txt` z tego samego wydania:

```powershell
Get-FileHash Karbyn-SMS-0.7.0.apk
```

## 3. Cały system na Pixelu

**Nie ma jeszcze czego pobrać.** System nie był nigdy zbudowany ani uruchomiony na telefonie. Tak będzie wyglądać instalacja, żeby było wiadomo, co Cię czeka:

1. Weź Pixela, którego [obsługuje GrapheneOS](https://grapheneos.org/faq#supported-devices). Na innych telefonach to nie zadziała. Telefonów kupionych u operatora często nie da się odblokować.
2. Zrób kopię wszystkiego. Telefon zostanie skasowany dwa razy.
3. W Androidzie dotknij siedem razy *Ustawienia > Telefon – informacje > Numer kompilacji*, a potem włącz *System > Opcje programisty > Zdjęcie blokady OEM*.
4. Pobierz plik instalacyjny i sprawdź jego podpis.
5. Podłącz telefon do komputera i odblokuj bootloader: `fastboot flashing unlock`. Potwierdź na telefonie.
6. Uruchom skrypt instalacyjny z pobranego pliku. Wgra system i klucz, którym telefon będzie go sprawdzał.
7. Zablokuj bootloader z powrotem: `fastboot flashing lock`. Bez tego każdy może podmienić system.
8. Po pierwszym uruchomieniu działa już wszystko z listy [Włączone od pierwszego uruchomienia](../readme/README.pl.md#włączone-od-pierwszego-uruchomienia). Opcje programisty są wyłączone.

Jeśli znasz Linuksa i masz 32 GB pamięci oraz 300 GB miejsca albo wynajmiesz taki serwer, zbudujesz system jedną komendą: [instrukcja po polsku](../budowanie-na-serwerze.md). Taki system jest podpisany publicznymi kluczami testowymi. Używaj go tylko do testów i nie blokuj z nim bootloadera.

## Gdy coś nie działa

- **Emulator pisze, że nie działa hypervisor.** Otwórz *Włącz lub wyłącz funkcje systemu Windows*, zaznacz *Platforma funkcji Hypervisor systemu Windows* i uruchom komputer ponownie. Jeśli to nie pomoże, włącz wirtualizację w BIOS-ie.
- **Okna działają powoli.** Zamknij inne programy. Oba telefony potrzebują około 6 GB pamięci.
- **`start.cmd` zatrzymał się w połowie.** Uruchom go ponownie. Dokończy to, czego brakuje.
- **Zamknięto jeden z telefonów.** Kliknij jeszcze raz dwukrotnie `start.cmd`.
