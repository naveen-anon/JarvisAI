# 🔐 Security Policy

JARVIS is built to be **offline-first and local-first**. Most commands never leave the
device, and sensitive data (notes, macros, vault entries, settings) is stored in
app-private storage.

## API keys

Never commit `local.properties` or any file containing:

- `GEMINI_API_KEY`
- `GROQ_API_KEY`
- `OPENWEATHER_API_KEY`
- `PICOVOICE_ACCESS_KEY`
- `ELEVENLABS_API_KEY`

Keys are injected at build time via `BuildConfig` from environment variables / GitHub
Secrets. If a key is ever exposed, rotate it immediately and rebuild.

## Permissions

The app requests sensitive permissions (microphone, contacts, SMS, phone state, camera,
location, storage, calendar). Each one exists for a specific feature:

- **Microphone** — voice input + wake word.
- **Contacts / phone / SMS** — resolving names and placing calls or drafting texts.
- **Camera** — on-device vision (ML Kit).
- **Location** — weather and location commands.
- **Calendar** — briefing, events and alerts.
- **Phone state** — incoming-call announcements.
- **Storage / media** — photo search and file finder (`READ_EXTERNAL_STORAGE` up to API 32,
  `MANAGE_EXTERNAL_STORAGE` for the file finder).
- **Kill background processes** — closing apps and clearing recents on request.
- **Overlay** — the floating Siri wake orb.
- **Notification access** — notification summaries and incoming-call announcements.
- **Accessibility** — optional app lock and screen intelligence.

All permission-dependent commands **degrade gracefully** with a spoken error instead of
crashing when access is missing.

## Accessibility Service

Used only for:

- Launching installed apps reliably when Android 10+ restricts background starts.
- The optional app-lock overlay.
- Reading / summarizing the current screen.
- Screen actions such as tapping a visible control or sharing screen text.

It does **not** read passwords, collect keystrokes, or send screen content off-device.

## File sharing (`FileProvider`)

Voice file sharing uses Android `FileProvider` (`res/xml/file_paths.xml`) to issue temporary `content://` read grants (`FLAG_GRANT_READ_URI_PERMISSION`) strictly to the chosen share target (WhatsApp, WhatsApp Business, Telegram, or system share sheet). Files are never uploaded automatically.

## Notification access

Used only for:

- Summarizing missed notifications on request.
- Announcing incoming phone / WhatsApp calls.

Notification content is not uploaded and is not persisted beyond the in-memory summary.

## Password vault

- Vault entries are encrypted locally (AES) with a key derived from the master PIN.
- The master PIN is stored only as a salted hash.
- Unlocking is session-scoped; closing the vault re-locks it.
- There is no cloud sync and no password recovery — a forgotten master PIN means the
  vault cannot be decrypted.

## Voice authentication & Extra Features

Voice authentication, Jarvis App Lock (PIN / password / pattern), and the system lock-screen shortcut live under **Settings → EXTRA FEATURES** (`ExtraFeaturesActivity`). Voice authentication stores an optional on-device voiceprint locally and compares it once per app session; it is not a replacement for the device lock screen.

## Voice phone-unlock

“Unlock my phone” never bypasses the lock screen. If no secure lock is set it simply dismisses
the keyguard; otherwise it shows Android's own biometric prompt and you authenticate yourself.

## App icon switching

The launcher-icon picker only toggles the app's own `<activity-alias>` components. It needs no
extra permission and does not touch other apps.

## PC bridge

The PC bridge listens only on the local Wi-Fi network (TCP port **8765**). Do not expose
it to the public internet, port-forward it, or bind it to a public interface. Use it only
on trusted networks.

## Cloud requests

- Cloud LLM calls happen only when the offline brain cannot handle a request **and** the
  device has a validated internet connection.
- `jarvis-backend` rate-limits the Gemini proxy to 50 requests per device per day via KV.
- Vision frames are processed on-device; images are not uploaded by the vision pipeline.
- Do not put secrets in spoken commands — cloud requests may include the transcript.

## Data at rest

- Notes, macros, reminders and settings live in app-private `SharedPreferences`.
- `android:allowBackup="false"` prevents automatic cloud backup of app data.
- The crash reporter stores stack traces locally and shows them on the next launch; it
  contains no user content beyond the exception trace.

## Reporting a vulnerability

Please open a GitHub issue (or contact the maintainer privately for sensitive reports)
with:

1. Steps to reproduce.
2. Device / Android version.
3. The relevant log or stack trace (the built-in crash reporter can copy it).

Do not publish working exploit details before the maintainer has had a chance to respond.
