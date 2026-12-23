<p align="center"><img src="../images/banner.gif" alt="Karbyn OS" width="720"></p>

<h3 align="center">Prywatny system na telefon, oparty na GrapheneOS</h3>

<p align="center">Szyfrowane SMS-y i rozmowy, awaryjny restart i zapora dla każdej aplikacji. Włączone od pierwszego uruchomienia.</p>

<p align="center"><a href="../../README.md">English</a> · <b>Polski</b> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <a href="README.es.md">Español</a> · <a href="README.uk.md">Українська</a></p>

<p align="center"><img src="../images/screens-pl.webp" alt="Co jest w środku"></p>

> [!WARNING]
> **To wersja pokazowa.** Aplikacje działają i można je wypróbować w emulatorze Androida. Sam system nie był jeszcze zbudowany ani uruchomiony na telefonie, a kodu nie sprawdził nikt spoza projektu. Nie polegaj na nim tam, gdzie to ważne.

## Pobierz

| | | |
|---|---|---|
| **Na komputerze** | Dwa telefony w okienkach, uruchamiane dwukrotnym kliknięciem. Twojemu telefonowi nic się nie stanie. | **[Instrukcja](../install/README.pl.md#1-na-komputerze)** |
| **Na telefonie z Androidem** | Karbyn SMS, Karbyn Call, Notatki, Sejf, Safe Share i ekran główny, na Androidzie 13 lub nowszym. | **[Pobierz](../../../../releases/latest)** · [Instrukcja](../install/README.pl.md#2-pojedyncze-aplikacje-na-telefonie-z-androidem) |
| **Cały system na Pixelu** | Jeszcze niedostępny: najpierw trzeba go zbudować i przetestować. | [Jak to będzie wyglądać](../install/README.pl.md#3-cały-system-na-pixelu) |

Budowanie systemu wymaga Linuksa, 32 GB pamięci i około 240 GB miejsca na dysku. Opisuje je [instrukcja po polsku](../budowanie-na-serwerze.md).

## Co jest w środku

| | |
|---|---|
| **Karbyn&nbsp;SMS** | Wiadomości szyfrowane od telefonu do telefonu, wysyłane zwykłym SMS-em, z [libsignal](https://github.com/signalapp/libsignal). Bez konta i bez serwera. Dwie osoby łączą się, skanując nawzajem swoje kody QR. |
| **Karbyn&nbsp;Call** | Szyfrowane rozmowy z modulatorem głosu. Serwer pośredni przekazuje dźwięk, ale nie może go podsłuchać. |
| **Tarcza** | Restartuje telefon i usuwa klucze szyfrujące z pamięci: przyciskiem, pięcioma naciśnięciami przycisku zasilania, po 5 błędnych hasłach albo po wyjęciu karty SIM. |
| **Zapora** | Odbiera internet dowolnej aplikacji albo daje go na 5, 15 lub 60 minut. Nowe aplikacje zaczynają bez internetu. |
| **Karbyn&nbsp;Store** | Pierwszego dnia instaluje Signal, Session, Telegram, Proton Mail i Tor Browser, a potem codziennie je aktualizuje. Sprawdza podpis twórcy i odrzuca wszystko inne. Po więcej aplikacji prowadzą F-Droid i Accrescent. |
| **Notatki** | Szyfrowane notatki ze zdjęciami, chronione własnym hasłem. |
| **Sejf** | Szyfruje pliki hasłem. Mały program otworzy je także na komputerze. |
| **Safe&nbsp;Share** | Usuwa lokalizację, model telefonu i daty ze zdjęć, filmów i plików PDF, zanim je wyślesz. |
| **Telefon,&nbsp;SMS** | Do kontaktu z każdym, kto nie ma Karbyn OS. Obie aplikacje jasno mówią, że nic nie jest szyfrowane. |
| **Ekran&nbsp;główny** | Zegar, wyszukiwarka, przeciąganie ikon, kropki powiadomień i sześć kolorów. |

Każda aplikacja działa w 15 językach.

<p align="center"><img src="../images/chat.webp" alt="Karbyn SMS" width="560"><br><sub>Karbyn SMS na dwóch telefonach. Przez sieć idzie tylko nieczytelny tekst.</sub></p>

## Włączone od pierwszego uruchomienia

Niczego nie trzeba włączać, a opcje programisty zostają wyłączone.

- Port USB tylko ładuje. Komputer nie widzi żadnego urządzenia.
- Zablokowany telefon restartuje się po 4 godzinach, po 5 błędnych hasłach i po wyjęciu karty SIM.
- Nowe aplikacje nie mają internetu, czujników ani podglądu schowka, dopóki im nie pozwolisz.
- Cyfry na klawiaturze PIN zmieniają miejsca.
- Nieużywane Wi-Fi, Bluetooth i NFC same się wyłączają, a lokalizacja jest wyłączona.
- Na telefonach, które to potrafią, wszystkie aplikacje chroni znakowanie pamięci.

Pełna lista w porównaniu z GrapheneOS: [docs/security.md](../security.md)

## Czego nie potrafi

- Sieć komórkowa zawsze wie, gdzie jest telefon z włączonym radiem.
- Przy szyfrowanych SMS-ach operator nadal widzi, kto do kogo pisze i kiedy.
- Nie ma telefonu, do którego nie da się włamać. Długie hasło i restart zostawiają atakującemu najmniej możliwości.
- Pięć naciśnięć przycisku zasilania zastępuje połączenie SOS z Androida. Połączenia alarmowe z ekranu blokady nadal działają.

## Dokumentacja

- [security.md](../security.md): zabezpieczenia, ograniczenia i otwarte sprawy
- [messages-protocol.md](../messages-protocol.md): jak działają szyfrowane SMS-y
- [calls.md](../calls.md): jak działają rozmowy i jak uruchomić serwer pośredni
- [vault-format.md](../vault-format.md): format plików Sejfu
- [roadmap.md](../roadmap.md): co dalej
- [development.md](../development.md): testy, budowanie, układ projektu

Dokumenty są po angielsku.

## Licencja

MIT, z wyjątkiem Karbyn SMS, który ze względu na libsignal jest na licencji AGPL-3.0.

Karbyn OS nie jest powiązany z GrapheneOS, Signal, Session, Telegram, Proton ani Tor Project i nie ma ich poparcia.
