# Roadmap

| Version | Goal | Needs |
|---|---|---|
| 0.2 | First OS build, tested on a Pixel | a Linux machine with 32 GiB of memory, a Pixel |
| 0.3 | Own signing keys, verified boot, updates over the air | 0.2, an update server |
| 0.4 | Shield as security centre, Firewall with timed access and blocking of new apps | done, tested in an emulator |
| 0.5 | Profiles: Standard, Private and Maximum, switched from the quick settings | 0.2 for the settings of GrapheneOS |
| 0.6 | Safe Share: shows and removes metadata before a file is shared. Encrypted notes with photos | done, tested in an emulator |
| 0.7 | Own Phone and SMS apps instead of the old ones of Android | done, tested in an emulator |
| | List of people and a test for the voice changer in Calls | done, tested in an emulator |
| | Karbyn Store: Signal, Session, Telegram, Proton Mail and Tor Browser from the first day, with updates | done, tested in an emulator |
| | Protection switched on from the first start | done, tested in an emulator |
| | Screens for group calls, safety number for contacts. Own camera, gallery, calendar and clock | nothing |
| 0.8 | Battery use, stability, translations checked by native speakers | 0.2, phones in daily use |
| 0.9 | Audit by an independent security company | everything above |
| 1.0 | Public release | the audit's findings fixed |

## Firewall, later

- Different rules for Wi-Fi and mobile data, and internet only while an app is open. Both need
  another mechanism than the INTERNET permission.
- A list of contacted servers and tracker blocking.
- Data limits per app.

## Already part of Android or GrapheneOS

These need a good place in the settings, not another app:

- Permissions only once, only while the app is open, taken away when unused
- Access to selected files and contacts only (Storage Scopes, Contact Scopes)
- History of camera, microphone and location use, and switches for camera and microphone
- Encrypted backups (Seedvault), a keyboard without internet access, a QR scanner in the camera

## Left out for now

- Password manager and 2FA codes. A mistake there costs all accounts of a user at once. Integrating
  an app that has been audited is safer than writing one.
- Video calls. They need far more bandwidth than the relay is made for.
- A gesture that both restarts the phone and calls for help. Five presses can do only one of them,
  and the user decides which.
