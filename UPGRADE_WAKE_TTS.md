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

Continuous Google STT background wake is **disabled** by default. An opt-in **STT Wake Fallback** toggle exists in **Settings → Wake Word** for devices where the offline wake engine cannot start.

For command recognition, `SpeechToText` uses the language selected in Settings (Auto / English / Hindi), automatically retries in the alternate locale (`en-IN` / `hi-IN`) if a phrase is not recognized, and enables Android 14+ on-device language switching. `IndicTransliterator` and `SpeechNormalizer` normalize Devanagari transcripts and Hinglish word order offline.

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

- Prefer `en-IN` / `hi-IN` in the system speech settings for Indian accents, or keep **Voice & Language** on **AUTO** in Jarvis Settings.
- Use **Settings → Wake Word → CALIBRATE WAKE WORD** to tune the threshold between background noise and your voice, or enable **Wake only when screen on** to release the mic while the screen is locked.
- Keep the phone within normal speaking distance.
- If wake is unreliable, check that battery optimization is not killing the foreground
  service (**ALLOW BACKGROUND (BATTERY)**).

---

## 2. Voice output — three-tier male TTS chain

`TextToSpeechHelper` tries engines in order and enforces **male voices** across both cloud and offline paths:

1. **ElevenLabs** — cinematic male voice (`eleven_multilingual_v2`) when online and `ELEVENLABS_API_KEY` is set. Ships with 8 curated male presets (Daniel, Eldrin, George, Brian, Adam, Chris, Antoni, Josh), supports loading male voices from your ElevenLabs account (`/v1/voices`), and rejects female voice IDs.
2. **Piper** — high-quality neural male voice on-device (when the native stack is ready).
3. **Android TTS** — universal offline fallback, preferring male system voices and switching to a Hindi male voice when Hindi/Hinglish is selected.

If a cloud request fails, JARVIS falls back automatically instead of going silent. Pending call announcements are re-validated right before playback (`isStillValid`) so cold-init queuing never plays stale call notices.

### Voice settings

Available in **Settings** / by voice:

- **Speed** — speak faster / slower.
- **Pitch** — voice pitch.
- **ElevenLabs Male Voice** — cloud voice toggle, built-in & account male voice picker, and **Test Male Voice**.
- **Assistant language** — Auto / English / Hindi.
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
