# Security

What Karbyn OS protects against, how, and where the protection ends. The foundation is GrapheneOS;
this document names what comes from there and what is added here.

## A locked phone in the wrong hands

| Attack | Protection | From |
|---|---|---|
| Reading the storage chip | Files encrypted with AES-256, keys derived from the password with help of the secure element | GrapheneOS |
| Guessing the password on the phone | The secure element allows 20 attempts in total, with growing delays | GrapheneOS |
| Connecting a computer | The USB port carries power only, always and not just while locked. Data lines are off, so a computer finds no device | GrapheneOS, stricter here |
| Attacking the running, locked phone | Restarts by itself after 4 hours (18 in GrapheneOS), which removes the keys from memory | GrapheneOS, stricter here |
| The same, without waiting | Shield restarts a locked phone at once when the SIM card is removed. On request also 30 seconds after a cable is plugged in | Karbyn OS |
| Trying passwords on the running phone | Shield restarts a locked phone after five wrong passwords since the last unlock | Karbyn OS |
| Being forced to hand the phone over | Emergency restart by pressing the power button five times, as a quick settings tile, also on the lock screen, and in Shield | Karbyn OS |
| Being forced to say the password | A duress password wipes the phone, including eSIMs | GrapheneOS |

After a restart and before the first unlock the phone holds only encrypted data. This was checked in
an emulator: even root sees nothing but encrypted file names until the password is entered.

### How the triggers work

All of them are on from the first start, except the one for cables: with it every night on a charger
would end in a restart, and no message comes in before the next unlock.

- The power button gesture is the one Android uses for the SOS emergency call. While Shield's switch
  is on, five presses restart the phone **instead of calling for help**. Emergency calls from the
  lock screen still work. Other apps cannot start the restart: it needs a permission of System UI.
- To hear about wrong passwords, Shield has to be a device administrator. It asks only for
  `watch-login`, which reports that an attempt failed and never what was typed. The app Setup, which
  is signed with the platform key, appoints it at the first start and then switches itself off.
- Shield does not run before the first unlock, so none of the triggers can cause a restart loop.
- All triggers work in the main user. Secondary users are protected by the automatic restart only.

### What Shield checks

Shield shows whether the system is unchanged and the bootloader locked, whether the security patches
are at most 45 days old, and whether password, encryption, developer options and USB debugging are
as they should be. All of this is what the system says about itself, and a system under foreign
control can lie. Proof needs a second phone with the Auditor app of GrapheneOS.

### The password decides

The limit of 20 attempts depends on the secure element. Against an attacker who can break that chip,
only the password itself counts. A random 6-digit PIN would fall, six or more randomly chosen words
would not. For people at risk: such a passphrase, no fingerprint, or fingerprint plus PIN.

## Stricter defaults

Changed in `patches/frameworks/base`, `vendor/karbyn/karbyn.mk` and the overlays. Every one of them
can be changed back in the Settings app.

| Setting | GrapheneOS | Karbyn OS |
|---|---|---|
| USB port | charging only when locked | charging only |
| Restart of a locked phone | 18 hours | 4 hours |
| Wi-Fi, Bluetooth and NFC when unused | stay on | off after 10, 5 and 5 minutes |
| Camera on the lock screen | allowed | not allowed |
| PIN digits | fixed places | random places |
| Sensors permission for new apps | granted | not granted |
| Reading the clipboard | allowed for every app | allowed per app |
| Memory tagging for all apps | off | on |
| JavaScript JIT in apps | on | off |
| Native debugging | allowed | not allowed |
| Location | on | off |

Memory tagging can make apps with memory bugs crash. It can be switched off for a single app.

## An unlocked phone in the wrong hands

Messages can have a password of its own. It encrypts the history of messages and calls, so the
unlocked phone and a copy of all its files are not enough to read it. The app locks three seconds
after it is left. Who the messages are from stays visible. Malware that controls the system can
still record the password when it is typed. Details: `messages-protocol.md`.

Notes cannot be used without a password. Texts, photos and dates are encrypted with a random AES-256
key. It is wrapped with the password (scrypt) and then with a key from the hardware keystore, so
copied files are useless even with the password. Without it only the number and size of the files
can be seen. The app locks like Messages. While a picture is chosen or taken in another app it stays
open for up to two minutes. A picture from the camera is stored unencrypted until it has been added,
which takes a moment. A picture from the gallery stays there too, and Notes says so.

Vault files always need their own password. The Calls app keeps no history; it stores only the relay
server and the voice setting.

## Apps that send data

Firewall lists every app with a switch for its internet access and the amount of data it sent in the
last 7 days. The switch takes away the INTERNET permission, which GrapheneOS enforces in the kernel.
A blocked app stays blocked after a restart of the phone and after its updates, and the VPN slot
stays free. The list and the page of an app in Settings show the same permission.

Access can also be given for 5, 15 or 60 minutes. The time is measured with a clock that cannot be
set, and a restart of the phone ends it early. "Block new apps" is on from the first start: every
newly installed app loses its internet at once, and a notification offers to allow it. Apps from
Karbyn Store keep theirs, because none of the few on offer works without a network.

What it does not stop:

- A blocked app can still ask another app to act for it, for example open a link in the browser.
- Apps with the same user ID are switched together.
- It is all or nothing: no rules for single servers, and no difference between Wi-Fi and mobile
  data.
- Parts of the system that GrapheneOS keeps online are not in the list. Other parts are hidden until
  "Show parts of the system" is chosen.
- Each user and work profile has its own list. Firewall shows the one it was opened in.
- "Block new apps" works only for the main user. In others only the installer of GrapheneOS asks.

