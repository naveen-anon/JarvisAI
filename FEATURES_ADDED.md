# Jarvis — New Features (this build)

## 1. Multi-app incoming call announce
When someone calls you on these apps, Jarvis speaks:

> “Incoming WhatsApp video call from Ashu.”

| App | Package | Voice | Video |
|-----|---------|-------|-------|
| WhatsApp | `com.whatsapp` | ✅ | ✅ |
| WhatsApp Business | `com.whatsapp.w4b` | ✅ | ✅ |
| Telegram / Telegram X | `org.telegram.messenger` / `challegram` | ✅ | ✅ |
| Instagram | `com.instagram.android` | ✅ | ✅ |
| Snapchat | `com.snapchat.android` | ✅ | ✅ |
| Phone (cellular) | Telephony | ✅ | — |

Live ringing state (`isStillRinging()`) is re-checked right before speaking (including after cold TTS initialization), so answered or ended calls are never announced late.

**Requirements**
- Settings → **Notification access** → enable **Jarvis**
- Settings toggles: announce app calls / voice / video (defaults ON)

## 2. File sharing by voice
Examples:
- `Whatsapp pe Ashu ko file send karo report.pdf`
- `Ashu ko ye apk bhejo Jarvis.apk`
- `Share photo.jpg on WhatsApp`
- `Send invoice.pdf to Rahul on Telegram`

Jarvis finds the file on storage (needs **All files access**), creates a safe `content://` URI via FileProvider, and opens WhatsApp / Telegram / system share sheet with the file attached. You pick the chat and tap Send (Android does not allow silent auto-send of files).

Supported extensions include: pdf, apk, zip, doc/docx, images, media, code, etc.

## 3. Hinglish WhatsApp parsing fix
Commands like `Whatsapp pe ashu ko sms kro …` no longer treat **“pe”** as the contact name.

## 4. False-wake reduction
- `STT continuous wake` default is now **OFF**
- Prefer OpenWakeWord + Low sensitivity

## 5. Hinglish, TTS & Launcher Customization updates
- **Devanagari & Hinglish brain** — `IndicTransliterator` + verb-final Hindi command reordering + fuzzy `ContactResolver` (honourific/relation aliases like “pita ji”) + bilingual `en-IN` / `hi-IN` STT retry.
- **Reliable app launch via Accessibility** — routes app opens through `JarvisAccessibilityService` with honest failure guidance and pre-launch app-lock state handling.
- **Male-only TTS + ElevenLabs picker** — enforces male voices across ElevenLabs (8 presets + `/v1/voices` account loader) and Android TTS (including Hindi male voices), configurable in **Settings → ElevenLabs Male Voice**.
- **Extra Features screen** — `ExtraFeaturesActivity` groups Voice Authentication, Jarvis App Lock, and Lock Screen controls cleanly.
- **51 launcher icons** — expanded `IconPickerActivity` with 30 new adaptive icons across **HUD**, **Sigil**, and **Guardian** packs (in addition to Original, Neon, and Wordmark).
- **Core features strengthened** — Siri-style wake orb + soft chime, wake calibration & screen-on-only mic option, quiet hours, notification summaries, focus mode, briefing / debrief.

---

Rebuild the APK after these source changes for them to appear on device.
