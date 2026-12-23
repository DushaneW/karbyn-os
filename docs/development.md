# Development

## Try the apps in an emulator

`tools/preview.py` makes two emulated phones, Ala and Ola, that can write to and call each other. It
was written and used on Windows. This is Android 16 with the Karbyn apps built in, not Karbyn OS: the
hardening of GrapheneOS and the stricter settings are missing.

Needed are Windows or Linux on an Intel or AMD processor, Python 3.12, 16 GB of memory and 25 GB of
free disk space. A JDK 21 and the Android SDK are used if they are installed, see `JAVA_HOME` and
`ANDROID_HOME`, and otherwise downloaded into `build/tools`.

```
python tools/start.py
```

It gets what is missing, builds the apps when their sources have changed, makes or updates the
phones and opens them. The single steps are `tools/fetch_deps.py`, `tools/app_dev.py apk all` and
`tools/preview.py` with `setup`, `update` or `start`. Making or updating the phones takes a while.

The emulator has no mobile network, so the tool carries SMS between the phones and runs a relay for
calls that only this computer can reach. A normal phone call can be simulated in the window of the
emulator. Its microphone is off until it is switched on there.

## Test

```
python tools/app_dev.py test vault
python server/test_relay.py
```

The first command also takes `messages`, `calls`, `notes`, `safeshare` and `store`.

## Build the OS

**Nobody has done this yet.** The scripts were tested as far as that is possible without a complete
source tree. The first build will most likely stop with errors that have to be fixed.

Needs x86_64 Linux with 32 GiB of memory and 300 GiB of disk space, for example a rented server with
Debian 12 or Ubuntu 24.04. One command installs the tools, downloads the sources and builds:

```
bash scripts/server.sh
```

This makes a system for the emulator. For a phone, add the codename of a Pixel that
[GrapheneOS supports](https://grapheneos.org/faq#supported-devices), for example `tegu` for the
Pixel 9a:

```
bash scripts/server.sh tegu
bash scripts/release.sh ~/karbyn tegu
```

`release.sh` signs the build with keys of its own and packs the files that people can install.
Whoever has these keys can make updates that every phone accepts, so run it on a machine that nobody
else controls. On a rented server use it for test phones only.

The parts can also be run one by one: `scripts/sync.sh` downloads GrapheneOS and checks its
signature, `scripts/apply.sh` adds the Karbyn OS layer and `scripts/build.sh` builds.

`scripts/check-upstream.sh` exits with 1 when GrapheneOS has a newer stable release. To move to it,
put the release number in `upstream/release` and run `scripts/sync.sh` again.

`upstream/allowed_signers` was downloaded from grapheneos.org. Compare it with the keys GrapheneOS
publishes on its social media accounts before the first release build.

`budowanie-na-serwerze.md` describes the same on a rented server, step by step, in Polish.

### Karbyn SMS

The OS build uses the APK in `vendor/karbyn/apps/Messages/prebuilt`. Rebuild it after every change
to the sources:

```
python tools/fetch_deps.py
python tools/app_dev.py test messages
python tools/app_dev.py prebuilt messages
```

The AOSP build marks the AGPL as not allowed by default, so the first OS build may need an exception
for this app.

## Publish the apps

```
python tools/release.py
```

Writes the APKs and their checksums to `build/release`. Raise the number in `VERSION` before every
release. The APKs are signed with `build/debug.keystore`. Every update needs the same key, so keep a
copy of it in a safe place and never publish it.

## Layout

- `vendor/karbyn/apps`: the apps
- `vendor/karbyn/{common,icons,lock,people,ui}`: code and resources that the apps share
- `vendor/karbyn/overlay`, `vendor/karbyn/permissions`: settings of the system
- `patches`: changes to GrapheneOS repositories, one directory per project path
- `upstream`: the pinned GrapheneOS release and its signing keys
- `server`: the relay that calls go through
- `tools/app_dev.py`: tests the apps and builds their APKs without the OS sources
- `tools/start.py`: gets everything and opens the emulated phones
- `tools/preview.py`, `tools/pairing.py`: the emulated phones
- `tools/release.py`: the package of apps for other Android phones
- `scripts`: downloads, builds and signs the OS on Linux
- `tools/fetch_deps.py`: downloads the libraries of the Messages app
- `tools/karbyn_vault.py`: opens and creates vault files on a computer
- `tools/render_branding.py`: renders the logo and the boot animation, needs Pillow and NumPy
- `tools/icons.py`, `tools/render_icons.py`: the icon set and clock digits of the home screen
- `tools/render_wallpaper.py`: renders the wallpaper, needs Blender

## Before a public release

- GrapheneOS services are still in use, including connectivity checks, network location and the app
  repository. Run our own or get permission.
- Search the sources for remaining GrapheneOS names and links.
- Set up relay servers for calls, better several with different providers.
- Generate release keys and set up an update server, then replace the URL in the Updater overlay.
- Have native speakers check the translations.
