# 🛠️ CHANGES.md — Bugs Fixed + Features Added

A chronological record of what was broken, what was fixed, and what was added across
each pass. For the current feature catalog, see **README.md**.

---

## 🐛 Current pass — Voice output fixes (JARVIS went mute)

- **Piper stub detected** (`PiperTtsEngine`) — the bundled `libpiper_jni.so` is a placeholder
  that writes a silent WAV. It is now detected at load time (marker `nativeSynthesize stub`)
  and disabled, and every generated WAV is amplitude-checked so a silent file is never
  played as if it were speech.
- **Android TTS locale validated** (`TextToSpeechHelper`) — the engine used to be forced to
  `Locale.UK` without checking the result; when en-GB data was missing the engine went mute.
  Language is now applied through a verified fallback chain (hi-IN → en-GB → en-US → en-IN →
  engine default) and only the first locale the engine actually supports is used.
- **On-device voices preferred** — network voices are heavily de-prioritised because an
  unreachable network voice plays nothing at all.
- **TTS init retries** — if the engine fails to bind on the first try it is re-created
  (3 attempts) instead of queueing speech forever.
- **`speak()` ERROR retry** — a rejected voice/locale combination now retries once with the
  engine's default voice.
- **ElevenLabs playback is verified** (`ElevenLabsTtsClient`) — a successful HTTP response no
  longer counts as "spoken": if `MediaPlayer` cannot start, the app falls back to the
  offline engines instead of silently going mute.
- **Voice diagnostics in Settings** — new **Voice Output** card with a **TEST VOICE** button
  and a live status line (ElevenLabs / Piper / Android TTS state, applied language, last
  error), so a mute report can be diagnosed in seconds.

---

## 🔄 Previous pass — Groq-only cloud brain

- Cloud command parsing now runs through Groq (`openai/gpt-oss-20b`) with a production
  model fallback and shared JSON command schema.
- Removed the Gemini client, build-time key, runtime fallback path, and Gemini-backed
  Cloudflare `/command` proxy.
- The Cloudflare Worker now calls Groq's OpenAI-compatible API and requires a
  `GROQ_API_KEY` secret.

---

## 🐛 Pass 1 — Core reliability

1. Offline brain existed but was never called — the service went straight to Gemini.
2. No-internet Gemini calls crashed the process — added offline-first routing + try/catch.
3. Real `isOnline()` check (INTERNET capability + VALIDATED network).
4. TTS language was set before the engine was ready — moved into `onInit` + queue.
5. UI was never bound to the service — `AssistantListener` wired end to end.
6. Notes lived in an in-memory map — replaced with `PersistentMemory` (SharedPreferences).
7. Hardcoded weather API key — moved to `BuildConfig` / CI secrets.

---

## 🔄 Pass 2 — Auto Learn + volume/music/alarm/timer

- Wired the previously dead `AutoLearnEngine` into `OfflineBrain`.
- Added offline commands for volume, media keys, alarms and timers.
- Whole-word matching for `mute`; added Hindi keywords.
- Speech recognizer locale now follows the device default.

---

## 🔄 Pass 3 — Vision + Phase 5 features

- **Vision:** CameraX + ML Kit OCR / objects / faces, processed on-device only.
- **App lock:** PIN hash + Accessibility overlay `LockScreenActivity`.
- **PC bridge:** TCP port 8765, same command pipeline as voice.
- **Web search / weather by voice / daily summary notification.**
- `processSpeech()` is shared by voice and the PC bridge.

---

## 🔄 Pass 4 — Crash fixes, on-device diagnostics, Settings + Stats screens

### Real crash found and fixed
`NetworkStatusManager.getSignalLabel()` called `WifiManager.getConnectionInfo()` without
`ACCESS_WIFI_STATE` — a `SecurityException` every few seconds on the HUD. Added the
permission plus a `try/catch` fallback label.

### On-device crash reporter (`diagnostics/CrashHandler.kt`, `JarvisApplication.kt`)
Global `UncaughtExceptionHandler` writes stack traces to a local file; `MainActivity`
shows a copyable dialog on the next launch (no adb/root required).

### Hindi word-order call/SMS (`OfflineBrain.kt`)
Natural order **“Ashu ko call karo”** matched incorrectly before; the Hindi-order regex
now runs first. Same fix for SMS. “wifi” also matches “wi-fi” / “wi fi”.

