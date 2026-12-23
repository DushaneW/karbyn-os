<p align="center"><img src="docs/images/banner.gif" alt="Karbyn OS" width="720"></p>

<h3 align="center">A private phone OS, based on GrapheneOS</h3>

<p align="center">Encrypted SMS and calls, an emergency restart and a firewall for every app. On from the first start.</p>

<p align="center"><b>English</b> · <a href="docs/readme/README.pl.md">Polski</a> · <a href="docs/readme/README.de.md">Deutsch</a> · <a href="docs/readme/README.fr.md">Français</a> · <a href="docs/readme/README.es.md">Español</a> · <a href="docs/readme/README.uk.md">Українська</a></p>

<p align="center"><img src="docs/images/screens-en.webp" alt="What is in it"></p>

> [!WARNING]
> **This is a preview.** The apps work and can be tried in an Android emulator. The OS itself has not been built or started on a phone yet, and nobody outside the project has reviewed the code. Do not rely on it where it matters.

## Get it

| | | |
|---|---|---|
| **On your computer** | Two phones in windows, started with a double-click. Nothing happens to your own phone. | **[Guide](docs/install/README.md#1-on-a-computer)** |
| **On an Android phone** | Karbyn SMS, Karbyn Call, Notes, Vault, Safe Share and the home screen, on Android 13 or newer. | **[Download](../../releases/latest)** · [Guide](docs/install/README.md#2-single-apps-on-an-android-phone) |
| **The whole OS on a Pixel** | Not available yet: the OS has to be built and tested first. | [What to expect](docs/install/README.md#3-the-whole-os-on-a-pixel) |

Building the OS needs Linux, 32 GB of memory and about 240 GB of disk space. [The developer guide](docs/development.md#build-the-os) describes it.

## What is in it

| | |
|---|---|
| **Karbyn&nbsp;SMS** | End-to-end encrypted messages over normal SMS, with [libsignal](https://github.com/signalapp/libsignal). No account and no server. Two people pair by scanning each other's QR code. |
| **Karbyn&nbsp;Call** | Encrypted calls with a voice changer. The server in between passes on the sound and cannot listen. |
| **Shield** | Restarts the phone, which removes the encryption keys from memory: with a button, five presses of the power button, after 5 wrong passwords or when the SIM card is taken out. |
| **Firewall** | Takes the internet from any app, or gives it for 5, 15 or 60 minutes. New apps start without it. |
| **Karbyn&nbsp;Store** | Installs Signal, Session, Telegram, Proton Mail and Tor Browser on the first day and updates them daily. It checks the developer's signature and refuses everything else. F-Droid and Accrescent lead to more apps. |
| **Notes** | Encrypted notes with photos, behind their own password. |
| **Vault** | Encrypts files with a password. A small program opens them on a computer too. |
| **Safe&nbsp;Share** | Removes location, device and dates from photos, videos and PDF files before they are sent. |
| **Phone,&nbsp;SMS** | For everybody who does not have Karbyn OS. Both say clearly that nothing is encrypted. |
| **Home&nbsp;screen** | Clock, search, drag and drop, notification dots and six colors. |

Every app speaks 15 languages.

<p align="center"><img src="docs/images/chat.webp" alt="Karbyn SMS" width="560"><br><sub>Karbyn SMS on two phones. The network carries only unreadable text.</sub></p>

## On from the first start

Nothing has to be switched on, and the developer options stay off.

- The USB port only charges. A computer finds no device.
- A locked phone restarts after 4 hours, after 5 wrong passwords and when the SIM card is taken out.
- New apps get no internet, no sensors and no look at the clipboard until you allow it.
- The digits of the PIN pad change places.
- Wi-Fi, Bluetooth and NFC switch off when unused, and location is off.
- Memory tagging protects all apps on phones that support it.

The full list, compared with GrapheneOS: [docs/security.md](docs/security.md)

## What it cannot do

- The mobile network always knows where a phone with an active radio is.
- With encrypted SMS the operator still sees who writes to whom and when.
- No phone is impossible to break into. A long password and a restart leave an attacker the least to work with.
- Five presses of the power button replace the SOS call of Android. Emergency calls from the lock screen still work.

## Documentation

- [security.md](docs/security.md): protections, limits and open points
- [messages-protocol.md](docs/messages-protocol.md): how encrypted SMS work
- [calls.md](docs/calls.md): how calls work, and how to run a relay
- [vault-format.md](docs/vault-format.md): the format of Vault files
- [roadmap.md](docs/roadmap.md): what comes next
- [development.md](docs/development.md): testing, building, layout of the project

## License

MIT, except for Karbyn SMS, which is under the AGPL-3.0 because of libsignal.

Karbyn OS is not affiliated with or endorsed by GrapheneOS, Signal, Session, Telegram, Proton or the Tor Project.
