# Budowanie Karbyn OS na wynajętym serwerze

Instrukcja krok po kroku. Wynik to system, który uruchomimy w emulatorze na tym laptopie, jeszcze bez
telefonu. Całej drogi nikt jeszcze nie przeszedł: pierwsze budowanie prawie na pewno pokaże błędy do
poprawienia, a wtedy potrzebny będzie tekst błędu.

## 1. Jaki serwer

| | Minimum | Lepiej |
|---|---|---|
| System | Debian 12, x86_64 (Intel lub AMD, nie ARM) | |
| Pamięć RAM | 32 GB | 64 GB |
| Dysk SSD | 300 GB | 400 GB |
| Procesor | 8 rdzeni | 16 lub więcej |

- Wybierz serwer rozliczany za godziny. Im więcej rdzeni, tym krócej trwa budowanie.
- Opłata leci, dopóki serwer istnieje, także gdy nic nie robi. Po wszystkim usuń go, samo wyłączenie
  zwykle nie wystarcza.
- Zaloguj się kluczem SSH, nie hasłem.
- Nie wgrywaj tam żadnych prywatnych kluczy. Systemu z takiego serwera nie dawaj nikomu do używania,
  jest podpisany kluczami testowymi, które zna każdy.

## 2. Zaloguj się i pobierz projekt

W PowerShell na laptopie. Zamiast `ADRES` wpisz adres IP serwera, a zamiast `root` swoją nazwę
użytkownika, jeśli jest inna.

```powershell
ssh root@ADRES
```

Od tej chwili polecenia działają na serwerze. Adres projektu skopiuj ze strony na GitHubie,
z zielonego przycisku *Code*:

```bash
apt update && apt install -y git tmux
git clone ADRES-PROJEKTU karbyn-projekt
```

Jeśli projekt nie jest na GitHubie, spakuj go na laptopie i wyślij:

```powershell
tar -czf ..\karbyn.tgz --exclude=./build .
scp ..\karbyn.tgz root@ADRES:
```

a na serwerze rozpakuj: `mkdir karbyn-projekt && tar -xzf karbyn.tgz -C karbyn-projekt`.

## 3. Zbuduj jedną komendą

Budowanie trwa długo. `tmux` sprawia, że nie przerwie go zerwane połączenie. Po rozłączeniu zaloguj
się ponownie i wpisz `tmux attach`.

```bash
tmux
```

```bash
bash karbyn-projekt/scripts/server.sh 2>&1 | tee budowanie.log
```

Skrypt sprawdza serwer, instaluje narzędzia, pobiera ponad 130 GB źródeł, sprawdza podpis GrapheneOS
i buduje system. Po błędzie można go uruchomić ponownie, zacznie tam, gdzie skończył.

Gdy się uda, na końcu jest linia `done:` ze ścieżką do gotowego pliku. Gdy nie, zapisz ostatnie 100
linii: `tail -n 100 budowanie.log`.

## 4. System na telefon

Dopiero gdy wersja na emulator działa. Podaj nazwę kodową Pixela, na przykład `tegu` dla Pixela 9a:

```bash
bash karbyn-projekt/scripts/server.sh tegu 2>&1 | tee budowanie.log
```

```bash
bash karbyn-projekt/scripts/release.sh ~/karbyn tegu
```

Drugie polecenie tworzy klucze, podpisuje system i robi pliki do instalacji. Kto ma te klucze, może
zrobić aktualizację, którą przyjmie każdy telefon. Właściciel wynajętego serwera może je odczytać,
więc takiej wersji używaj tylko na własnych telefonach testowych. System dla ludzi trzeba podpisać na
komputerze, do którego nikt inny nie ma dostępu.

## 5. Zabierz gotowy system

Znowu w PowerShell na laptopie:

```powershell
scp root@ADRES:karbyn/out/target/product/emu64x/sdk-repo-linux-system-images.zip C:\sciezka\do\karbyn\build\
```

Potem usuń serwer. Plik z folderu `build` da się uruchomić w emulatorze, który już tu jest.

## Co wtedy sprawdzimy, a czego nie

W emulatorze sprawdzimy, czy system startuje, czy wszystkie aplikacje Karbyn są na miejscu, czy
działają ostrzejsze ustawienia i czy Zapora blokuje internet w prawdziwym GrapheneOS.

Emulator nie ma jednak wielu zabezpieczeń telefonu. Port USB, wyjęcie karty SIM, układ zabezpieczający
i blokadę bootloadera sprawdzi dopiero Pixel, najlepiej z serii 8 do 10.
