# Lost Airs • private archive

Tap the clipped sheet, choose Add archive ZIPs and select both private packs. They can be imported separately in either order. Leave the ZIPs intact. Keep the app open until verification completes. The app copies the recordings, dates, pitch surveys and supplied MIDI files into private storage. Keep the source ZIPs or original export for reinstalls. Neither the APK nor Git contains this material. The existing games and short-memo sketches are under Games.

Each opening draws from all installed recordings, including speech, short clips and recordings without stable pitch. Summon changes the selection without autoplay. Use From start for the original or Pitch window for the analysed passage. Select a position on the contour to hear the corresponding audio. The plot shows pitch versus time within that window only. MIDI exports retain the supplied file bytes.

Recordings offers search, years, pitch categories, MIDI and favourites. Summon here respects those filters. Favourites use the stable recording ID in local page storage. They are separate from kept game sketches. Import favourites merges keeps from a lost-airs-review-v1 decisions JSON. Old skips never hide a recording.

The launcher package includes the reader. Private packs use the lost-airs-1 catalogue shared by both volumes. The native importer stages each volume, rejects unknown names, checks size limits and SHA-256 against its manifest and commits by rename. These checks catch corruption. Only import packs you trust. Audio is loaded on demand, one original at a time. During backup, preserve the ZIPs separately from the launcher's page storage.

Tests: node tools/check-air-library.cjs and node tools/check-airs.cjs. AirPacksTest exercises both parts, persistence, interrupted or corrupt files, path rejection and repeated imports. On a phone, verify the Android picker, playback after restart, Favourite and Save MIDI with networking disabled.
