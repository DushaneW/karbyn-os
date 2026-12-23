# Installation

[English](README.md) · [Polski](README.pl.md) · **Deutsch** · [Français](README.fr.md) · [Español](README.es.md) · [Українська](README.uk.md)

[← Zurück zur Übersicht](../readme/README.de.md)

Es gibt drei Wege. Die ersten beiden funktionieren heute. Der dritte braucht ein gebautes System, das es noch nicht gibt.

| | | |
|---|---|---|
| **1. Am Computer** | Zwei Telefone in Fenstern. Deinem eigenen Telefon passiert nichts. | funktioniert |
| **2. Einzelne Apps auf einem Android-Telefon** | Karbyn SMS, Karbyn Call, Notizen, Tresor, Safe Share und der Startbildschirm ab Android 13. | funktioniert |
| **3. Das ganze System auf einem Pixel** | Ersetzt Android und löscht das Telefon. | noch nicht verfügbar |

## 1. Am Computer

Nötig sind Windows 10 oder 11 mit Intel- oder AMD-Prozessor, 16 GB Arbeitsspeicher und 25 GB freier Speicherplatz.

1. [Lade das Projekt als ZIP-Datei herunter](../../../../archive/refs/heads/main.zip) und entpacke es. Nicht in einen Cloud-Ordner wie OneDrive.
2. Installiere Python, falls es fehlt. Öffne das Startmenü, tippe `cmd`, drücke Enter und füge ein:

   ```
   winget install Python.Python.3.12
   ```
3. Doppelklicke im entpackten Ordner auf `start.cmd`. Warnt Windows vor einer unbekannten Datei, wähle *Weitere Informationen* und dann *Trotzdem ausführen*.
4. Das Fenster zeigt einen Link zur Lizenz der Android-Werkzeuge. Tippe `yes`, wenn du sie annimmst.
5. Warte. Der erste Start lädt rund 2 GB und erstellt zwei Telefone. Spätere Starts sind viel schneller.
6. Zwei Fenster öffnen sich: Ala und Ola. Lass das schwarze Fenster offen, es überträgt die Nachrichten zwischen ihnen.

Zum Ausprobieren:

- Schreib in Karbyn SMS von Ala an Ola und ruf in Karbyn Call an. Der erste Start hat die beiden schon verbunden. Das Mikrofon des Emulators ist aus, bis du es in seinem Menü einschaltest.
- Nimm Tor Browser in der Firewall das Internet und sieh zu, wie er die Verbindung verliert.
- Halte den Knopf im Schild gedrückt. Das Telefon startet neu.

Unter Linux: `sh start.sh`. Das wurde noch nicht getestet. Um alles zu entfernen, lösche den Ordner.

## 2. Einzelne Apps auf einem Android-Telefon

Das Telefon behält sein Android. Nötig ist Android 13 oder neuer.

1. Öffne die [neueste Version](../../../../releases/latest) auf dem Telefon und tippe auf die gewünschten Dateien.
2. Öffne die geladene Datei. Android fragt, ob der Browser Apps installieren darf: erlaube es und geh zurück.
3. Bei Karbyn SMS sperren manche Telefone die SMS-Berechtigung für Apps von außerhalb des Play Store. Öffne *Einstellungen > Apps > Karbyn SMS*, tippe auf die drei Punkte und wähle *Eingeschränkte Einstellungen zulassen*.
4. Für den Startbildschirm drücke die Home-Taste und wähle *Karbyn Home*.

| | |
|---|---|
| `Karbyn-SMS` | Koppeln durch Scannen. Beide brauchen die App und einen SMS-Tarif. |
| `Karbyn-Call` | Braucht Karbyn-SMS und einen [Relay-Server](../calls.md#relay). |
| `Karbyn-Notes` | Funktioniert für sich. |
| `Karbyn-Vault` | Funktioniert für sich, auch ab Android 8. |
| `Karbyn-SafeShare` | Funktioniert für sich. Erscheint im Teilen-Menü. |
| `Karbyn-Home` | Funktioniert für sich. |

Schild, Firewall und Karbyn Store müssen Teil des Systems sein und fehlen hier. Unter normalem Android fehlt auch der Schutz des Systems selbst. Die Dateien sind mit einem Vorschau-Schlüssel signiert. Eine spätere Version muss vielleicht neu installiert werden, was die Daten dieser Apps löscht.

Um eine Datei zu prüfen, vergleiche sie mit `SHA256SUMS.txt` aus derselben Version:

```powershell
Get-FileHash Karbyn-SMS-0.7.0.apk
```

## 3. Das ganze System auf einem Pixel

**Es gibt noch keinen Download.** Das System wurde nie gebaut oder auf einem Telefon gestartet. So wird die Installation aussehen, damit du weißt, was kommt:

1. Nimm ein Pixel, das [GrapheneOS unterstützt](https://grapheneos.org/faq#supported-devices). Andere Telefone gehen nicht. Telefone vom Mobilfunkanbieter lassen sich oft nicht entsperren.
2. Sichere alles. Das Telefon wird zweimal gelöscht.
3. Tippe in Android siebenmal auf *Einstellungen > Über das Telefon > Build-Nummer* und schalte dann *System > Entwickleroptionen > OEM-Entsperrung* ein.
4. Lade die Installationsdatei herunter und prüfe ihre Signatur.
5. Verbinde das Telefon mit dem Computer und entsperre den Bootloader: `fastboot flashing unlock`. Bestätige am Telefon.
6. Starte das Installationsskript aus der Datei. Es schreibt das System und den Schlüssel, mit dem das Telefon es prüft.
7. Sperre den Bootloader wieder: `fastboot flashing lock`. Ohne diesen Schritt kann jeder das System austauschen.
8. Nach dem ersten Start ist alles aus der Liste [Eingeschaltet ab dem ersten Start](../readme/README.de.md#eingeschaltet-ab-dem-ersten-start) aktiv. Die Entwickleroptionen sind aus.

Wer Linux mit 32 GB Arbeitsspeicher und 300 GB Speicherplatz hat oder einen solchen Server mietet, kann das System mit einem Befehl bauen: [Build the OS](../development.md#build-the-os). Ein solcher Build ist mit öffentlichen Testschlüsseln signiert. Nutze ihn nur zum Testen und sperre den Bootloader damit nicht.

## Wenn etwas nicht klappt

- **Der Emulator meldet, dass kein Hypervisor läuft.** Öffne *Windows-Features aktivieren oder deaktivieren*, setze den Haken bei *Windows-Hypervisor-Plattform* und starte neu. Hilft das nicht, schalte die Virtualisierung im BIOS ein.
- **Die Fenster sind langsam.** Schließe andere Programme. Die beiden Telefone brauchen rund 6 GB Arbeitsspeicher.
- **`start.cmd` ist mittendrin stehen geblieben.** Starte es noch einmal. Es macht mit dem weiter, was fehlt.
- **Ein Telefon wurde geschlossen.** Doppelklicke noch einmal auf `start.cmd`.