Changing permissions of other apps is reserved for apps signed with the platform key. Firewall is
the only Karbyn app that has it. It has no internet access and nothing other apps can call.

## What shared files tell

Safe Share makes clean copies of photos, videos and PDF files and shows what was hidden in them. It
has no permissions and no internet access.

- JPEG, PNG and WebP: everything is dropped except the picture, its colours and its orientation. The
  picture is not compressed again. HEIC and AVIF become JPEG.
- Videos: only sound and pictures are copied. Location, dates and other tracks are left out.
- PDF: every page becomes a picture, so hidden text, comments and older versions are gone. The text
  can no longer be selected.
- Copies get neutral names. Other kinds of files, such as Word documents, are refused.

What stays: everything that can be seen and heard. Experts can also link pictures to one camera by
the noise of its sensor. Nobody is forced to use Safe Share, and sharing directly from another app
does not go through it.

## Normal calls and SMS

Phone and SMS replace the old apps of Android and exist because other people do not use Karbyn OS.
Nothing in them is encrypted: the network operator can listen, read and see who talks to whom. Both
say so on the screen, and SMS links to Karbyn SMS. They have no internet access. Links from other
apps can only fill in a number or a text, never call or send.

- MMS are announced but not opened. Decoding pictures from strangers is a common way in.
- The name shown for a caller comes from the address book only. Numbers can be faked by the caller.
- Emergency calls use the same call screen. The system finds it by name, which the overlays for
  `frameworks/base` and `Telecomm` set. When one of the names is wrong, 112 is still called, but
  without a screen and a button to hang up. **This has to be tested on every OS build.**

## Apps from other developers

Karbyn Store downloads a few apps from the servers of their developers and keeps them up to date. It
compares the signing certificate of every file with the one in its own list and refuses all others,
so a hacked server or GitHub account is not enough to spread a fake. The certificates were taken from
the files and compared with those published by the developers or by the AppVerifier project.

- At the first connection without a data limit it installs Signal, Session, Telegram, Proton Mail
  and Tor Browser. They are normal apps and can be removed. The servers of these projects and
  GitHub see the IP address of the phone, then and once a day when it looks for updates.
- It may install apps without asking, like the store of GrapheneOS. It has no way for other apps to
  ask for this, and the list is part of the app.
- A developer who changes the key has to be added to the list first. Until then there are no updates.
- Nobody checks what these apps do. Telegram encrypts only secret chats from phone to phone.
- F-Droid, Accrescent and the store of GrapheneOS, which offers Google Play in a sandbox, lead to
  all other apps.

## Browsers

The OS contains Vanadium from GrapheneOS, which is made to withstand attacks by websites. Tor
Browser hides who is visiting a website.

Tor Browser does not offer to open links from other apps, on purpose, and cannot be the default
browser. The network operator sees that Tor is used, but not for what.

## Attacks over the network

GrapheneOS hardens the kernel, memory allocator, app sandbox and browser. Of the Karbyn apps only
Calls and Store have internet access. Every entry into the apps that is not a screen opened from an icon, or a
file shared to the Vault, is guarded by a system or signature permission.

No system stops every unknown exploit. Fast updates matter most: `scripts/check-upstream.sh` has to
run at least daily once people depend on this system.

## What no phone can do

- The mobile network always knows where a phone with an active radio is.
- Messages are readable on the other person's phone, and on this one while the app is open.
- An unlocked phone taken from the hand is open, apart from apps with their own password. The
  emergency restart needs a second.
- "Cannot be opened by any tool" is not a promise anybody can make honestly. With a strong
  passphrase and a restarted phone, breaking in means breaking AES-256 or guessing the passphrase.

## Own reviews

Before each release the project looks for holes itself. This does not replace the audit below. The
review of 23 December 2026 covered everything that other apps, the network, a cable or a person with
the phone can reach, and the 629 parts that libsignal consists of. None of them had a known
vulnerability in the OSV database. Found and fixed:

| Hole | Who could use it |
|---|---|
| On normal Android without Karbyn Call, another app could take its name, read the names of the contacts in Karbyn SMS and provide calls with a key it knows | an app on the phone |
| The wait after wrong app passwords ended early when the clock was set forward | somebody with the unlocked phone |
| Declining a call told the caller's relay the IP address | a contact with a relay of their own |
| An app without internet access could add it in an update and was not treated as new | the developer of an app |
| Other apps could lay windows over password screens, Shield, Firewall and Store | an app on the phone |
| Some apps would have been copied to a new phone by a device transfer | somebody with the unlocked phone |
| Store trusted the size that a server announced, and updates could end a call | a hacked server |
| A missed call showed the name on the lock screen | anybody who sees the phone |

## Open points

- The OS has not been built yet, so the stricter defaults are checked only as patches and overlays
  that fit the sources, not on a phone.
- The SIM tripwire has not been tested, because the emulator cannot remove its SIM card.
- The app password of Messages is off until it is set. Nothing asks for it during setup yet.
- Phone and SMS have not been used on a real mobile network, and never with a real emergency number.
- The power button gesture was tested with an overlay for the emulator in place of the one in the OS
  build. The defaults of the first start were tested in the same way.
- Shield's check of the bootloader was only seen reporting a problem, because the emulator has no
  locked one.
- That a fingerprint unlock resets the count of wrong passwords has not been tested.
- The test APKs are signed with a throwaway key. Releases need keys on an offline machine or a
  hardware token.
- Firewall was tested on stock Android 16 with the INTERNET permission changed to the kind
  GrapheneOS uses. There `tools/preview.py` tells the kernel about every change. By its source code
  GrapheneOS does this itself, which needs to be confirmed in the OS build.
- Nobody outside the project has reviewed the code. Before people at risk rely on this system it
  needs an audit by an independent security company.
