# Project status and handover — 24 December 2026

Read this document first when resuming work in a new chat or with another coding assistant. It records the actual current branches and test evidence, not just the old default branch.

## Current line — read first (24 Dec 2026)

**Build on `claude/13-safe-line` only.** Since the lock screen picture feature (22 Dec), TLP froze on
opening ("stopped responding"), then would not open; David uninstalled it and **lost his notes and voice
memos** (they lived in the app's own folder).

**Cause of "won't open at all" found (24 Dec, from the TLP report):** `AirFiles` read `activity.filesDir`
in a field initialiser while `MainActivity` was being constructed (no Context yet) → NullPointerException
on every launch. Fixed in `5129bd7` (made lazy). Don't touch Context in constructors or field initialisers
of activities/their helpers; browser QA can't catch this, only the phone (or an instrumented test) can.

`claude/13-safe-line` = the 22 Dec build (`6bedc2b`, last one that worked on the phone) plus everything
since **except** the lock screen pictures and the WebView `pauseTimers` change:
- Lost Airs (both commits), wallet change-folder button, crash/freeze recorder, the "TLP report" icon;
- **automatic backups**: on leaving home, notes or voice memos, if anything changed, a ZIP goes to
  Downloads/TLP (survives uninstalling; newest 3 kept; Settings → restore).

`claude/12-gyre-raw-motion` and `chatgpt/air-archive-browser` / `chatgpt/complete-lost-airs` still contain
the lock screen code — **don't push to or build from them**: every push publishes to the one test link
and would put the freezing build back on David's phone. Branch new work from `claude/13-safe-line`.
If David's phone confirms the safe line works, the lock screen feature comes back only after the cause
of the freeze is found (via the TLP report icon).

## Current baseline

| Track | Branch / revision | Evidence |
| --- | --- | --- |
| Current working source (including the browser QA) | [chatgpt/air-archive-browser](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/tree/8e7f0f9d46913be6a30794e379aa9638e34a4861) · `8e7f0f9` | [Browser QA passed](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/actions/runs/51475395577) |
| Last tested Android launcher | [chatgpt/complete-lost-airs](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/tree/933fc623a3052e5f21fc719fa90cf655f9c57b0b) · `933fc62` | [Android build, unit tests and lint passed](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/actions/runs/51475327664) |
| Claude's latest Android baseline | [claude/12-gyre-raw-motion](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/tree/23149b0b4413a13aa75792558167001b78b635c6) · `23149b0` | [PR #21](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/pull/21) |
| Default branch before this handover | `a1744c6` | Older launcher foundation; not the current test build |

The browser QA branch is exactly one commit ahead of the complete-archive Android branch (browser workflow and QA tool only). The complete-archive branch descends from the latest Claude baseline above. Do not start new work from main without checking the stacked PRs. Do not merge or overwrite branches automatically. Coordinate Android and prototype changes; preserve the newer launcher, backup and prayer work.

The [latest test APK](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/releases/download/latest-test-build/the-longest-pipe.apk) was verified on the release page as branch `chatgpt/complete-lost-airs`, commit `933fc62`, published 24 Dec 2026 at 00:43 UTC. This URL is rolling: always check the [release notes](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/releases/tag/latest-test-build) before recommending an install. The linked Android run retains the exact APK artifact until its expiry. Physical-device testing remains outstanding.

## LOST AIRS — implemented, awaiting phone acceptance

The clipped music paper opens the private archive reader. It supports a full unfiltered random draw, a recording browser, year/search/pitch/MIDI/favourite filters, stable-ID favourites, pitch contours and details with supplied dates, original audio playback (including from the analysed passage), and saving supplied MIDI. Games and the existing short-memo sketches remain separately available. Nothing plays until explicitly requested.

See the [archive feature guide](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/blob/8e7f0f9d46913be6a30794e379aa9638e34a4861/docs/ideas/air-library.md). The private archive consists of two intact ZIPs imported through the Android document picker. The APK includes the reader code but intentionally excludes the owner's recordings, catalogue, pitch data and MIDI. Import either part first, or both at once. Keep both source ZIPs locally for future reinstall and backup.

The two private packs were independently checked against their shared manifest on 24 Dec: 778 unique audio files (390 + 388), 98 supplied MIDI files across 97 recordings. Every stored audio and MIDI file matched its manifest SHA-256, sizes matched for audio, no extra/duplicate ZIP names were present, and the catalogues matched byte-for-byte. This is an offline archive integrity check, not a claim of listening to all recordings or confirming pitch accuracy. Never upload the owner's original audio, metadata, MIDI or favourites into this public repository. Use fictitious or silent test fixtures in CI.

### Phone acceptance checklist

- Back up the existing app before installing. If Android rejects the update due to signing, do not uninstall or clear app data until a usable backup is confirmed.
- Download both original ZIPs without extracting; open the clipped music sheet and select Add archive ZIPs. Allow approximately 650 MB of free app storage **in addition to the downloaded ZIPs**.
- Confirm both parts are verified and the unfiltered archive counts 778. Restart the app, switch off networking and test original playback from the beginning and the pitch window, scrubbing, and opening multiple records.
- Favourite and un-favourite a recording, quit and reopen, check dates, search, MIDI export, no-pitch recordings and random summons. Favourites should persist and unpitched records should remain reachable.
- Verify the surrounding home, music switches, Gyre, wallet, prayer cross, capture and recovery routes on the Jelly Star; app installation and these native user journeys have not yet been verified on this device.

### Architecture / tests

- `prototype/first-metre/air-library.js` and `air-library.css`: reader UI and filtering.
- `android/app/src/main/java/com/longestpipe/tlp/airs/AirFiles.kt` and `AirPacks.kt`: native picker, staged verified import, private storage and MIDI export.
- `tools/check-air-library.cjs`: checks all 778 simulated random positions, filters and repeat behaviour. `tools/air-archive-browser.cjs`: browser QA with fictional metadata and silence.
- `android/app/src/test/java/com/longestpipe/tlp/airs/AirPacksTest.kt`: pack integrity, persistence and rejection cases.
- Build via the Gradle wrapper in `android/`: `./gradlew assembleDebug testDebugUnitTest lintDebug`.

## Design canon / outstanding work

The detailed design handover is [CLAUDE_HANDOFF.md at the current source revision](https://github.com/davidmcgregor1998-dotcom/The-Longest-Pipe-In-My-Hand/blob/8e7f0f9d46913be6a30794e379aa9638e34a4861/CLAUDE_HANDOFF.md). It covers the finite vertical object, tactile materials, cloth motion, two hair cuttings, landscape, wallet, note capture, music and Gyre, prayers and Love, and the eventual desktop Pipe Editor. Retain the paper's functional archive rather than reverting to a decorative sheet. Keep touch alternatives, normal Android essentials, private data and recovery accessible.

Next: phone acceptance above, then agree the next implementation task. Larger proposed work includes the editable desktop Pipe Editor, material library, and bounded local-first inspiration sync. These ideas are not claims that future features are implemented.

## Handover protocol

1. Start a new task by reading this status document, the pinned current source, open PRs and relevant feature docs; don't infer the latest from the default branch.
2. Work on the agreed development branch or a new branch from the confirmed baseline. Keep personal files out of Git and CI; do not silently change the visual design or other contribution tracks.
3. At every milestone update this status with the exact branch and commit, what changed, test outcomes, artifact/run links, remaining gaps and the next action. Update detailed feature docs when behaviour changes.
4. Keep real device acceptance separate from automated build success. If a build fails, write that down rather than replacing the last known-good test release.
5. Keep the shared status document discoverable from the repository's default README so a new conversation can resume without a long prior chat.
