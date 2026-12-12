# JARVIS — Personal Hands-Free Design

## Mission

A voice-first phone remote. **Control first, chat second.**

JARVIS should feel like a calm assistant that is always one sentence away, not a chat app
you have to open. It runs on-device first and only reaches the cloud when it genuinely
needs to.

## Product principles

1. **Offline first** — apps, calls, SMS, WhatsApp/Telegram drafts, device settings,
   alarms, reminders, notes, clipboard, vision and screen reading work without internet.
2. **One sentence away** — wake with “Hey Jarvis”, speak naturally, get a short reply.
3. **Never crash** — missing permissions or network become spoken errors.
4. **Honest fallback** — if the offline brain and the cloud both fail, say so.
5. **Reversible actions** — destructive commands pass a risk-confirmation gate.
6. **Local privacy** — vision frames stay on-device; no silent uploads.
7. **Calm surface** — Siri-like orb and frosted glass, not dense telemetry.

## Pipeline

```
Wake word (OpenWakeWord / Porcupine)
        ↓
Soft chime + Siri orb overlay
        ↓
SpeechToText (soft-voice tuned)
        ↓
SpeechNormalizer
        ↓
OfflineBrain rules
        ↓
OnDeviceNlu
        ↓
Cloud LLM (Gemini / Groq) — only if online and still unresolved
        ↓
JarvisReplyRouter
        ↓
CommandExecutor (apps, calls, messages, media, screen, vision, security, …)
        ↓
TextToSpeechHelper (ElevenLabs → Piper → Android TTS)
```

## Priorities

### P0 — must always work
- Open apps reliably via Accessibility (`JarvisAccessibilityService`, avoiding Android 10+ background-launch blocks; WhatsApp Business ≠ Messenger).
- Call / SMS / WhatsApp / Telegram with fuzzy `ContactResolver` (honourifics & relation aliases) and runtime permission dialer/composer fallbacks.
- Voice file sharing (`FileFinder` + `FileProvider`) to WhatsApp, Telegram, or share sheet.
- Play on Spotify / YouTube Music / YouTube.
- Web search.
- Alarm, timer, volume, briefing.
- Reminders and notes.
- Wake word + floating orb + wake calibration + screen-on-only mic option.

### P1 — intelligence layer
- Vision: OCR, objects, faces, barcodes, scene analysis, face identity.
- Screen reading and screen actions.
- Notification summaries, SMS/photo/mail search.
- Calendar, next event, event creation.
- Briefing / evening debrief.
- Focus / DND.
- Macros and multi-step agent commands.

### P2 — delight and trust
- Voice authentication and password vault (Voice Auth & App Lock in **Extra Features**).
- Personalisation — switchable launcher icon (**51 options** across Original, Neon, Wordmark, HUD, Sigil & Guardian packs) from Settings, plus male-only ElevenLabs / Android TTS voice selection.
- Multi-app incoming call announcements (Phone, WhatsApp, WhatsApp Business, Telegram, Instagram, Snapchat) with live ringing validity checks.
- Security posture report.
- Proactive low-battery and calendar alerts.
- Auto-learn and smart suggestions.
- News, weather, now playing.
- PC bridge on the local network.

## Interaction rules

- Wake activation: chime + orb, no spoken “Yes sir”.
- Manual tap: spoken acknowledgement.
- Keep replies short by default; “brief speech” is available.
- Show state on the orb: listening, thinking, speaking.
- Respect quiet hours for proactive speech.
- Ask before irreversible actions.

## Explicitly out of scope for v1

- **Armor / suit archive** — removed from the shipping app.
- Always-on background microphone without a wake engine.
- Full offline large language model.
- Bypassing the system lock screen or device security.
- Silent WhatsApp / Telegram sending (not possible on consumer apps).
- Exposing the PC bridge to the public internet.
