# 🤖 JARVIS AI — Offline-First Android Voice Assistant

A voice-first Android assistant that runs the vast majority of its commands **entirely
on-device** — no internet required for app control, calls, texts, WhatsApp / Telegram
drafts, device settings, alarms, reminders, notes, clipboard, screen reading, vision,
security checks and more. When the offline brain doesn't recognize something *and* the
phone has a validated connection, JARVIS falls back to a cloud LLM for conversation and
reasoning.

**Public download (no login):** every push to `main` publishes a prerelease with the
debug APK — grab the newest one from the releases page:
https://github.com/naveen-anon/JarvisAI/releases/tag/latest

---

## 📚 Complete feature catalog

Everything below is implemented in the app. Features are grouped by area.

---

## 🎙️ Voice activation & listening

- **Two wake-word engines**
  - **OpenWakeWord** (primary, fully offline) — say **“Hey Jarvis”**.
  - **Porcupine** (fallback, needs `PICOVOICE_ACCESS_KEY`) — say **“Jarvis”**.
- **Siri-style wake activation** — a soft chime, the floating orb overlay, and the mic
  opens in roughly 260 ms. No spoken “Yes sir” on wake; manual taps still get a spoken ack.
- **Floating wake orb over other apps** — activation works without opening JARVIS.
- **Wake-word safety**
  - Ignores wake detections while JARVIS is speaking (no self-wake loop).
  - Re-arms only after TTS has actually gone quiet.
  - Stricter thresholds + debounce for fewer false triggers.
- **Soft / quiet voice mode** — longer end-of-speech silence and multi-candidate
  transcripts so whispers and low-volume speech aren't cut off.
- **Bilingual understanding (English + Hindi / Hinglish)** — Devanagari transliteration (`IndicTransliterator`), verb-final Hindi command reordering (e.g. “pita ji ko call karo”, “whatsapp kholo”, “gaana chalao”), automatic STT retry in the alternate locale (`en-IN` / `hi-IN`), and Android 14+ on-device language switching.
- **Manual listening** — tap the mic, use the notification action, the widget, or the
  lock-screen quick action.
- **Configurable** — wake toggle, background listening, opt-in **STT wake fallback**
  (off by default), and quiet hours are all in Settings.
- **Wake status + tuning (Settings → Wake Word)** — a live status line (ARMED / mic
  permission missing / engine failed + reason), **WAKE SENSITIVITY** (High 0.20 / Medium
  0.30 default / Low 0.45), **RESTART WAKE WORD**, and an **ALLOW BACKGROUND (BATTERY)**
  shortcut so the OS doesn't kill the listener.
- **Calibrate Wake Word** — a two-step test (background noise, then you saying “Hey Jarvis”)
  that sets the threshold between the two for *your* voice and mic. Also shows the score of the
  last real wake so false triggers are easy to spot.
- **Wake only when screen on** — optional: releases the microphone while the screen is off, so
  there is no background listening (and no overnight false wakes). Off by default.
  Note: any always-listening wake word needs the mic open, which Android shows as the mic
  indicator; turn the wake toggle off for no background mic at all.

> Continuous background microphone owners are released while JARVIS replies, and wake
> listening is disabled during quiet hours. Android may show a mic indicator while a
> wake engine is armed.

---

## 🗣️ Voice output & personality

- **Three-tier TTS chain (strictly male voice)**
  1. **ElevenLabs** — cinematic male voice when online and the key is configured (`eleven_multilingual_v2`). Includes 8 curated male presets (Daniel, Eldrin, George, Brian, Adam, Chris, Antoni, Josh) plus fetching male voices from your ElevenLabs account (`/v1/voices`), rejecting female voice IDs.
  2. **Piper** — high-quality neural male voice on-device.
  3. **Android TTS** — universal offline fallback, preferring male system voices and switching to a Hindi male voice when Hindi/Hinglish is selected.
- **Voice controls** — speed, pitch, ElevenLabs cloud-voice toggle & male voice selector (Settings → **ElevenLabs Male Voice**), assistant language (Auto / English / Hindi), and a **brief speech** mode for short answers.
- **State-aware delivery** — the HUD and orb reflect idle / listening / thinking /
  executing / speaking / done / error.
- **Spoken error handling** — permission and network failures become short spoken
  messages instead of crashes.
