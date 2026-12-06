# AgentStack Client

The Android app that turns **your own phone and SIM** into an SMS gateway for
[AgentStack](https://agenstack.space) — an SMS/OTP service for Bangladesh.

Instead of paying an SMS aggregator per message, this app runs on a spare Android
handset, picks up the messages queued by the AgentStack server, sends them through the
phone's own SIM, and reports the delivery result back.

- **Package:** `com.webry.agentstack`
- **Version:** 2.5 (versionCode 2)
- **Min Android:** 9.0 (API 28) · **targetSdk:** 36
- **Language:** Java 11 · Gradle (Android Gradle Plugin)

---

## How it works

```
AgentStack server  ──FCM push──►  this app  ──SMS via SIM──►  recipient
        ▲                                                        │
        └──────────  delivery status (api/update/sms)  ◄──────────┘
```

1. On first launch you pair the phone with your AgentStack account (device id / QR).
2. The app registers itself with `api/device/connect` — device name, FCM token, Android
   version, and which SIM slots are active.
3. When the server queues an SMS, Firebase Cloud Messaging wakes the app.
4. It pulls the message, sends it with `SmsManager` using the selected SIM, and reports
   the result to `api/update/sms`.
5. A foreground service keeps the connection alive so messages go out even when the app
   is in the background.

## Permissions — and why each one exists

| Permission | Why the app needs it |
|---|---|
| `SEND_SMS` | Send the message through your SIM. This is the core function. |
| `READ_SMS` | Read the outgoing result and delivery report so the server knows the real status. |
| `READ_PHONE_STATE`, `READ_PHONE_NUMBERS` | Detect which SIM slots exist and which operator each belongs to. |
| `CALL_PHONE` | Optional: call a recipient straight from the app (e.g. a failed delivery). |
| `CAMERA` | Scan the pairing QR code from the AgentStack panel. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Keep sending in the background without the system killing the process. |
| `INTERNET`, `ACCESS_WIFI_STATE`, `ACCESS_NETWORK_STATE` | Talk to the AgentStack API and show connection state. |
| `POST_NOTIFICATIONS` | Show send status and keep the service visible. |
| `VIBRATE`, `WAKE_LOCK` | Brief wake-ups to deliver a message, then back to sleep. |
| `com.google.android.c2dm.permission.RECEIVE` | Firebase Cloud Messaging. |

There is **no** access to contacts, photos, files, location, microphone or other apps.

## Privacy

- No analytics, crash reporter, advertising or third-party telemetry SDK is bundled.
- The only data that leaves the phone is what the service needs: recipient number,
  message text, SIM slot and the delivery result — sent **only to the AgentStack server
  you are connected to** (your own server if you self-host).
- The app does not read your personal SMS inbox; `READ_SMS` is used for the send results
  of messages this app itself hands to the SIM.
- Nothing is sold, shared or profiled. The whole pipeline is this repository — read the
  code, it is small (12 Java files).

## Installing the APK (sideload)

Google Play Protect flags apps installed outside the Play Store that send SMS — this app
does exactly that, by design, with your own SIM. You have to switch the scanner off once,
install, and can switch it back on immediately after.

1. Open the **Play Store** app.
2. Tap your **profile picture** (top-right) → **Play Protect**.
3. Tap the **gear icon** (top-right of the Play Protect screen).
4. Turn off **Scan apps with Play Protect** (this also turns off *Improve harmful app
   detection*).
5. Tap **Turn off** and confirm with your PIN, pattern, password or biometrics.
6. Install the APK from <https://agenstack.space/download/agentstack.apk>, then allow
   "install unknown apps" for your browser/file manager when asked.
7. Optional: turn Play Protect scanning back on. The app keeps working.

Only install the APK from **agenstack.space** — a copy from anywhere else is not ours.

## Building it yourself

Requirements: Android Studio (Ladybug or newer), JDK 17, Android SDK 36.

```bash
git clone https://github.com/rabbybhuiyah/Agenstack-Client.git
cd Agenstack-Client
./gradlew assembleDebug        # build/app/outputs/apk/debug/app-debug.apk
```

Or open the folder in Android Studio and press **Run**.

### Release signing

Release signing is **not** stored in this repository. Put your keystore details in
`local.properties` (already gitignored):

```properties
RELEASE_STORE_FILE=/absolute/path/to/your-keystore.jks
RELEASE_STORE_PASSWORD=********
RELEASE_KEY_ALIAS=your-alias
RELEASE_KEY_PASSWORD=********
```

Without those lines the release build falls back to the debug key, so the project still
compiles for anyone who just clones it.

Firebase: the app uses FCM, so a `google-services.json` matching your own Firebase
project is required for push to work. The one in this repo belongs to the production
AgentStack project — use your own for a fork.

## Project layout

```
app/src/main/java/com/webry/agentstack/
├── Activities/     Splash, Dashboard, Connect device (QR), History, Settings, Instructions
├── Services/       BackgroundService (foreground sender), MyFirebaseMessagingService (wake-up)
├── Models/         SmsModel
├── Adapter/        SmsAdapter (history list)
└── Utils/          Constraints (API endpoints), helpers
```

### API endpoints used

| Endpoint | Purpose |
|---|---|
| `api/device/connect` | Register the handset (name, device id, FCM token, SIM slots). |
| `api/device/get` | Check that the device is still recognised. |
| `api/get/sms` | Fetch messages queued for this device. |
| `api/update/sms` | Report the result: sent / delivered / failed. |
| `api/get/sms/by-device` | Message history for this device. |

All calls carry `Authorization: Bearer <api key>`.

## Responsible use

This is a tool for your own business messages — order updates, OTPs, delivery notices —
to people who expect them. Do not use it for unsolicited bulk SMS, and follow the rules of
your mobile operator and the laws of Bangladesh. Abuse gets the device and account
disabled.

## License

No license file yet — copyright the author. Open an issue if you want to reuse the code.