### TTS voice settings (`TextToSpeechHelper.kt`)
Re-reads `SettingsManager` pitch/rate before every utterance so “change voice” and
“speak faster” actually apply immediately.

### Settings + Usage Stats screens
Visual controls for voice, name and notes; a dashboard for streak, totals, top apps and
contacts. `recordInteraction()` is wired from the service.

---

## 🔄 Pass 5 — Build fix, HUD polish, text chat

### Kotlin compile fix (`settings/StatsActivity.kt`)
CI failed on `:app:compileDebugKotlin` with illegal string escapes (`\(` / `\)`) and
broken template tokens on the “Using Jarvis for N days” line. Replaced with proper
Kotlin string templates: `${stats.firstUsedDaysAgo}` and
`${if (stats.firstUsedDaysAgo != 1) "s" else ""}`.

### HUD chrome (`themes.xml`, `AndroidManifest.xml`, `HudOverlayView.kt`)
- Default `Theme.AppCompat.DayNight` showed a grey ActionBar that clashed with the cyan
  HUD. Added `Theme.Jarvis` (`Theme.AppCompat.NoActionBar`) with status/navigation bar
  and window background `#03080E`.
- Removed the four cyan corner brackets from `HudOverlayView.drawCornerBrackets()`.

### Text chat (`chat/ChatActivity.kt`, `activity_chat.xml`)
- **💬 CHAT** opens `ChatActivity`.
- Bubble UI + input + Send; same offline-first pipeline via
  `AssistantForegroundService.submitText()` → `handleUserSpeech()`.
- Replies are tagged `[OFFLINE]` when from `OfflineBrain`; TTS still speaks.

### Public release download (`.github/workflows/build.yml`)
On push to `main`, CI publishes the prerelease tag `latest` with `app-debug.apk`, so the
APK is downloadable without logging into GitHub Actions artifacts.

---

## 🔄 Pass 6 — Soft-voice STT + WhatsApp command fix

### Soft / quiet voice listening (`voice/SpeechToText.kt`)
Default recognizer settings cut off soft speakers too early and only kept a single
hypothesis. Tuned for dimmer speech:

- `EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS` = **2000** (wait longer before ending)
- `EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS` = **1000**
- `EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS` = **400** (still accept short quiet commands)
- `EXTRA_MAX_RESULTS` = **5**, pick the **longest** non-blank transcript
- Extra wake variant: `jarviz`

Hardware mic gain still cannot be raised from app code — keep the phone close and prefer
`hi-IN` / `en-IN` in system speech settings for best results.

### WhatsApp message phrases (`brain/OfflineBrain.kt`, `executor/CommandExecutor.kt`)
A phrase like **“WhatsApp pe XploitNinja ko sms kro hlo”** matched the plain SMS path
with a null body → `"Missing recipient or message."`

Fixed with flexible offline patterns (no forced `ki` / `saying`):

- `whatsapp pe NAME ko sms/message kro MESSAGE`
- `NAME ko whatsapp pe sms kro MESSAGE`
- English: `whatsapp NAME saying …`, `message NAME on whatsapp saying …`

`CommandExecutor.whatsappMessage()` opens WhatsApp / `wa.me` with the text pre-filled.
**Silent auto-send is intentionally impossible** on consumer WhatsApp; the user taps Send
once. 10-digit numbers default to India (`91…`) for `wa.me`.

---

## 🔄 Pass 7 — No self-wake + quieter wake engine

JARVIS would sometimes wake itself while talking (its own reply contains “Jarvis”/“sir”),
and the wake engine could re-arm before cloud TTS had even started.

- **Wake ignored while speaking** — `onWake` now checks `TextToSpeechHelper.isSpeaking()`
  and drops detections that arrive during a reply or proactive alert.
- **Re-arm only after TTS goes quiet** — `resumeWakeSoon()` now polls TTS state
  (`QUIET_POLL_MS`, bounded to ~12 s) instead of arming on a fixed delay.
- **ElevenLabs request window counts as speaking** — an in-flight cloud request is
  reported as “playing” so the wake engine can't arm between request and playback.
