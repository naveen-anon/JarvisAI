# Jarvis — Termux / Android build guide

Ye guide **Android pe Termux** se project build karne ke liye hai. PC (Linux/Mac) pe bhi almost same commands chalengi (Termux-specific packages hata dena).

> **Note:** Full Android APK build Termux mein heavy hai (SDK + Gradle). Agar possible ho to **PC + Android Studio** prefer karo. Termux route advanced users ke liye hai.

---

## A. Permissions pehle (phone)

1. **Notification access** → Jarvis ON (call announce ke liye)
2. **Display over other apps** → Jarvis (Siri orb)
3. **Battery unrestricted** → Jarvis
4. **All files access** → Jarvis (file share / padho)
5. **Accessibility** → Jarvis (WhatsApp auto-send text, app launch)
6. Mic, Contacts, Phone, SMS — Settings → Phone permissions

---

## B. Termux packages

```bash
pkg update -y && pkg upgrade -y
pkg install -y openjdk-17 git wget unzip proot-distro
```

Optional Ubuntu proot (zyada stable SDK install):

```bash
proot-distro install ubuntu
proot-distro login ubuntu
# ab Ubuntu shell ke andar:
apt update && apt install -y openjdk-17-jdk wget unzip git
```

---

## C. Android SDK (command-line tools)

```bash
mkdir -p $HOME/android-sdk/cmdline-tools
cd $HOME/android-sdk
# Latest commandlinetools zip Google se download karo, extract into cmdline-tools/latest
# Example:
# wget https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
# unzip commandlinetools-linux-*.zip -d cmdline-tools
# mv cmdline-tools/cmdline-tools cmdline-tools/latest

export ANDROID_HOME=$HOME/android-sdk
export PATH=$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools

yes | sdkmanager --licenses
sdkmanager "platform-tools" "platforms;android-34" "build-tools;34.0.0"
```

---

## D. Project setup

```bash
cd ~
# zip extract
unzip JarvisAI-patched.zip -d JarvisAI
cd JarvisAI/JarvisAI-main   # ya jis folder mein build.gradle ho

# Optional secrets (local.properties)
cat > local.properties <<EOF
sdk.dir=$HOME/android-sdk
# GEMINI_API_KEY=your_key_here
# PICOVOICE_ACCESS_KEY=
# ELEVENLABS_API_KEY=
EOF
```

Gradle wrapper se build:

```bash
chmod +x gradlew
./gradlew assembleDebug
```

APK path:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
# ya file manager se sidha install
```

---

## E. Useful voice commands (Hinglish + English)

### Wake
- `Hey Jarvis`

### Calls / messages
- `Pita ji ko call karo`
- `Ashu ko WhatsApp pe message bhejo hello`
- `Whatsapp pe Ashu ko sms kro test message`
- `Telegram pe Rahul ko message bhejo hi`

### File share (NEW)
- `Whatsapp pe Ashu ko file send karo report.pdf`
- `Ashu ko ye apk bhejo myapp.apk`
- `Share photo.jpg on WhatsApp`
- `Send notes.pdf to Rahul on Telegram`

### Call announce (automatic)
- WhatsApp / WA Business / Telegram / Instagram / Snapchat incoming → Jarvis bolta hai  
  `Incoming WhatsApp video call from Ashu.`

### Device
- `Volume up` / `mute`
- `Timer 5 minutes`
- `Open WhatsApp`
- `What did I miss from WhatsApp`
- `Battery kitna hai` (agar offline brain support kare)

### Wake settings
- Settings → Wake Word → **STT Wake Fallback: OFF**
- Sensitivity: **LOW**
- Restart Wake Word

---

## F. Troubleshooting

| Problem | Fix |
|---------|-----|
| False wake | STT fallback OFF, sensitivity LOW, calibrate |
| No call announce | Notification access ON for Jarvis |
| File not found | All files access + exact name with extension |
| Cloud parsing unavailable | Set `GEMINI_API_KEY` in build / local.properties |
| WhatsApp text not auto-sent | Accessibility Service ON |

---

## G. PC quick build (recommended)

```bash
git clone <your-repo>   # or unzip this pack
cd JarvisAI-main
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
# optional keys in local.properties or env
./gradlew assembleDebug
```