- **Personality** — greeting-aware small talk, jokes, facts, status lines and a
  JARVIS-style tone (sir / ma'am based on the saved name).

---

## 🧠 AI brain (offline first, cloud optional)

Pipeline: **Wake → STT → IndicTransliterator / SpeechNormalizer → OfflineBrain → OnDevice NLU →
Cloud LLM (if needed) → CommandExecutor → TTS**

- **OfflineBrain** — a large deterministic rule engine covering apps, calls, SMS,
  WhatsApp, Telegram, file sharing, settings, media, alarms, reminders, memory, vision,
  screen, notifications, security and small talk.
- **Hinglish & Devanagari normalization** — `IndicTransliterator` and `SpeechNormalizer`
  normalize Devanagari scripts, reorder verb-final Hindi phrases, and strip trailing
  “app”/“application” labels so offline matching works reliably.
- **On-device NLU** — local intent parsing for phrases the rules don't match exactly.
- **Cloud fallback**
  - **Groq** (`GROQ_API_KEY`, OpenAI-compatible) handles both structured command parsing
    and general conversation. There is no Gemini fallback; when Groq is unavailable,
    JARVIS speaks a clean error while on-device commands remain operational.
  - **JarvisReplyRouter** decides between offline command, LLM reply and graceful
    fallback.
- **Honest offline mode** — if there is no validated internet connection, JARVIS says so
  instead of hanging or failing silently.
- **Conversation context** — recent turns are kept so follow-ups like “do that again”
  and “what did we talk about” work.
- **Persistent memory** — notes and remembered facts survive restarts.
- **Smart App Navigator** — resolves compound requests such as
  “open Flipkart and search watches under 500”.
- **Multi-step / agent mode** — splits “do X and then Y” chains and executes each step.
- **Risk confirmation gate** — destructive actions (uninstall, install, clear recents,
  etc.) can require confirmation.

---

## 📱 Apps & device control

| Capability | Example commands |
|---|---|
| Open any installed app | “open camera”, “whatsapp kholo”, “open YouTube” (routed via Accessibility to bypass Android 10+ background-launch blocks) |
| Search / launch inside an app | “open Flipkart and search watches under 500” |
| Close an app | “close WhatsApp”, “camera band karo” |
| Clear recent apps | “clear recents”, “clear recent apps” |
| Uninstall / install | “uninstall Instagram”, “install Spotify” |
| Wi-Fi / Bluetooth / Airplane | “wifi on”, “bluetooth off”, “airplane mode” |
| Torch / flashlight | “torch jalao”, “flashlight off” (explicit & idempotent on/off) |
| Volume | “volume up”, “awaaz kam”, “mute”, “max volume” |
| Media control | “play music”, “pause song”, “next song”, “previous track” |
| Alarms & timers | “set alarm for 7:30”, “5 minute ka timer laga do” |
| Clock / stopwatch | “open clock”, “start stopwatch” |
| Home / lock screen | “go home”, “lock my phone” |
| Focus / DND | “focus mode on”, “dnd off”, “focus status” |
| Find my phone | “find my phone”, “where is my phone” |
| Open settings / camera | “open settings”, “open camera” |

---

## 📞 Calls, SMS & messaging

- **Phone calls** — “call mom”, “priya ko call karo”, “call pita ji”, “dial 98765 43210”. Checks `CALL_PHONE` / `READ_CONTACTS` / `SEND_SMS` at runtime and falls back cleanly to the dialer or SMS composer instead of crashing.
- **App calls** — voice or video calls through WhatsApp and other apps.
- **WhatsApp voice / video call** — “whatsapp call Priya”, “video call mummy on whatsapp”.
- **SMS** — “text John saying I'm on my way”, “mummy ko sms bhejo”.
- **WhatsApp messages** — opens the chat with the contact and the message **pre-filled**;
  you tap Send once (Android does not allow silent sending). Hinglish phrasing like
  “whatsapp pe Ashu ko sms kro hello” parses cleanly without treating “pe” as the contact.
- **Telegram messages** — same pre-filled-chat flow.
- **Voice file sharing** — “whatsapp pe Ashu ko file send karo report.pdf”, “Ashu ko ye apk bhejo Jarvis.apk”, “share photo.jpg on WhatsApp”, “send invoice.pdf to Rahul on Telegram”. `FileFinder` locates the file on storage (supporting documents, APKs, archives, images, media, and code files) and shares a `FileProvider` `content://` URI to WhatsApp, WhatsApp Business, Telegram, or the system share sheet.
- **Contact resolution** — fuzzy `ContactResolver` with honourific/relation aliases (e.g., “pita ji”, “mummy”) and spoken numbers; 10-digit numbers are treated as India (`+91`) when building `wa.me` links.
- **Multi-app incoming call announcements** — optional spoken announcements for cellular phone calls, **WhatsApp**, **WhatsApp Business**, **Telegram / Telegram X**, **Instagram**, and **Snapchat** (voice and video calls). Live ringing state (`isStillRinging()`) is re-checked right before speaking (including after cold TTS init) so already-answered or ended calls aren't announced late.
- **Call history screen** — recent calls with quick call-back actions.
- **Search your messages** — “search SMS for OTP”, “messages from Priya”.

> WhatsApp / Telegram are **draft-only** by design. JARVIS never silently sends a
> message on your behalf.

---

## 👁️ Vision & camera (ML Kit, on-device)

- **Text recognition (OCR)** — “read this text”, “scan text”.
- **Object detection** — “what do you see”, “what's in front of me”.
- **Face detection & counting** — “how many faces”.
- **Image labeling** — identifies the scene and common objects.
- **Barcode / QR scanning** — reads product and QR codes.
- **Full scene analysis** — combines labels, objects, faces, barcodes and visible text.
- **Face identity**
  - Enroll a face by voice: “remember this face as Priya”.
  - Identify people: “who is this”, “identify face”, “chehra pehchano”.
  - On-device face gallery with cosine-similarity matching.
- **Presence watch** — camera mode that detects when someone enters the frame.
- **Privacy** — frames are processed on-device (ML Kit); images are not uploaded.

---

## 🖥️ Screen intelligence (Accessibility Service)

- **Read the screen aloud** — “read my screen”, “screen padho”.
- **Summarize the screen** — “analyze my screen”, “what's on my screen”.
- **Screenshot** — “take a screenshot”, then analyze or share it.
- **Screen actions** — tap / navigate based on visible screen content.
- **Share screen text** — “share this”.
- **Save a number from the screen** — “save this number”.
- **Email an address from the screen** — “email this address”.
- **Open a link from the screen** — “open this link”.
- **Clipboard** — “read clipboard”, “open clipboard link”.
- **File finder & sharing** — locate, read, or share named files on storage (`pdf`, `apk`, `zip`, `doc/docx`, `xls/xlsx`, `ppt/pptx`, images, media, and code files).
- **Text rewriting** — “rewrite this”, “make it formal”, “make it shorter”.

> Accessibility is optional. Screen features degrade gracefully with a spoken
> instruction if the service is not enabled.

---

## 🔔 Notifications, contacts & personal context

- **Notification summary** — “what did I miss”, “notification summary”.
- **Per-app summaries** — WhatsApp, Telegram, Gmail / email.
- **Notification access** is used only for summaries and call announcements; it does
  not read passwords or upload notification content.
- **Search SMS**, **search photos**, and **search mail** by keyword.
- **Contacts** — used only to resolve names for calls and messages.
- **Now playing** — “what's playing”.
- **Next calendar event** — “what's my next meeting”.

---

## 📅 Productivity & daily life

- **Reminders** — “remind me in 20 minutes to stretch”; fires through a broadcast
  receiver with a notification.
- **Calendar** — read upcoming events, create events by voice, and get lead-time alerts.
- **Morning briefing** — greeting, time, battery, network, calendar, weather, memory
  and security in one spoken report.
- **Evening debrief** — a short end-of-day summary with battery and day highlights.
- **Focus mode / DND** — enable, disable and query Do Not Disturb.
- **User macros** — save custom trigger → multi-step action chains; JARVIS runs the
  whole macro on the trigger phrase.
- **News headlines** — top headlines read aloud (needs network).
- **Weather** — live conditions on the HUD and by voice (`OPENWEATHER_API_KEY`).
- **Notes / memory** — “remember to call the plumber”, “what did you remember”,
  “forget that”, “forget everything”.
- **Routine & habits** — “my routine”, “my habits”, “daily summary”.
- **Auto-learn** — learns frequent apps, contacts and alarm times to make suggestions.
- **Smart suggestions** — contextual prompts for morning, work hours, evening and night.
- **Proactive alerts** — low-battery warnings and upcoming-calendar nudges.
- **Quiet hours** — suppresses proactive speech between configurable hours.
- **Feedback screen** — sends feedback to the developer's backend.

---

## 🔐 Security & privacy

- **App lock** — PIN-, password- or pattern-gated apps via the Accessibility Service.
- **Voice unlock** — “unlock WhatsApp” lifts the Jarvis app lock. “Unlock my phone”
  dismisses the keyguard only when no secure lock is set; otherwise it opens Android's own
  biometric prompt so *you* authenticate. JARVIS never bypasses the lock-screen credential.
- **Set / change app PIN** — “set my pin to 1234”, with clear-PIN support.
- **Voice authentication** — optional on-device voiceprint enrollment, checked once per
  session; can be reset from Settings.
- **Password vault** — AES-encrypted local vault with a master PIN, add / list / delete
  entries, and a dedicated vault screen.
- **Security report** — graded on-device posture check covering device lock, ADB,
  network, VPN, voice auth, notification access, accessibility services, dangerous
  permissions and screen timeout.
- **Lock-screen quick action** — a “🎙 Listen” action on the notification, usable
  without unlocking.
- **Crash reporter** — the next launch shows the last stack trace on screen (no adb/root
  needed), so bugs can be reported from the device.
- **Local-first storage** — notes, macros, vault and settings live in app-private
  `SharedPreferences` / encrypted storage.

---

## 💻 PC bridge

- **Same-Wi-Fi TCP bridge** on port **8765**.
- Voice commands: “connect to pc”, “disconnect pc”.
- Designed for same-LAN use only — **never expose it to the public internet**.

---

## 📊 HUD, stats & diagnostics

- **Live system HUD** — clock, battery, network, CPU / RAM, location and weather.
- **System Core screen** — deep device status and subsystem overview.
- **Usage stats** — streak, top apps, top contacts, interaction counts.
- **On-device crash diagnostics** — readable stack trace after a crash.
- **Performance monitor** — periodic CPU / memory sampling for the HUD.

---

## 🎨 Interface & accessibility

- **Siri-style assistant surface** — a living gradient orb with idle breathing,
  listening ripples, thinking orbit dots and speaking waveform.
- **State-aware aurora background** — colours shift with idle / listening / thinking /
  speaking.
- **One-tap Modules sheet** — Vision, System, Security, Stats, Clock, Vault and Settings
  in a single bottom sheet, with back-button dismissal. Chat, Briefing, Vision and Listen
  stay on the home screen.
- **Quick action row** — Chat, Briefing, Vision and More on the home screen.
- **Unified palette** — `#05060B` backdrop, `#38D6FF` cyan accent, `#F2FBFF` foreground.
- **Frosted glass language** — translucent cards, specular top edges, pill status chips.
- **Sans-serif typography** — light / medium weights, compact shared headers across every
  screen.
- **Accessibility**
  - 48 dp touch targets.
  - Content descriptions, roles and click labels.
  - 120 ms press-scale feedback.
  - Improved secondary-text contrast.
  - **Reduced-motion support** — respects system animation scale; fades and looping
    animations are skipped when animations are disabled.
- **Full-screen HUD theme** — no grey ActionBar; status bar matches the backdrop.
- **Landscape / compact height** — orb resizes and secondary context hides on short
  screens.

---

## 🎭 Customization

- **Switchable app icon** — pick any of **51 launcher icons** across 6 packs:
  - **Original** (default)
  - **Neon pack** (10 icons)
  - **Wordmark pack** (10 icons)
  - **HUD pack** (10 icons: Atom Orbit, Neural Split, Iron Helmet, Cyber Cube, Sound Sphere, Shield Grid, Cyber Eye, World Link, Radar Core, Robo Pal)
  - **Sigil pack** (10 icons: Liquid Vortex, Chrome Ring, Circuit Profile, Comet Blade, Holo Pedestal, Crystal Prism, Saturn Orbit, Phantom Hood, Fingerprint ID, Royal Crest)
  - **Guardian pack** (10 icons: Cyber Muse, Swift Comet, Globe Array, Robo Assist, Night Hood, Voice Pulse, Lockshield, Mind Circuit, Ringed World, Winged Crown)
  - Open **Settings → APP ICON** — it opens `IconPickerActivity`. Tap an icon to apply; the active one is outlined in cyan.
  - Implemented with one manifest `<activity-alias>` per icon (all pointing at
    `MainActivity`); `AppIconManager` enables the chosen alias and disables the rest, so
    the app never disappears from the launcher. No extra permission is needed.
  - Icons are adaptive (dark `#05060B` background + art foreground). Some launchers take a
    few seconds to refresh, and a few drop the home-screen shortcut when the icon changes.
- **Voice & identity** — speed, male ElevenLabs voice selection, cloud voice toggle,
  assistant language (Auto / English / Hindi), and your name (used for sir / ma'am
  greetings) are all in Settings.

---

## 🧩 Widgets & quick actions

- **Home-screen widget** — one tap to start listening without opening the app; shows
  battery state.
- **Notification “Listen” action** — start a command from the shade.
- **Lock-screen listen action** — usable without unlocking.
- **Widget action receiver** — handles `ACTION_START_LISTENING`.

---

## ⚙️ Settings & Extra Features

- **Main Settings (`SettingsActivity`)**
  - Wake word on/off, **STT Wake Fallback** toggle (default OFF), live wake status + sensitivity tuning, **Calibrate Wake Word**, **Wake only when screen on**, **Restart Wake Word**, **Allow Background (Battery)**, and **Siri Wake Overlay** helper.
  - **Voice & Language**: Assistant language (Auto / English / Hindi), **Phone Permissions** (Call / Contacts / SMS) shortcut & live status, and **Accessibility Service** shortcut for reliable app launching.
  - **Voice Speed** slider.
  - **ElevenLabs Male Voice**: cloud voice toggle, built-in male voice presets, **Load My ElevenLabs Male Voices** (fetches male voices from your account), and **Test Male Voice**.
  - **Your Name** (used for greetings and sir / ma'am) & **Remembered Note** viewer + clear.
  - Shortcuts to **Usage Stats**, **Send Feedback**, **App Icon** (51 launcher icons), and **Extra Features**.
- **Extra Features (`ExtraFeaturesActivity`, via Settings → EXTRA FEATURES)**
  - **Voice authentication**: enroll, toggle, and reset your on-device voiceprint.
  - **Jarvis app lock**: set password, set pattern path, set/change/clear app PIN, and system lock-screen settings shortcut.
- Quiet hours, proactive alerts, multi-app call-announcement toggles (WhatsApp, Telegram, Instagram, Snapchat), brief speech and system mode via `SettingsManager`.

---

## 📰 Product updates

- **`jarvis-backend`** is a Cloudflare Worker with:
  - `GET /updates` — public updates feed.
  - `POST /updates` — admin post (requires `x-admin-token`).
  - `DELETE /updates` — admin delete by index.
  - `POST /command` — rate-limited Groq proxy (50 requests / device / day).
- KV-backed storage, CORS-enabled, latest 30 updates retained.
- Configure the Worker secret with `cd jarvis-backend && npx wrangler secret put GROQ_API_KEY`.

---

## 🏗️ Architecture

```
Voice (SpeechToText)  OR  Text chat (ChatActivity → submitText)
        |
        v
AssistantForegroundService
        |
        +-> OfflineBrain.handle(speech)          <- FIRST, zero network
        |        |
        |        +- matched  -> CommandExecutor  (apps, calls, SMS, WhatsApp, …)
        |        +- no match -> OnDeviceNlu
        |
        +-> if still unresolved AND NetworkStatusManager.isOnline():
                 JarvisLlmClient (Groq) -> CommandExecutor
             else:
                 honest offline message
        |
        v
TextToSpeechHelper  (ElevenLabs → Piper → Android TTS)
        |
        v
MainActivity / ChatActivity (AssistantListener) updates HUD + bubbles
```

Optional cloud pieces:

- **Groq** — structured device-command parsing and conversational / unrecognized commands.
- **OpenWeather** — live weather on the HUD and by voice.
- **ElevenLabs** — cinematic cloud voice.
- **jarvis-backend** — rate-limited `/command` proxy and `/updates` feed.

---

## 📂 Project structure

```
JarvisAI/
├── app/src/main/java/com/jarvis/assistant/
│   ├── MainActivity.kt                     # HUD host + service binding
│   ├── chat/ChatActivity.kt                # Text chat
│   ├── brain/OfflineBrain.kt               # Offline rule engine
│   ├── ai/                                 # Groq, cloud command parser, NLU, reply router
│   ├── service/AssistantForegroundService.kt
│   ├── executor/                           # CommandExecutor, multi-step, risk gate
│   ├── voice/                              # STT, TTS, wake engines, voice auth
│   ├── vision/                             # CameraX + ML Kit + face identity
│   ├── security/                           # App lock, vault, lock screen
│   ├── notifications/                      # Notification listener + call bridge
│   ├── network/PcBridgeServer.kt
│   ├── accessibility/JarvisAccessibilityService.kt
│   ├── ui/compose/                         # Siri HUD, Modules sheet, screens
│   ├── ui/                                 # Siri wake overlay, HUD views
│   ├── settings/                           # Settings, ExtraFeatures, IconPicker, WakeCalibration, Stats, Feedback
│   ├── util/                               # Reminders, macros, briefing, news, ContactResolver, IndicTransliterator, AppIconManager, …
│   └── widget/                             # Home-screen widget
├── app/src/main/res/xml/file_paths.xml     # FileProvider paths for voice file sharing
├── jarvis-backend/                         # Cloudflare Worker + KV
├── docs/                                   # Static landing page + design notes
├── tools/                                  # Helper scripts
├── .github/workflows/build-apk.yml         # assembleDebug + prerelease APK
├── README.md
└── CHANGES.md
```

---

## 🚀 Setup & build

### Prerequisites
- JDK 17+ and the Android SDK (or Android Studio)
- Optional [Groq API key](https://console.groq.com/) for cloud parsing and conversation
- Optional [OpenWeatherMap](https://openweathermap.org/api) key
- Optional `PICOVOICE_ACCESS_KEY` for Porcupine
- Optional `ELEVENLABS_API_KEY` for cloud voice

### Clone & keys
```bash
git clone https://github.com/naveen-anon/JarvisAI.git
cd JarvisAI
export GROQ_API_KEY="your_groq_key"                 # optional; cloud parsing + chat
export OPENWEATHER_API_KEY="your_weather_key"       # optional
export PICOVOICE_ACCESS_KEY="your_picovoice_key"    # optional
export ELEVENLABS_API_KEY="your_elevenlabs_key"     # optional
export ELEVENLABS_VOICE_ID="your_voice_id"           # optional
```

Keys are injected at build time through `BuildConfig`.

### Local debug APK
```bash
chmod +x gradlew
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

### GitHub Actions
`.github/workflows/build-apk.yml` runs on pushes and pull requests to `main` / `master`,
on `v*` tags, and manually (`workflow_dispatch`):

1. Sets up JDK 17 and Android SDK 34 (build-tools 34.0.0).
2. Runs `./gradlew assembleDebug` with the repo secrets (`OPENWEATHER_API_KEY`,
   `GROQ_API_KEY`, `PICOVOICE_ACCESS_KEY`, `ELEVENLABS_API_KEY`,
   `ELEVENLABS_VOICE_ID`).
3. Uploads the APK as a workflow artifact (`Jarvis-APK-<sha>`, kept 14 days).
4. On pushes to `main`, publishes a **public prerelease** tagged `build-<run number>`
   with the APK attached.

Share the releases page (no GitHub login required):

```text
https://github.com/naveen-anon/JarvisAI/releases
```

---

## 🔑 Required permissions

| Permission | Why |
|---|---|
| `RECORD_AUDIO` | Voice input and wake word |
| `CALL_PHONE` | “Call [contact]” |
| `SEND_SMS` / `READ_SMS` | System SMS + SMS search |
| `READ_CONTACTS` | Resolve names for calls / SMS / WhatsApp |
| `ACCESS_FINE/COARSE_LOCATION` | Weather and location commands |
| `CAMERA` | Vision / OCR / barcode / face identity |
| `READ_MEDIA_IMAGES` | Photo search |
| `READ_CALENDAR` | Calendar briefing, events and alerts |
| `ACCESS_WIFI_STATE` / `ACCESS_NETWORK_STATE` | HUD signal + online check |
| `MODIFY_AUDIO_SETTINGS` | Volume commands |
| `POST_NOTIFICATIONS` | Foreground service + alerts |
| `FOREGROUND_SERVICE` / `_MICROPHONE` | Background assistant |
| `SYSTEM_ALERT_WINDOW` | Floating wake orb |
| `SCHEDULE_EXACT_ALARM` | Reminders and alarms |
| `WAKE_LOCK` / `VIBRATE` | Reliable alerts |
| `QUERY_ALL_PACKAGES` | Find and launch installed apps |
| `READ_PHONE_STATE` | Incoming-call announcements |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | “Allow background” shortcut for reliable wake word |
| `KILL_BACKGROUND_PROCESSES` | “Close app” / clear recents |
| `READ_EXTERNAL_STORAGE` (API ≤ 32) / `MANAGE_EXTERNAL_STORAGE` | File finder |

Optional services enabled manually:

- **Accessibility** — app lock and screen intelligence
  (**Settings → Accessibility → Jarvis**).
- **Notification access** — summaries and call announcements.
- **Overlay permission** — floating wake orb.

---

## 🗣️ Command cheat sheet

| Area | Say |
|---|---|
| Wake | “Hey Jarvis”, “Jarvis” |
| Apps | “open camera”, “whatsapp kholo”, “close Instagram” |
| Calls | “call mom”, “priya ko call karo”, “whatsapp call Priya” |
| Messages | “text John saying I'm late”, “mummy ko sms bhejo” |
| WhatsApp | “whatsapp pe Priya ko message bhejo ki aa raha hoon” |
| Telegram | “telegram pe Priya ko sms kro hello” |
| File share | “whatsapp pe Ashu ko file send karo report.pdf”, “share photo.jpg on WhatsApp” |
| Device | “torch jalao”, “wifi off”, “volume up”, “mute” |
| Music | “play music”, “next song”, “pause song” |
| Time | “what time is it”, “what's the date”, “battery level” |
| Alarms | “set alarm for 7:30”, “5 minute ka timer laga do” |
| Reminders | “remind me in 20 minutes to stretch” |
| Notes | “remember to call the plumber”, “what did you remember” |
| Vision | “read this text”, “what do you see”, “how many faces” |
| Identity | “who is this”, “remember this face as Priya” |
| Screen | “read my screen”, “analyze my screen”, “take a screenshot” |
| Screen actions | “share this”, “save this number”, “open this link” |
| Notifications | “what did I miss”, “whatsapp notifications” |
| Search | “search SMS for OTP”, “find photos of dogs”, “search mail for invoice” |
| Calendar | “what's my next meeting”, “schedule meeting tomorrow at 4” |
| Briefing | “brief me”, “morning briefing”, “status report” |
| Focus | “focus mode on”, “dnd off” |
| Productivity | “rewrite this”, “what's playing”, “my routine” |
| Security | “set my pin to 1234”, “lock whatsapp”, “unlock my phone” |
| PC | “connect to pc”, “disconnect pc” |
| Small talk | “good morning”, “how are you”, “tell me a joke”, “help” |

Anything not recognized offline is sent to the cloud **only** when the device has a
validated internet connection.

---

## 🛡️ Safety & reliability

- Network and permission failures are caught; JARVIS speaks an error instead of crashing.
- Notes, macros, settings and the vault persist across process death.
- WhatsApp and Telegram are draft-only (you confirm Send).
- The PC bridge is **same-LAN only** — do not port-forward it.
- `jarvis-backend` rate-limits cloud proxy usage per device per day via KV.
- Destructive commands pass through a risk-confirmation gate.
- The accessibility service is optional and does not read passwords or send data
  off-device.
- Vision frames are processed on-device with ML Kit.

---

## 🧰 Tech stack

- Kotlin, Android SDK 34 (min 26), Coroutines, Jetpack Compose.
- SpeechRecognizer + TextToSpeech.
- OpenWakeWord + Picovoice Porcupine.
- Piper + ElevenLabs TTS.
- CameraX + ML Kit (text / object / face / labeling / barcode).
- AndroidX Biometric (system prompt for voice phone-unlock).
- `<activity-alias>` launcher-icon switching (`AppIconManager`).
- Groq API (OpenAI-compatible) for cloud parsing and conversation.
- OpenWeatherMap (optional).
- Cloudflare Workers + KV (`jarvis-backend`).
- GitHub Actions CI + public release APK.

---

## 📄 License

MIT — fork, modify, and build on it.

---

## 🙋 Contributing

New offline phrases belong in `OfflineBrain.kt`. Device side-effects belong in
`CommandExecutor.kt`. Pull requests welcome. See **CHANGES.md** for the full history.

---

## 👤 Author

**[naveen-anon](https://github.com/naveen-anon)**
