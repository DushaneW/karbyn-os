# Install

**English** · [Polski](README.pl.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Українська](README.uk.md)

[← Back to the overview](../../README.md)

There are three ways. The first two work today. The third needs a build of the OS, which does not exist yet.

| | | |
|---|---|---|
| **1. On a computer** | Two phones in windows. Nothing happens to your own phone. | works |
| **2. Single apps on an Android phone** | Karbyn SMS, Karbyn Call, Notes, Vault, Safe Share and the home screen on Android 13 or newer. | works |
| **3. The whole OS on a Pixel** | Replaces Android and erases the phone. | not available yet |

## 1. On a computer

You need Windows 10 or 11 on an Intel or AMD processor, 16 GB of memory and 25 GB of free disk space.

1. [Download the project as a ZIP file](../../../../archive/refs/heads/main.zip) and unpack it. Not into a cloud folder such as OneDrive.
2. Install Python if you do not have it. Open the Start menu, type `cmd`, press Enter and paste:

   ```
   winget install Python.Python.3.12
   ```
3. Double-click `start.cmd` in the unpacked folder. If Windows warns about an unknown file, choose *More info*, then *Run anyway*.
4. The window shows a link to the license of the Android tools. Type `yes` if you accept it.
5. Wait. The first start downloads about 2 GB and makes two phones. Later starts are much faster.
6. Two windows open: Ala and Ola. Leave the black window open, it carries the messages between them.

Things to try:

- Write from Ala to Ola in Karbyn SMS and call in Karbyn Call. The first start has already connected them. The microphone of the emulator is off until you switch it on in its menu.
- Take the internet from Tor Browser in Firewall and watch it lose its connection.
- Press and hold the button in Shield. The phone restarts.

On Linux run `sh start.sh`. This has not been tested yet. To remove everything, delete the folder.

## 2. Single apps on an Android phone

The phone keeps its Android. You need Android 13 or newer.

1. Open the [latest release](../../../../releases/latest) on the phone and tap the files you want.
2. Open the downloaded file. Android asks whether the browser may install apps: allow it, then go back.
3. For Karbyn SMS some phones block the SMS permission of apps from outside the Play Store. Open *Settings > Apps > Karbyn SMS*, tap the three dots and choose *Allow restricted settings*.
4. For the home screen press the home button and choose *Karbyn Home*.

| | |
|---|---|
| `Karbyn-SMS` | Pair by scanning. Both people need the app and an SMS tariff. |
| `Karbyn-Call` | Needs Karbyn-SMS and a [relay server](../calls.md#relay). |
| `Karbyn-Notes` | Works on its own. |
| `Karbyn-Vault` | Works on its own, also on Android 8 and newer. |
| `Karbyn-SafeShare` | Works on its own. Appears in the share menu. |
| `Karbyn-Home` | Works on its own. |

Shield, Firewall and Karbyn Store have to be part of the system and are not included. Under normal Android the protection of the system itself is missing too. The files are signed with a preview key. A later version may have to be installed from scratch, which erases the data of these apps.

To check a download, compare it with `SHA256SUMS.txt` from the same release:

```powershell
Get-FileHash Karbyn-SMS-0.7.0.apk
```

## 3. The whole OS on a Pixel

**There is no download yet.** The OS has never been built or started on a phone. This is what the installation will look like, so that you know what is ahead:

1. Take a Pixel that [GrapheneOS supports](https://grapheneos.org/faq#supported-devices). Other phones will not work. Phones sold by an operator often cannot be unlocked.
2. Back up everything. The phone is erased twice.
3. In Android, tap *Settings > About phone > Build number* seven times, then switch on *System > Developer options > OEM unlocking*.
4. Download the installation file and check its signature.
5. Connect the phone to the computer and unlock the bootloader: `fastboot flashing unlock`. Confirm on the phone.
6. Run the installation script from the file. It writes the system and the key that the phone checks it with.
7. Lock the bootloader again: `fastboot flashing lock`. Without this step anybody can replace the system.
8. After the first start everything in the list [On from the first start](../../README.md#on-from-the-first-start) is active. The developer options are off.

If you can use Linux and have 32 GB of memory and 300 GB of disk space, or rent such a server, you can build the OS with one command: see [Build the OS](../development.md#build-the-os). Such a build is signed with public test keys. Use it for testing only and do not lock the bootloader with it.

## If something does not work

- **The emulator says that no hypervisor is running.** Open *Turn Windows features on or off*, tick *Windows Hypervisor Platform* and restart. If that does not help, switch on virtualization in the BIOS.
- **The windows are slow.** Close other programs. The two phones need about 6 GB of memory.
- **`start.cmd` stopped in the middle.** Start it again. It continues with what is missing.
- **I closed one of the phones.** Double-click `start.cmd` again.
