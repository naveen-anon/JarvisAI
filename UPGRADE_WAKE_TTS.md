# 🎙️ Wake Word + Human Voice — Upgrade Notes

How JARVIS listens and speaks in the current build.

---

## 1. Wake word — no continuous background STT

JARVIS uses dedicated wake-word engines instead of keeping Google speech recognition
open all the time.

| Engine | Phrase | Notes |
|---|---|---|
| **OpenWakeWord** | “Hey Jarvis” | Primary, fully offline, bundled model |
| **Porcupine** | “Jarvis” | Fallback; needs `PICOVOICE_ACCESS_KEY` |

Continuous Google STT background wake is **disabled** by default. A configurable STT
fallback exists but is opt-in.

### Activation flow

1. Say **“Hey Jarvis”** (or **“Jarvis”** via Porcupine).
2. JARVIS plays a short **soft chime** and shows the floating **Siri orb**.
3. The mic opens in roughly **260 ms**.
4. Speak your command.
5. The orb shows **Listening… / Thinking… / Speaking…** for the whole turn, then fades
   when TTS goes quiet.

Wake activation is Siri-style: **no spoken “Yes sir”** on wake. Explicit taps (mic
button, notification, widget) keep the spoken acknowledgement.

### Self-wake protection

- Detections are ignored while JARVIS is speaking.
- The wake engine re-arms only after TTS has actually gone quiet.
- An in-flight ElevenLabs request counts as “speaking”.
- Pending re-arms are cancelled when you tap Listen.
- OpenWakeWord threshold defaults to **0.30** (adjustable: High 0.20 / Medium 0.30 / Low 0.45) with a score gate and **2.5 s** debounce.
- Porcupine sensitivity ~**0.40**.

### Overlay permission

The floating orb needs **Display over other apps**. Enable it from
**Settings → Wake Word → Siri Wake Overlay**, which opens the system permission page and
refreshes its state when you return.

> Android shows a microphone indicator while a wake engine is armed. Background
> listening is released while a reply is playing and disabled during quiet hours.

### Tuning tips

- Prefer `en-IN` / `hi-IN` in the system speech settings for Indian accents.
- Keep the phone within normal speaking distance.
- If wake is unreliable, check that battery optimization is not killing the foreground
  service.

---

## 2. Voice output — three-tier TTS chain

`TextToSpeechHelper` tries engines in order:

1. **ElevenLabs** — cinematic human voice when online and `ELEVENLABS_API_KEY` is set.
2. **Piper** — high-quality neural voice on-device (when the native stack is ready).
3. **Android TTS** — universal offline fallback.

If a cloud request fails, JARVIS falls back automatically instead of going silent.

### Voice settings

Available in **Settings** / by voice:

- **Speed** — speak faster / slower.
- **Pitch** — voice pitch.
- **Voice type** — male / female preference.
- **Cloud voice** — prefer ElevenLabs when online.
- **Assistant language** — auto / English / Hindi.
- **Brief speech** — shorter spoken answers.

Settings are re-read before every utterance, so changes apply immediately without an app
restart.

---

## 3. Build keys

```bash
export PICOVOICE_ACCESS_KEY="..."   # optional, Porcupine fallback
export ELEVENLABS_API_KEY="..."     # optional, cloud voice
export ELEVENLABS_VOICE_ID="..."    # optional, which ElevenLabs voice to use
```

Keys are compiled into `BuildConfig` from environment variables / GitHub Secrets. Never
commit them — see **SECURITY.md**.

---

## 4. Troubleshooting

| Symptom | Check |
|---|---|
| Wake word never fires | Settings → Wake Word: read the **Status** line (mic permission / engine error), try **WAKE SENSITIVITY: HIGH**, tap **RESTART WAKE WORD**, and set **ALLOW BACKGROUND (BATTERY)** |
| Orb doesn't appear over other apps | “Display over other apps” permission |
| JARVIS wakes itself | Update to the current build; self-wake guard is enabled |
| No cloud voice | `ELEVENLABS_API_KEY` set and network online |
| Piper missing | Falls back to Android TTS; check the native library is packaged |
| Commands cut off | Speak slightly closer; soft-voice STT waits 2 s of silence |
