# Using The Longest Pipe on the Jelly Star

A short, practical guide for the current test build. Everything here is reversible.

## Install or update

1. **If the app is already installed, back up first:** Apps → **BACK UP TO DOWNLOADS**. The backup lands in `Downloads/TLP/` and survives uninstalling.
2. On the phone, open the test build link: `…/releases/download/latest-test-build/the-longest-pipe.apk`.
3. If Android says the app can't be installed over the old one, uninstall the old one and install again. (This stops once the signing secret `TLP_DEBUG_KEYSTORE_B64` is added in the repo settings.)
4. After reinstalling: Apps → **RESTORE FROM A BACKUP…** → pick the ZIP from `Downloads/TLP`.

## Make it your home screen

Settings → Apps → Default apps → **Home app** → The Longest Pipe.
To go back: Apps → scroll to Essentials → **CHOOSE HOME APP**.

## Daily use

- **Note** (pencil): keyboard ready; every save adds a dated entry; nothing is overwritten.
- **Voice** (mic): starts recording. Tap a recording to scrub, skip ±15 s, change speed, rename, trim (makes a copy), share or delete (30-day Recently Deleted).
- **Camera, Messages, Phone:** the phone's own apps.
- **Wallet:** pick a folder once (Apps → CHOOSE INSPIRATION FOLDER). It then shows one image, poem or PDF from it each hour; tap to open it in full.
- **Music room:** your music player (chosen once) or your recordings.
- **Assistant room:** opens the assistant app you choose (ChatGPT first in the list).
- **Broadcast:** "Are you ready to look?" → choose 10/20/30 → the terminal → START. You get one message when the time is up. Nothing is blocked.
- **Gyre Lite and the organ:** on the pipe below Apps. Silent until you press; they stop when you leave home or lock the phone.

## Side button and shortcuts

Jelly Star Settings → the programmable key / shortcut settings:
- **Single press → TLP Voice memo** (starts recording)
- **Double press → Camera**
- Long press: leave as the torch.

Also available: long-press the app icon for Voice memo or Note, and add the **TLP Note** tile to Quick Settings (pull the shade down → edit).

## Where your things are

On the phone (and on the PC over USB): `Android/media/com.longestpipe.tlp/`
- `Notes/notes.md`: all notes, one Markdown file
- `Recordings/*.m4a`: voice memos, named as you renamed them; `.deleted/` is Recently Deleted

Backups: `Downloads/TLP/TLP-backup-YYYYMMDD-HHMM.zip`

## If something's wrong

- **The landscape tilt feels off:** Apps → **TILT** (SHAPED / STEADY / RAW). **TILT READOUT ON HOME** shows the numbers in a corner; a screenshot of it helps.
- **The home screen looks broken:** Apps → HOME SCREEN INTERFACE → **CAPTURE HOME · PREVIOUS (v0.3)**.
- **It keeps crashing:** after three quick crashes it opens a plain safe screen with Apps and the essentials. **RELOAD INSTRUMENT** tries again.
- **Nothing works at all:** Settings → Apps → Default apps → Home app → pick the original launcher.
