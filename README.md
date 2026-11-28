# (Open Source) Lingo Lessons

Free, open-source Duolingo-style language learning for English speakers, by [Open Apps Studio](https://github.com/Open-Apps-Studio). No ads, no paywalls, no accounts. **This Expo React Native app is the product.**

[Download on the App Store](https://apps.apple.com/app/id6781818623)

The Next.js app in the repo root is a cloned reference project — useful for UI inspiration and optional content preview/admin, but not the learner experience we're shipping.

## What it does

- **Learn path** — sections, units, and lesson nodes (locked/unlocked progression)
- **Lesson engine** — exercises with feedback, XP, completion flow (no hearts or energy gates — everything is free)
- **Practice tab** — mistake review and spaced repetition (SRS)
- **Profile** — streak, stats, per-course progress
- **8 courses** — Spanish, French, German, Italian, Portuguese, Japanese, Korean, Chinese (all for English speakers)

## How it's built

- **Expo SDK 56** + React Native, file-based routing in `app/`
- **Local-first** — progress lives on-device (zustand + AsyncStorage), per course. No accounts or backend in v1.
- **Bundled content packs** — compiled JSON + pre-generated TTS audio, not fetched at runtime

Content is authored in `../content/`, compiled by `../scripts/compile-content.ts`, and bundled into `src/content/packs/`. See `../AGENTS.md` for the full pipeline.

## Get started

From the repo root:

```bash
cd mobile && bun install && bunx expo start
```

Add `--web` to open in a browser.

### Android

The app uses a dev client, so build it once, then use `bun start` as usual:

```bash
bun run android                                  # local build (needs Android Studio / SDK)
eas build -p android --profile preview           # installable APK, no local SDK needed
eas build -p android --profile production        # .aab for Google Play
eas submit -p android --profile production       # uploads to the Play internal track as a draft
```

`eas submit` for Android needs a Google Play service-account key; see the [EAS Submit docs](https://docs.expo.dev/submit/android/). The app asks for no runtime permissions: microphone, background-audio and storage permissions are blocked in `app.json`.

Typecheck:

```bash
cd mobile && bunx tsc --noEmit
```

## Project layout

```
mobile/
  app/              # screens (Expo Router)
  src/
    components/     # UI + exercise types
    content/        # bundled packs (generated — don't edit by hand)
    lib/            # stores, types, audio helpers
  assets/audio/     # pre-generated TTS MP3s (generated — don't edit by hand)
```

## Docs

- `../AGENTS.md` — repo overview, content pipeline, commands
- `../docs/plan.md` — roadmap (M0–M4), legal boundary on Duolingo content
