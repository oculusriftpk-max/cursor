# Personal Backup Monitor

An Android app that monitors your own phone's call log, SMS messages, and new photos/videos, then sends email alerts to you.

**This is a personal backup tool for your own device only.**

## Features

- 📞 **Call Log Monitoring** — Logs new calls (number, type, duration, time) and emails a summary every minute
- 💬 **SMS Monitoring** — Catches incoming SMS in real time and emails the content
- 📷 **Media Monitoring** — Detects new photos/videos and emails them as attachments (up to 20 MB)
- 🔄 **Foreground Service** — Keeps running in the background with a visible notification
- 🔁 **Boot Persistence** — Automatically restarts after device reboot
- ⚙️ **Configurable** — Toggle each monitor on/off, configure any SMTP email provider

## Important Limitations

- **No call audio recording** — Android 10+ blocks call recording. Only metadata (number, time, duration, type) is captured.
- **SMS permission** — Google Play bans `READ_SMS`/`RECEIVE_SMS` for most apps. This app must be **sideloaded** (installed from APK), not from the Play Store.
- **No stealth camera** — The app does NOT take photos/videos. It watches for new files in your gallery and backs them up.
- **Email size limit** — Files over 20 MB are noted but not attached.

## Setup

### 1. Create a Gmail App Password

1. Go to [Google Account Security](https://myaccount.google.com/security)
2. Enable **2-Step Verification** if not already on
3. Go to **App Passwords** (search "app passwords" in account settings)
4. Create a new app password — copy the 16-character code
5. Use this as the password in the app (NOT your regular Gmail password)

### 2. Build the APK

```bash
# Clone this repo
git clone <repo-url>
cd PersonalBackupMonitor

# Build debug APK
./gradlew assembleDebug

# APK will be at: app/build/outputs/apk/debug/app-debug.apk
```

### 3. Install on Your Phone

1. Transfer the APK to your phone
2. Enable "Install from unknown sources" in Settings → Security
3. Open the APK and install
4. Grant all requested permissions (call log, SMS, media, notifications)

### 4. Configure the App

1. Enter your Gmail address as "Sender Email"
2. Enter the App Password (from step 1)
3. Enter the email address where you want to receive alerts
4. Tap "Send Test Email" to verify it works
5. Tap "Start Monitoring"

## Project Structure

```
app/src/main/java/com/personalbackup/monitor/
├── MonitorApp.kt              # Application class, notification channel
├── ui/
│   └── MainActivity.kt        # Settings UI, permissions, service control
├── services/
│   └── MonitorService.kt      # Foreground service: call polling + media observer
├── receivers/
│   ├── SmsReceiver.kt         # Broadcast receiver for incoming SMS
│   └── BootReceiver.kt        # Restarts service after reboot
└── utils/
    ├── PrefsManager.kt        # SharedPreferences wrapper
    ├── EmailSender.kt         # SMTP email sender (supports attachments)
    ├── CallLogReader.kt       # Reads call log entries
    └── MediaObserver.kt       # ContentObserver for new photos/videos
```

## Non-Gmail SMTP

The app works with any SMTP provider. Change the host and port:

| Provider       | Host                | Port |
|---------------|---------------------|------|
| Gmail          | smtp.gmail.com      | 587  |
| Outlook/Hotmail| smtp-mail.outlook.com | 587 |
| Yahoo          | smtp.mail.yahoo.com | 587  |

## License

MIT — for personal use on your own device.
