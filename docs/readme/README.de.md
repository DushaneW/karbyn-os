<p align="center"><img src="../images/banner.gif" alt="Karbyn OS" width="720"></p>

<h3 align="center">Ein privates Handy-Betriebssystem auf Basis von GrapheneOS</h3>

<p align="center">Verschlüsselte SMS und Anrufe, ein Notfall-Neustart und eine Firewall für jede App. Eingeschaltet ab dem ersten Start.</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.pl.md">Polski</a> · <b>Deutsch</b> · <a href="README.fr.md">Français</a> · <a href="README.es.md">Español</a> · <a href="README.uk.md">Українська</a></p>

<p align="center"><img src="../images/screens-de.webp" alt="Was drin ist"></p>

> [!WARNING]
> **Dies ist eine Vorschau.** Die Apps funktionieren und lassen sich in einem Android-Emulator ausprobieren. Das System selbst wurde noch nicht gebaut oder auf einem Telefon gestartet, und niemand außerhalb des Projekts hat den Code geprüft. Verlass dich nicht darauf, wenn es darauf ankommt.

## Herunterladen

| | | |
|---|---|---|
| **Am Computer** | Zwei Telefone in Fenstern, gestartet per Doppelklick. Deinem eigenen Telefon passiert nichts. | **[Anleitung](../install/README.de.md#1-am-computer)** |
| **Auf einem Android-Telefon** | Karbyn SMS, Karbyn Call, Notizen, Tresor, Safe Share und der Startbildschirm, ab Android 13. | **[Herunterladen](../../../../releases/latest)** · [Anleitung](../install/README.de.md#2-einzelne-apps-auf-einem-android-telefon) |
| **Das ganze System auf einem Pixel** | Noch nicht verfügbar: Es muss erst gebaut und getestet werden. | [Was dich erwartet](../install/README.de.md#3-das-ganze-system-auf-einem-pixel) |

Um das System zu bauen, braucht es Linux, 32 GB Arbeitsspeicher und rund 240 GB Speicherplatz. [Die Entwickler-Anleitung](../development.md#build-the-os) beschreibt es.

## Was drin ist

| | |
|---|---|
| **Karbyn&nbsp;SMS** | Ende-zu-Ende-verschlüsselte Nachrichten über normale SMS, mit [libsignal](https://github.com/signalapp/libsignal). Ohne Konto und ohne Server. Zwei Personen koppeln sich, indem sie gegenseitig ihren QR-Code scannen. |
| **Karbyn&nbsp;Call** | Verschlüsselte Anrufe mit Stimmverzerrer. Der Server dazwischen leitet den Ton weiter und kann nicht mithören. |
| **Schild** | Startet das Telefon neu und entfernt so die Schlüssel aus dem Speicher: per Knopf, mit fünfmal Drücken der Ein-/Aus-Taste, nach 5 falschen Passwörtern oder wenn die SIM-Karte entnommen wird. |
| **Firewall** | Nimmt jeder App das Internet oder gibt es für 5, 15 oder 60 Minuten. Neue Apps starten ohne. |
| **Karbyn&nbsp;Store** | Installiert am ersten Tag Signal, Session, Telegram, Proton Mail und Tor Browser und aktualisiert sie täglich. Er prüft die Signatur der Entwickler und lehnt alles andere ab. F-Droid und Accrescent führen zu weiteren Apps. |
| **Notizen** | Verschlüsselte Notizen mit Fotos, geschützt durch ein eigenes Passwort. |
| **Tresor** | Verschlüsselt Dateien mit einem Passwort. Ein kleines Programm öffnet sie auch am Computer. |
| **Safe&nbsp;Share** | Entfernt Standort, Gerät und Datum aus Fotos, Videos und PDF-Dateien, bevor sie verschickt werden. |
| **Telefon,&nbsp;SMS** | Für alle, die kein Karbyn OS haben. Beide sagen deutlich, dass nichts verschlüsselt ist. |
| **Startbildschirm** | Uhr, Suche, Verschieben per Ziehen, Punkte für Benachrichtigungen und sechs Farben. |

Jede App spricht 15 Sprachen.

<p align="center"><img src="../images/chat.webp" alt="Karbyn SMS" width="560"><br><sub>Karbyn SMS auf zwei Telefonen. Durch das Netz geht nur unlesbarer Text.</sub></p>

## Eingeschaltet ab dem ersten Start

Nichts muss eingeschaltet werden, und die Entwickleroptionen bleiben aus.

- Der USB-Anschluss lädt nur. Ein Computer findet kein Gerät.
- Ein gesperrtes Telefon startet nach 4 Stunden neu, nach 5 falschen Passwörtern und wenn die SIM-Karte entnommen wird.
- Neue Apps bekommen kein Internet, keine Sensoren und keinen Blick in die Zwischenablage, bis du es erlaubst.
- Die Ziffern der PIN-Eingabe wechseln ihre Plätze.
- WLAN, Bluetooth und NFC schalten sich ab, wenn sie nicht gebraucht werden, und der Standort ist aus.
- Memory Tagging schützt alle Apps auf Telefonen, die es unterstützen.

Die ganze Liste im Vergleich mit GrapheneOS: [docs/security.md](../security.md)

## Was es nicht kann

- Das Mobilfunknetz weiß immer, wo ein Telefon mit aktivem Funk ist.
- Auch bei verschlüsselten SMS sieht der Betreiber, wer wem wann schreibt.
- Kein Telefon ist unknackbar. Ein langes Passwort und ein Neustart lassen einem Angreifer am wenigsten übrig.
- Fünfmal Drücken der Ein-/Aus-Taste ersetzt den SOS-Anruf von Android. Notrufe vom Sperrbildschirm funktionieren weiter.

## Dokumentation

- [security.md](../security.md): Schutz, Grenzen und offene Punkte
- [messages-protocol.md](../messages-protocol.md): wie verschlüsselte SMS funktionieren
- [calls.md](../calls.md): wie Anrufe funktionieren und wie man ein Relay betreibt
- [vault-format.md](../vault-format.md): das Format der Tresor-Dateien
- [roadmap.md](../roadmap.md): was als Nächstes kommt
- [development.md](../development.md): Testen, Bauen, Aufbau des Projekts

Die Dokumente sind auf Englisch.

## Lizenz

MIT, außer Karbyn SMS: Diese App steht wegen libsignal unter der AGPL-3.0.

Karbyn OS steht in keiner Verbindung zu GrapheneOS, Signal, Session, Telegram, Proton oder dem Tor Project und wird von ihnen nicht unterstützt.
