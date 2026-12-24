# Phone file inbox (issue #27)

How to give a cloud assistant chosen files from the Jelly Star without attaching them one by one,
and without ever giving it the phone's storage. Two halves:

- **A. A sync app** uploads one dedicated phone folder to one private Drive folder.
- **B. TLP's "Send to inbox"** copies things you choose (voice memos, notes, photos, any file) into that
  phone folder, after showing you exactly what will go.

TLP never uploads anything itself and has no Google or assistant keys. "Copied to inbox" means the
file is in the folder on the phone; whether it reached Drive is up to the sync app, so check Drive.

## A. Phone → Drive with Autosync for Google Drive (MetaCtrl)

Checked December 2026: the app is "Autosync for Google Drive" by MetaCtrl
(Play ID `com.ttxapps.drivesync`, still updated). Free version: ads, **one folder pair**, uploads files
**up to 10 MB** (downloads unlimited); Pro lifts those. Voice memos are about 1 MB a minute, so the
free version covers memos up to roughly 10 minutes, photos and documents.

Note that the sync app itself asks for broad storage access to read its folder; that's the sync
app, not TLP, and not the assistant. Only the folder you pair is uploaded.

You do these steps on the phone yourself; nothing can be set up remotely.

1. **Make the folders.**
   - Phone: in Files, create `Documents/TLP Share`.
   - Drive (same Google account the assistant's Drive connector uses): create a folder `TLP Share`.
     Leave its sharing **private**; don't make a link.
2. **Install and sign in**: Autosync for Google Drive → sign in with that Google account → allow it.
3. **Create the folder pair** (the app's central idea: one phone folder paired with one Drive folder):
   - Local folder: `Documents/TLP Share` · Remote folder: `TLP Share`
   - **Sync method: Upload Only** — new and changed files go up; deleting on the phone never deletes
     in Drive; each file uploads once. (Avoid *Two-Way* and *Upload Mirror*, which carry deletions
     across, and *Upload Then Delete*, which removes the phone copy.)
4. **Test before automating**: put one harmless text file in `Documents/TLP Share`, press the app's
   sync button, then look for it in Drive → `TLP Share`. Then ask the assistant to find it.
   A file being in Drive and the assistant being able to read that file type are two different
   things: text, PDF and images are the safe bets; audio may only be listed, not listened to.
5. **Then turn on autosync**. In settings, keep it to Wi-Fi only (off on mobile data) and,
   if you like, only while charging or when the battery is fine.
6. **Jelly Star battery**: if uploads only happen when you open the app, set Autosync's battery use
   to *Unrestricted* (Settings → Apps → Autosync → Battery).

**Pause**: turn off the pair's **Sync enabled** switch. **Stop for good**: sign out / uninstall the
app, and remove its access at myaccount.google.com → Security → Third-party access.
**Remove uploaded copies**: delete them in Drive (and empty Drive's bin). With Upload Only,
deleting on the phone does not touch Drive. Don't put anything in `TLP Share` you wouldn't give the
assistant.

## B. TLP: Send to inbox

Where it is:
- **Voice Memos** → open a recording → **INBOX**.
- **Notes** → tap a note's date (just that note) or *earlier · send to inbox ›* (all notes) —
  sent as plain text.
- **Any app's share menu** (Gallery, Files, browser…) → **Send to inbox (TLP)**.
- **Settings** → *Send to inbox (for your assistant)* → **+ FILES** (Android's own picker; several
  at once) or **+ ALL NOTES**.

What it does:
- First time: **Choose inbox folder** — Android's folder picker; pick (or create) `Documents/TLP Share`.
  TLP keeps access to that one folder only, nothing else on the phone. **Change folder** and
  **Forget inbox folder** (gives the access back) are on the same screen. If access is lost, it says
  so and asks again.
- Shows every item about to go (name, type, size), marks anything **already sent** (same bytes,
  same folder) and anything **over 10 MB** (free Autosync won't upload it). ✕ removes an item.
- **Copy N to inbox →** asks once more, listing the files, then copies. Originals are never moved,
  changed or deleted; recordings and photos go byte-for-byte. A name that's taken gets " (2)".
  Copies stream (big files are fine); a failed or cancelled copy removes its half-written file.
- **Copied to inbox** history (names, sizes, times; kept on the phone only).
- **Share another way…**: Android's share sheet with the same items, if there's no sync app.

Not done, on purpose: no all-files permission, no scanning, no automatic exporting, no upload,
nothing from the home page's web content (no bridge change). Other apps can hand TLP only
`content://` items they chose to share, never file paths.

## Acceptance checks (to run on the Jelly Star)

- [ ] Text file → inbox → appears in Drive `TLP Share` → assistant finds it.
- [ ] A note, a voice memo and a photo each copied; originals still play/open in TLP and Gallery.
- [ ] Cancel mid-copy; forget the folder then send (asks for a folder); send the same memo twice
      (warned, then saved as "(2)"); flight mode (copy still works, upload waits).
- [ ] Delete a test file on the phone: it stays in Drive (Upload Only).
- [ ] Nothing outside `Documents/TLP Share` appears in Drive.

Unit tests: `InboxRulesTest` (names, collisions, history, duplicates, sizes).

## Notes go by themselves (20 Dec)
The notes screen has no inbox buttons any more. Whenever a note is saved or deleted, `Inbox.mirror`
rewrites one `notes.md` in the inbox folder from `Notes/notes.md`, so the synced copy always matches the
phone (titles and deletions included). No folder set → nothing happens.