- **“Yes sir” ack must finish first** — the STT window opens only after the ack has
  finished, even when cloud voice latency delays playback past the old 1.6 s delay.
- **No stale re-arm races** — pending wake re-arms are cancelled on explicit
  Listen/wake taps, and the wake engine is stopped while a reply is spoken.
- **Stricter detection** — OpenWakeWord threshold raised to **0.45** with its own score
  gate + **2.5 s** debounce; Porcupine sensitivity lowered to **0.40**.
  `OpenWakeWordEngine.isRunning()` / `PiperTtsEngine.isSpeaking()` /
  `ElevenLabsTtsClient.isPlaying()` expose engine state for these checks.

---

## 🎨 Pass 8 — Siri-style UI polish

The HUD was still very “Iron Man telemetry”: monospace everywhere, a mechanical arc
reactor, dense module tiles and a flat dark background. Reworked into a calm, Siri-like
assistant surface while keeping every action reachable.

- **New home screen** (`JarvisHudScreen`): big greeting, living gradient **orb** that
  breathes when idle, pulses with ripples + a reactive waveform ring while
  listening/speaking, and orbits thinking dots while processing.
- **Ambient aurora background** — soft drifting colour blobs behind the UI, tinted by
  state (blue/violet idle, cyan listening, violet/pink thinking, mint speaking).
- **Frosted glass language** — pill status chip, suggestion capsules, and a rounded
  “Ask JARVIS” bar with a gradient mic button and mini equaliser.
- **Typography** — system sans-serif with light/medium weights instead of monospace;
  greeting and response text centered.
- **Shared theme** (`JarvisTheme.kt`) updated for Stats/Security/Briefing/Clock/Core/
  Vault screens: 24 dp frosted cards with a top specular edge, pill buttons, white 12 %
  hairline borders, softer palette (`#05060B` backdrop).
- **Window chrome** (`themes.xml`) matches the new near-black backdrop and cyan accent.

---

## 🧭 Pass 9 — One palette across every page + tighter headers

The home HUD was already Siri-style, but Chat, Security, Stats, Briefing, Clock, System
Core, Vault, Settings, Feedback and Vision still used the old cyan/monospace HUD styling,
and their headers sat lower/differently from the home header.

- **Shared screen chrome** (`JarvisScaffold.kt`): `JarvisScreenBackground`,
  `JarvisScreenHeader` and `JarvisStatusPill` now give every page the same `#05060B`
  gradient + soft cyan/violet aurora, glass back button, sans-serif title and compact
  14–16 dp header spacing as the home screen.
- **All secondary screens** (Security, Stats, Briefing, Clock, System Core, Password
  Vault) switched from monospace to the system sans-serif and now use the shared
  header/background; content starts right under the header.
- **Chat** rebuilt in the same language: glass back button, “Chat” title with
  “J.A.R.V.I.S · standing by”, rounded glass input pill, gradient Send button, gradient
  user bubbles and frosted JARVIS bubbles. Fixed auto-scroll so a short conversation
  stays at the top instead of being pushed to the bottom.
- **Settings / Feedback** palette and typefaces updated (`#38D6FF` accent, `#F2FBFF`
  text, white-glass cards; corner-frame overlay removed).
- **Vision** recolored to the new palette with a glass mode-chip row and a visible scan
  frame / shutter ring.
- **XML palette** (`colors.xml`, glass/bubble/chip drawables) and avatar icons refreshed
  to the home colors.

---

## 🎙️ Pass 10 — Siri-style wake word activation

“Hey Jarvis” previously only drew a thin coloured frame around the screen while the app
was open; the wake interaction still felt like the old HUD.

- **Floating Siri orb** (`SiriWakeOverlay.kt`) — saying “Hey Jarvis” outside the app now
  shows a full-screen dim/blurred backdrop with the same animated gradient orb as the
  home screen, a “Listening… / Thinking… / Speaking…” caption and a reactive waveform
  ring. It is non-interactive, so the app underneath keeps focus.
- **Stays for the whole turn** — the orb remains visible while the command is processed
  and the reply is spoken, then fades out once TTS is quiet.
- **No duplicate orb in-app** — when JARVIS is already in the foreground the home orb
  animates instead (`MainActivity` tells the overlay the app is visible).
