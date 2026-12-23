# YAGA Game Booster + Voice Changer

Android APK for Vihan (Samsung A17 / SM-A176B), Roblox focus.
Package `com.yaga.gamebooster`, version 0.1.0, min API 26, target API 34, debug-signed.

Build: `bash build-apk-manual.sh` (uses ~/workspace/toolchain: JDK 17, Android SDK 34, kotlinc).
Output: `~/workspace/yaga-game-booster.apk`

## Features
- Live stats: RAM, storage, battery, display Hz, own rendering FPS.
- Boost: clears own cache, kills own background processes, GC; buttons for Roblox launch,
  Samsung Device Care, DND settings, Battery settings; pre-game checklist.
- FPS overlay (SYSTEM_ALERT_WINDOW): draggable, long-press to close.
  Display refresh-rate based estimate, labeled in-overlay.
- Voice changer: record (max 60s), effects Normal/Baby/Girl/Deep/Horror(echo)/Robot(ring-mod)/Chipmunk,
  playback, save WAV to Downloads/YAGA + share. Live mic-to-speaker mode with effect.
- Floating soundboard overlay: synthesized Horn/Drum/Bell/Laser/Boing/Clap/Laugh + recorded voice.

## Honest Android limits (also stated in-app)
- No normal app can inject changed voice into Roblox's mic (Samsung Sound Assistant is system-level).
  Live mode and soundboard are speaker-to-mic: sound plays on speaker, mic picks it up.
- No app can truly kill other apps or read Roblox's internal FPS; overlay FPS is a display estimate.
  Device Care button is provided for real background cleanup.

## v2 ideas
User will send more ideas (written via ChatGPT) — add then.

## v0.2.0 (2026-12-23)
- Gaali Bleep: prominent saved ON/OFF toggle (default ON). Simultaneous speech recognition
  while recording/live; multilingual profanity patterns (Hindi/Hinglish, Marathi, Punjabi,
  Bengali, Tamil, Telugu, Kannada, Malayalam, Gujarati, Urdu, English, Spanish, Portuguese,
  French, German, Italian, Russian, Arabic, Japanese, Korean, Chinese; native + Roman),
  fuzzy matching (squeezed repeats, contains, edit distance), custom user word list
  (any script, saved on-device), 21 recognizer language options, 1kHz beep replacement,
  manual-transcript fallback, live ~2.5s delayed bleep (beta) + push-to-bleep.
  Detection depends on phone recognizer language/accent support; not 100%.
- Themes inspired by user reference photos (mood only, photos not embedded):
  Golden Divine, Ghost Teal, Crimson Alien; saved preference; animated Arc Reactor
  with color lab (prototype merge).
- Prototype merge: network latency test (user-triggered only), game profiles
  (Roblox/BGMI/Free Fire/Minecraft/CODM/Genshin), gaming toolkit quick actions,
  battery temp/CPU cores in stats.
- Voice effects added: Radio, Alien, Bright + generic style presets
  (Deep Hero, Villain, Announcer, Anime Hero, Radio RJ, Old Man) — styles only,
  no real-person voice cloning.
- Security: permissions only RECORD_AUDIO, INTERNET (latency test), SYSTEM_ALERT_WINDOW
  (optional overlays), KILL_BACKGROUND_PROCESSES (own processes). No analytics/tracking/
  third-party SDKs, no accessibility, cleartext traffic disabled, services not exported,
  in-app privacy card. Voice never leaves the phone (on-device recognizer).

## v0.3.0 (2026-12-23)
- 👑 Admin Panel (owner control, in-app): PIN-protected (first-time setup, change PIN;
  PIN stored only as salted SHA-256 hash on-device, never plain text, never exported).
  Feature toggles (gaali beep default, live mode, soundboard, FPS overlay),
  per-effect voice enable/disable, custom bleep word manager (add/remove/export),
  recognizer language default, theme + Arc Reactor color defaults,
  local-only usage stats (recordings/beeps/boosts) with reset,
  app info (version, permission status, app storage), clear cache/recordings,
  settings export/import as JSON (Downloads/YAGA + share / file picker; PIN excluded).
  Open: main screen → 👑 ADMIN PANEL card → "Admin Panel Kholo" → set/enter PIN.
- User logo (green glass folder + chibi couple + mic + Y) as launcher icon:
  adaptive icon (mipmap-anydpi-v26, black background, safe-zone foreground) +
  legacy mipmap PNGs (mdpi–xxxhdpi) + in-app header/admin header image
  (res/drawable-nodpi/yaga_logo.png). Note: binary PNGs cannot go through the
  GitHub snapshot push (UTF-8 only), so icon PNGs live locally / in the APK.
- Security unchanged: permissions only RECORD_AUDIO, INTERNET (latency test),
  SYSTEM_ALERT_WINDOW (optional overlays), KILL_BACKGROUND_PROCESSES (own).
  No analytics/tracking/third-party SDKs, no accessibility, cleartext off,
  services/activities not exported (except launcher), voice stays on-device.

## v0.3.1 (2026-12-23)
- App icon: Purple Eye mic logo (adaptive launcher icon, legacy mipmaps, in-app header/Admin Panel logo).
- GUI: iPhone-style transparent liquid-glass design (glassmorphism translucent panels, glossy highlights, pill buttons) throughout main UI + Admin Panel.
- Mere Games (Add Game): add any installed game/app from searchable full launcher-app picker or by package name; saved in-app list; per-game FPS overlay / Soundboard / Gaali Bleep toggles applied on launch; remove option.
- Self-Check (Bug Detector): in-app diagnostics (mic/overlay permission, mic test, storage, saved games, admin toggles) with Hinglish report + auto cache-clean fix.
- Universal APK: single APK, no architecture splits, min API 26 (Android 8.0+) — installs on any Android 8+ phone (allow 'install unknown apps' for sideload). No new permissions (app picker uses <queries> launcher intent, not QUERY_ALL_PACKAGES).

## License
Open source under the MIT License — see [LICENSE](LICENSE). Source: https://github.com/vinaybusiness864-web/yaga-game-booster

## v0.4.0 (2026-12-23) — Production / Play Store prep
- Proper Gradle Android project: `settings.gradle`, root `build.gradle` (AGP 8.5.2,
  Kotlin 2.0.20), `app/build.gradle` (compileSdk/targetSdk 34, minSdk 26,
  versionCode 5, versionName 0.4.0), `gradle.properties`, ProGuard rules, `.gitignore`.
- Build with Gradle: `gradle :app:assembleRelease :app:bundleRelease`
  (needs JDK 17 + Android SDK 34; set `sdk.dir` in `local.properties`).
  Manual fallback: `bash build-apk-manual.sh` → `~/workspace/yaga-game-booster.apk`.
- Release signing: set env `YAGA_KEYSTORE`, `YAGA_KEYSTORE_PASS`, `YAGA_KEY_ALIAS`,
  `YAGA_KEY_PASS` to sign with your Play upload keystore. Without them, release is
  debug-signed (installable for testing, NOT accepted by Play Store).
  **Create and safely keep your own upload keystore — losing it blocks updates.**
- `PRIVACY_POLICY.md`: no data collection, no third-party sharing, permissions
  explained (English + Hinglish). Host this at a public URL for Play listing.
- `docs/PLAY_STORE.md`: listing draft (title, descriptions, category, Data Safety
  answers = no data collected/shared, assets checklist).
- All v0.3.1 features/GUI/logo/security unchanged.
