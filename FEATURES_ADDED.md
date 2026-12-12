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

## 5. Other unique ideas already in / strengthened
- Siri-style wake orb + soft chime
- Quiet hours (no wake / soft announce)
- Offline-first brain for calls, SMS, WhatsApp, timers, volume
- Notification summary: “what did I miss from WhatsApp”
- Voice authentication gate (optional)
- Armor / suit themes, focus mode, briefing / debrief

---

Rebuild the APK after these source changes for them to appear on device.
