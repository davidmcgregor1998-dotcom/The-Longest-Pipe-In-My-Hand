# The Longest Pipe (In My Hand)

> **Resuming development?** Read [PROJECT_STATUS.md](PROJECT_STATUS.md) first for the current working branch, latest tested Android build, open work and handover protocol. The default branch is not necessarily the latest launcher.

An Android home environment for the Unihertz Jelly Star. A handheld instrument, not a dashboard, wellness app, mascot or endless feed.

## First experiment

Open `prototype/index.html` in a browser (after cloning or downloading the repository). It is a local, dependency-free interaction sketch, not an installable Android launcher. No real permissions, app launches, files or AI connections are implemented in the sketch.

## Design canon

- A finite vertical pipe with rooms branching sideways from junctions. Return to the central junction instantly. A compact navigation rail makes long scrolling optional.
- Visible wiring: separate thin parallel rainbow strands, not rainbow gradients. Wires can eventually communicate actual events.
- Custom tartan is a structural material, not wallpaper. The included demo tartan is a temporary procedural stand-in.
- Diagnostic instruments, technical edge annotations, black and white, no shadows, 1px outlines. Reserve screen area for content. Ornament can be excessive; controls must remain simple and legible on a 3-inch screen.
- No creature required. The instrument can have presence without a face.
- Beautiful finite inspiration, creative capture and deliberately chosen social media access rather than streaks, feeds or punitive rituals.
- Somatic interactions are optional shortcuts; every function has a touch fallback. Never impede essential phone functions.
- Files and assistant integration must be consent-based. No private content, credentials, raw camera recordings or personal context in this public repository.

## Parallel work

- **ChatGPT:** visual language, interaction prototype and design review. Owns `prototype/`.
- **Claude:** Android shell, launcher behavior, device capability experiments and infrastructure contracts. Owns `android/` and `docs/technical/`. See GitHub issues.
- Work in separate branches after the initial scaffold. PRs into main; no edits to another contributor's area without coordination. Keep interfaces small and mockable.
- First milestone: default-home capable native app on Android 13 with a safe fallback, functional app launching, a finite pipe and working room navigation. No camera, assistant API or background service needed to reach this milestone.

## Proposed bridge contract (v0, subject to review)

The prototype calls an optional `window.TLPNative` bridge with one method `dispatch(jsonString)`. Envelope: `{"version":1,"type":"openApp|capture|openArchive|assistant|broadcast","payload":{}}`. Missing bridge means demo mode. Treat all payloads as untrusted; no arbitrary shell commands, URLs, intents or filesystem access. Native app launching must resolve installed apps explicitly. Android can expose a mock mode before implementing any live actions. If the team chooses a fully native Compose UI, keep these same conceptual action IDs and replace the bridge with a native dispatcher.

## Later work

Local-first curated file sync, voice/notes capture, optional AI companion, optional accelerometer and pose interactions, bounded media sessions. Test on actual Jelly Star hardware before claiming compatibility.

No license selected yet.