- **Siri-style confirmation** — wake-word detection plays a short soft chime and opens
  the mic in ~0.26 s instead of speaking “Yes sir”; explicit taps keep the spoken
  acknowledgement.
- **Overlay permission helper** — Settings → Wake Word has a “Siri Wake Overlay” button
  that opens “Display over other apps” and refreshes its state on return.
- Removed the old `ActivationEdgeOverlay` edge-glow implementation.

---

## 🧭 Pass 11 — Siri UI 2.0 (design pass)

Applied a UI/UX review to the assistant surface while keeping the JARVIS palette and the
Siri orb identity.

- **Calm home, everything one tap away** — the nine-chip scrolling strip became a 4-item
  quick row (Chat, Briefing, Vision, More) plus a bottom **Modules** sheet that exposes
  System, Security, Stats, Clock, Vault, Calls and Settings, dismissed with Back.
- **48 dp touch targets** — icon buttons, module tiles, chips, the ask bar and the back
  button now meet Android's minimum; press feedback is a 120 ms scale, not a layout shift.
- **Readable secondary text** — status metadata, subtitles, placeholders and footers
  raised from 9–42 % white to ~50–66 % so dark-surface contrast checks pass.
- **Reduced-motion support** — `rememberLoopingFloat` and
  `ValueAnimator.areAnimatorsEnabled()` make the aurora, orb, waveform, status dot and
  floating wake overlay render a static frame when “Remove animations” is on; the wake
  overlay also stops its 60 fps invalidation loop in that mode.
- **Accessibility labels** — the orb and settings/back/close controls expose roles and
  content descriptions; icon tiles keep their visible text labels.
- **Adaptive spacing** — the home orb scales with available height and hides the
  weather/location line on short screens so compact devices don't clip.
- **Shared UI kit** (`JarvisUiKit.kt`) — `JarvisIconButton`, `JarvisQuickAction`,
  `rememberReducedMotion` and `rememberLoopingFloat` centralise the new patterns.

---

## 🎭 Pass 12 — Switchable launcher icons (20-icon pack)

Users can now pick the app's launcher icon from **Settings → APP ICON**.

- **`AppIconManager.kt`** (`util/`) — icon list (original + 20), `current()` and
  `apply()`. `apply()` enables the chosen alias first, then disables the others, using
  `DONT_KILL_APP`, so the app never vanishes from the launcher.
- **`AndroidManifest.xml`** — the `LAUNCHER` intent-filter moved off `MainActivity` onto
  21 `<activity-alias>` entries (`IconAliasDefault` enabled, `IconAlias01`–`20` disabled).
  `MainActivity` stays `exported` with `singleTask`.
- **`SettingsActivity.kt`** — new **APP ICON** row opens a glass-style dialog with a
  4-column icon grid; the active icon is outlined in cyan.
- **Resources** — two icon sheets were sliced into 20 icons: `ic_pack_fg_XX.png`
  (432 px adaptive foreground) and `ic_pack_prev_XX.png` (picker preview) in
  `drawable-nodpi`, plus `mipmap-anydpi-v26/ic_pack_XX.xml` adaptive icons on the
  `ic_launcher_background` colour.
- Known behaviour: launchers may take a few seconds to refresh, and some remove the
  home-screen shortcut when the icon changes.

---

## 🎙️ Pass 13 — Wake word reliability + separate icon picker window

### Wake word
- **Foreground service could die silently on Android 14.** `startForeground()` for a
  microphone-type service throws `SecurityException` when `RECORD_AUDIO` is not granted, and
  `MainActivity` started the service even after the permission was denied. Now the service
  starts only with the mic granted, uses an explicit `FOREGROUND_SERVICE_TYPE_MICROPHONE`
  (API 30+), and stops cleanly instead of crashing if it still can't start.
- **Notification permission** (`POST_NOTIFICATIONS`) is now requested at startup on Android 13+.
- **Detection threshold was too strict.** The fixed 0.45 gate rejected many real
  “Hey Jarvis” utterances. The default is now **0.30** and is user-tunable (High 0.20 /
  Medium 0.30 / Low 0.45) from Settings → Wake Word; the engine re-arms immediately.
