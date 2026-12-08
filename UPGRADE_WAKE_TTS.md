# JarvisAI Upgrade — Wake Word + Human TTS

## Changes in this build

### 1. Wake Word (no continuous background STT)
- **OpenWakeWord** primary → listens for **"Hey Jarvis"**
- **Porcupine** fallback → **"Jarvis"** (needs `PICOVOICE_ACCESS_KEY`)
- Continuous Google STT background wake is **disabled**
- Flow:
  1. Say **Hey Jarvis**
  2. Jarvis: "Yes sir"
  3. Speak full command (e.g. "open whatsapp and call mom")
  4. Commands execute (multi-step supported)
  5. Mic OFF → back to pure wake-word mode

### 2. Human Voice (TTS priority)
1. **ElevenLabs** (real human voice) — uses GitHub secret `ELEVENLABS_API_KEY`
2. **Piper** Northern English Male (on-device neural)
3. Android system TTS (fallback)

`prefer_cloud_voice` default is **true**.

### 3. Files modified
- `app/src/main/java/com/jarvis/assistant/service/AssistantForegroundService.kt`
- `app/src/main/java/com/jarvis/assistant/voice/TextToSpeechHelper.kt`
- `app/src/main/java/com/jarvis/assistant/voice/OpenWakeWordEngine.kt`
- `app/src/main/java/com/jarvis/assistant/voice/SpeechToText.kt`
- `app/src/main/java/com/jarvis/assistant/voice/ElevenLabsTtsClient.kt`
- `app/src/main/java/com/jarvis/assistant/util/SettingsManager.kt`
- `app/src/main/assets/piper/` — voice model added

### 4. GitHub Secrets required
- `ELEVENLABS_API_KEY` (already set by you)
- Optional: `ELEVENLABS_VOICE_ID`, `PICOVOICE_ACCESS_KEY`, `GEMINI_API_KEY`, etc.

### 5. Termux + Git push (see below)