- **`OpenWakeWordEngine` now catches `Throwable`** — a missing native lib /
  `UnsatisfiedLinkError` is an `Error`, not an `Exception`, and used to take the service down.
  The failure reason is exposed as `lastError`.
- **Visible wake status** — the service writes ARMED / failed / permission-missing reasons to
  `SettingsManager.getWakeStatus()`, shown in Settings → Wake Word, plus a
  **RESTART WAKE WORD** button and a battery-optimisation shortcut
  (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`).

### App icon picker
- The picker is now its own screen, `settings/IconPickerActivity.kt` (manifest entry
  `.settings.IconPickerActivity`), instead of a dialog: current-icon card, Original / Neon pack /
  Wordmark pack sections, icon names, active icon outlined in cyan.

---

## 🎯 Pass 14 — Wake calibration, screen-off mic release, last-wake score

Reported: mic stays on in the background, Jarvis activates without the wake word, and the real
wake word sometimes doesn't activate. A single fixed threshold can't fit every voice/mic, so:

- **`WakeCalibrator` + `WakeCalibrationActivity`** — Settings → Wake Word → CALIBRATE: step 1
  measures noise/normal talk, step 2 measures “Hey Jarvis”; the threshold is saved between the two
  (or the screen explains the model can't separate them). The service wake engine is paused via
  `ACTION_WAKE_PAUSE` / `ACTION_WAKE_RESUME` while the screen is open.
- **Wake only when screen on** (`SettingsManager.getWakeScreenOnly`) — the service listens for
  `SCREEN_OFF` / `SCREEN_ON` and releases / re-arms the mic; `startWakeWordListening` also refuses
  to arm while the screen is off if the option is on.
- **Last-wake score** — `OpenWakeWordEngine.lastFiredScore` is stored with a timestamp and shown
  under the status line, so a false wake shows its score and time.
- Sensitivity label shows `CUSTOM 0.xx` after calibration.

---

## 🇮🇳 Pass 15 — Hindi/Hinglish command parsing, fuzzy contacts & STT reliability

- **Devanagari transliteration & verb-final Hindi order** (`IndicTransliterator`, `SpeechNormalizer`, `OfflineBrain`) — transliterates Devanagari transcripts and reorders verb-final Hindi phrases so commands like **“call pita ji”**, **“whatsapp kholo”**, and **“gaana chalao”** parse cleanly offline. Fixed unsafe substring ranges after speech normalization.
- **Fuzzy contact resolution (`util/ContactResolver.kt`)** — resolves contacts with honourific/relation aliases (e.g., “pita ji”, “mummy”) and spoken numbers.
- **Graceful phone permission handling (`CommandExecutor`, `MainActivity`, `SettingsActivity`)** — checks `CALL_PHONE`, `READ_CONTACTS`, and `SEND_SMS` at runtime and falls back to the dialer or SMS composer instead of throwing. Phone permissions are requested at startup and exposed in Settings.
- **Explicit, idempotent flashlight** — separate on/off handling instead of blind toggling.
- **Cleaner cloud fallback (`GeminiClient`)** — skips cloud parsing when no Gemini key is configured and suppresses raw API error replies.
- **Bilingual STT reliability (`SpeechToText.kt`, `AssistantForegroundService.kt`)** — uses the Settings language preference, automatically retries recognition in the alternate locale (`en-IN` / `hi-IN`), enables Android 14+ on-device language switching, and adds an optional **STT Wake Fallback** toggle in Settings.

---

## 🚀 Pass 16 — Reliable app launches via Accessibility & Hinglish polish

- **Accessibility-backed app launch (`JarvisAccessibilityService`, `CommandExecutor`)** — routes app launches through the system-bound Accessibility Service so Android 10+ background-activity restrictions no longer silently swallow them (fixing Jarvis saying “Opening X” without opening anything). Provides honest guidance when overlay, accessibility, or permissions are missing, and marks the app-lock session unlocked before launch to prevent a PIN race.
- **Smarter app label matching** — strips trailing “app” / “application” tokens when matching installed apps.
- **Settings shortcut** — added **ACCESSIBILITY SERVICE (RELIABLE APP LAUNCH)** in Settings.
- **Language-aware Android TTS (`TextToSpeechHelper`)** — selects a Hindi voice when Hindi/Hinglish is configured.
- **Expanded Hinglish synonyms** — added Hindi/Hinglish synonyms for date, time, battery, flashlight, Wi-Fi, Bluetooth, contacts, photos, and help; fixed bare “date” queries and added Hinglish examples to built-in help.

---

## 🔐 Pass 17 — Extra Features screen, ringing-validity call check & TTS queuing guard

- **Dedicated Extra Features screen (`settings/ExtraFeaturesActivity.kt`)** — moved Voice Authentication, Jarvis App Lock (PIN/password/pattern), and the system Lock Screen shortcut out of `SettingsActivity` into a dedicated **EXTRA FEATURES** screen so main Settings stays focused on voice, wake, and language controls.
- **Live ringing validity check (`AssistantForegroundService`, `TextToSpeechHelper`)** — `announceIncomingCall()` now re-checks `isStillRinging()` both before committing and right at TTS playback time (via `speak(text, isStillValid)`), dropping stale call announcements if the call was already answered or ended while TTS was cold-initializing. Also retries briefly when a listen-cycle is active instead of dropping immediately.
- **Preserved ElevenLabs voice preference** — kept user ElevenLabs voice settings intact across TTS updates.

---

## 📎 Pass 18 — Voice file sharing, multi-app call announcements & Hinglish WhatsApp fix

- **Voice file sharing (`OfflineBrain`, `CommandExecutor`, `FileFinder`, `res/xml/file_paths.xml`)** — added `share_file` command (e.g. *“whatsapp pe Ashu ko file send karo report.pdf”*, *“Ashu ko ye apk bhejo Jarvis.apk”*, *“share photo.jpg on WhatsApp”*). Uses `FileProvider` `content://` URIs and expanded `FileFinder` extensions (`pdf`, `apk`, `zip`, `rar`, `7z`, `doc/docx`, `xls/xlsx`, `ppt/pptx`, images, media, code) to open WhatsApp, WhatsApp Business, Telegram, or the system share sheet with the file attached.
- **Multi-app incoming call announcements (`JarvisNotificationListener`, `SettingsManager`)** — expanded call announcements beyond phone & WhatsApp to **WhatsApp Business**, **Telegram / Telegram X**, **Instagram**, and **Snapchat** (voice and video), with `announce_app_calls`, `announce_voice_calls`, and `announce_video_calls` toggles.
- **Hinglish WhatsApp particle fix** — ensured commands like *“Whatsapp pe Ashu ko sms kro …”* never treat **“pe”** as the contact name.
- **Lower false-wake default** — `stt_continuous_wake` now defaults to **OFF**.

---

## 🎙️ Pass 19 — Male-only ElevenLabs & Android TTS + Settings voice selector

- **Strict male voice enforcement (`ElevenLabsTtsClient`, `TextToSpeechHelper`)** — JARVIS now strictly uses male voices across cloud and offline TTS. `ElevenLabsTtsClient` blocks known female voice IDs, includes 8 curated male presets (**Daniel**, **Eldrin**, **George**, **Brian**, **Adam**, **Chris**, **Antoni**, **Josh**), and filters `/v1/voices` account voices to male entries only. `TextToSpeechHelper` scores and selects male English and Hindi system voices while rejecting female voice tokens.
- **Settings → ElevenLabs Male Voice (`SettingsActivity`)** — added cloud voice toggle, built-in & account male voice picker, **Load My ElevenLabs Male Voices**, and **Test Male Voice**; removed the old male/female voice-type toggle.

---

## 🎨 Pass 20 — 51 launcher icons (HUD, Sigil & Guardian packs)

- **30 new adaptive launcher icons (`AppIconManager`, `IconPickerActivity`, `AndroidManifest.xml`)** — expanded the switchable icon collection from 21 to **51** launcher icons by adding three 10-icon packs:
  - **HUD Pack** (`21–30`): Atom Orbit, Neural Split, Iron Helmet, Cyber Cube, Sound Sphere, Shield Grid, Cyber Eye, World Link, Radar Core, Robo Pal.
  - **Sigil Pack** (`31–40`): Liquid Vortex, Chrome Ring, Circuit Profile, Comet Blade, Holo Pedestal, Crystal Prism, Saturn Orbit, Phantom Hood, Fingerprint ID, Royal Crest.
  - **Guardian Pack** (`41–50`): Cyber Muse, Swift Comet, Globe Array, Robo Assist, Night Hood, Voice Pulse, Lockshield, Mind Circuit, Ringed World, Winged Crown.
- Updated `IconPickerActivity` and `SettingsActivity` (“Pick any of 51 launcher icons”).

---

## 🚀 Pass 21 — Background launch fix, real playback & post-close wake recovery

- **New `SafeLauncher` (`util/SafeLauncher.kt`)** — every user-facing launch (apps, web search, YouTube, photos, mail, dialer, settings panels, share sheet, clock, vision) now goes through one helper that prefers the system-bound `AccessibilityService`, treats the "Display over other apps" grant as a second exemption, and otherwise posts a **tap-to-open notification** so a blocked background launch is never silent.
- **First-launch permission nudge (`MainActivity`)** — if neither overlay nor accessibility is enabled, JARVIS explains why background app opening can fail and offers a direct shortcut to the overlay permission screen (re-prompted at most every two days).
- **Calls use `TelecomManager.placeCall()`** — real calls are placed through the system instead of starting the dialer Activity from the background, with `ACTION_CALL` and `ACTION_DIAL` fallbacks.
- **Playback actually plays** — `playMedia` resolves the first matching YouTube video ID and opens it directly (app URI or watch link) before falling back to a search UI; Spotify / YouTube Music paths still deep-link into search with an honest "tap the song" note.
- **Photo search shows the photo** — matching MediaStore images are opened in the viewer, and a miss opens Google Photos search rather than only listing filenames.
- **Wake command recovery (`AssistantForegroundService`, `SpeechToText`)** — recognizer errors are now classified: busy/audio/network errors retry quickly (mic still being released after the app closed), while no-match/timeout triggers one spoken “I'm listening, sir.” reprompt and a second command window instead of dropping the activation.
- **Voice authentication no longer eats commands** — a failed/unavailable verification sample no longer discards the request, and a successful check is remembered for 30 minutes.
- **Offline command execution moved off the main thread** so network lookups (YouTube resolution, contacts, etc.) cannot jank or ANR the service.
- Added `CHANGES.md` documentation for this pass.

---

## 🎙️ Pass 22 — False-wake fixes, installable updates & live diagnostics

- **Stricter STT wake matching (`SpeechToText`)** — greeting phrases (“hey/ok/hello + Jarvis”) still wake JARVIS, but a bare “Jarvis” only counts at the *start* of an utterance. Mid-sentence mentions (TV, videos, conversation about JARVIS) no longer open the command mic.
- **Better default wake sensitivity** — the untouched default threshold moved from `0.30` to `0.40` (fewer false wakes); existing untouched settings are migrated once. Settings now cycles HIGH `0.20` → MEDIUM `0.30` → BALANCED `0.40` → LOW `0.50`, and the calibration reset uses `0.40`.
- **Post-TTS echo grace (`AssistantForegroundService`)** — after a reply finishes, the wake engine waits an extra ~900 ms before re-arming so speaker tail/room echo cannot be heard as “Hey Jarvis”.
- **Live command diagnostics (Settings → Wake Word)** — a “Last command” line now shows exactly what JARVIS heard and how it replied, making it possible to tell whether a missed command was a wake, STT, or execution problem.
- **Installable updates (`app/build.gradle.kts`, `keystore/jarvis-update.jks`)** — debug and release builds now use one committed update key instead of a random per-CI debug key, so new APKs install over the previous build. CI `versionCode` follows the workflow run number so Android always sees an upgrade.
  - One-time step: uninstall the old APK once (it was signed with a different ephemeral key), then install this build; all future builds update in place without losing data.

---

## 🌐 Pass 23 — Hindi/Hinglish cloud command routing

- **Cloud actions now run before chat (`AssistantForegroundService.processSpeech`)** — previously the Groq conversational reply ran first, so an unmatched Hindi/Hinglish request got a spoken answer but never executed. The Gemini command parser is now asked first; when it returns a device action it executes immediately, and Groq is used only for conversation (run in parallel so chat latency stays low).
- **Stronger Hinglish prompt (`GeminiClient`)** — added a Hindi/Hinglish verb dictionary (`kholo`, `band karo`, `bajao`, `call karo`, `lagao`, `badhao`, `kam karo`, `padho`, …) and concrete examples for verb-final Hindi word order (`"pita ji ko call karo"`, `"whatsapp kholo"`, `"5 minute ka timer laga do"`, `"youtube pe believer bajao"`), plus instructions to keep spoken contact names and never refuse a device action with a plain reply.
- **Normalised cloud hint** — the raw transcript is sent together with a `SpeechNormalizer` English hint when they differ, so Hindi STT output maps reliably onto device actions.
- **Modern model fallback (`GeminiClient`)** — tries `gemini-2.5-flash` → `gemini-2.0-flash` → `gemini-1.5-flash`, caches the first working model, and requests JSON output with low temperature; only missing-model (404) errors retry, so auth/rate-limit errors fail fast without leaking raw API errors.
- **Safer action parsing** — action names are normalised (`open app` / `open-app` → `open_app`) before dispatch.

---

## 📝 Documentation catch-up — previously undocumented features

README and the website were updated to catch up with features that had landed in code
but were not documented anywhere:

- **Telegram messaging** — same pre-filled-chat pattern as WhatsApp (`telegram_message`
  action, Hindi + English word order supported).
- **Voice authentication** — optional on-device voiceprint enrollment/check (Settings
  screen), gating command execution once per app session rather than per command.
- **Home screen widget** — one-tap listening trigger without opening the app.
- **Lock-screen quick action** — a “🎙 Listen” button on the persistent notification,
  tappable without unlocking the device.
- **Feedback screen** — sends star rating + message straight to the developer's
  `jarvis-site` Cloudflare Worker feedback store.
- **Smart App Navigator** — handles compound commands like “open Flipkart and search
  watches under 500” instead of just plain app-launch commands.
- **Earlier dual cloud brain** — Groq was initially added alongside Gemini; the current
  build uses Groq as the single cloud provider.
- **Liquid glass UI** — translucent frosted-panel styling applied across the HUD,
  Settings, Stats, Feedback and Chat screens.
- Fixed: arc reactor accent color chosen in Settings wasn't reflected on the HUD until a
  full app restart — `MainActivity.onResume()` now re-applies it every time the screen
  becomes visible again.
- Fixed: a Kotlin compile error in `LockScreenActivity` (`setStroke(3, 0x8000E5FF)`) —
  the hex literal exceeds `Int.MAX_VALUE` and defaults to `Long`. Fixed with `.toInt()`.

A later documentation sync also corrected the CI description (`build-apk.yml`, `build-<n>`
prereleases and the `ELEVENLABS_VOICE_ID` secret), the Modules sheet contents, the
permission table (`READ_PHONE_STATE`, `KILL_BACKGROUND_PROCESSES`, storage), and the
voice phone-unlock behaviour (system biometric prompt, no lock-screen bypass).

The README was later rewritten as a complete feature catalog covering wake engines, TTS
chain, vision, screen intelligence, macros, reminders, briefing/debrief, notifications,
security, vault, PC bridge, accessibility and the backend.

---

## 🗑️ Removed — Armor Archive

Earlier builds experimented with an “Armor Archive” (Mark IV, Silver Centurion, War
Machine, suit vectors and an equip-suit hall). That feature was later **removed** from the
shipping app. The `showArmor` / `equipSuit` actions now respond with a short “Armor archive
was removed” message, and the README no longer advertises it.

---

## ☁️ jarvis-backend (Cloudflare Worker)

Separate Worker under `jarvis-backend/`:

| Route | Purpose |
|---|---|
| `POST /command` | Groq proxy with per-device daily rate limit (KV) |
| `GET /updates` | Public product updates list |
| `POST /updates` | Admin create (header `x-admin-token`) |
| `DELETE /updates` | Admin delete by index |

Bindings: `RATE_LIMIT_KV`, `UPDATES_KV`. Secrets: `GROQ_API_KEY`, `ADMIN_TOKEN`.
The proxy allows 50 requests per device per day and keeps the latest 30 updates.

---

## ⚠️ Build verification

Prefer GitHub Actions (`assembleDebug` on `main`) for a real compile. Locally:

```bash
./gradlew clean assembleDebug
```

The project builds with JDK 17+ and Android SDK 34 (min SDK 26).
