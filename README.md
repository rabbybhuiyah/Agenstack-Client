# Agenstack Client

The Android app that turns **your own phone and SIM** into an SMS gateway for
[Agenstack](https://agenstack.space) — an SMS/OTP service for Bangladesh.

Instead of paying an SMS aggregator per message, this app runs on a spare Android
handset, picks up the messages queued by the Agenstack server, sends them through the
phone's own SIM, and reports the delivery result back.

- **Package:** `com.webry.agentstack`
- **Version:** 2.6 (versionCode 3)
- **Min Android:** 9.0 (API 28) · **targetSdk:** 36
- **Language:** Java 11 · Gradle (Android Gradle Plugin)

---

## How it works

```
Agenstack server ──push: "look now"──► this app ──signed request──► server
                                          │  ◄── one signed text ──────┘
                                          └── SMS via SIM ──► recipient
server ◄── accepted / sent / delivered / failed (signed) ── this app
```

1. The founder logs in at agenstack.space, opens "আপনার ফোন যুক্ত করুন" and makes a code. It
   works once, for ten minutes. The app scans the QR, or the code is typed.
2. The app makes a key pair in Android Keystore. The private half cannot be read or copied, not
   even by the app. Only the public half goes to the server. No API key is stored on the phone.
3. The founder compares six characters on the phone and in the panel, confirms the phone, and
   proves the SIM with one check SMS to their own number.
4. When a text waits, Firebase wakes the app. The push has no number or text in it. The app
   asks the server with a signed request and gets one text at a time.
5. The app sends a text only if the server signed it, it is for this phone, it is not expired,
   and this phone never handled it before. It writes the ID down **before** sending, so the same
   text is never sent twice.
6. Results are saved on the phone and reported until the server has them. Only the report is
   repeated, never the SMS. "Delivered" is reported only when the operator says so.

There is no service that runs all the time. The app also looks in about once an hour in case a
push was lost.

Phones that were connected to version 2.5 with a QR from the admin panel keep working the old
way after the update, with the endpoints listed below. They do not need to connect again.

## Permissions — and why each one exists

| Permission | Why the app needs it |
|---|---|
| `SEND_SMS` | Send the message through your SIM. This is the core function. |
| `READ_PHONE_STATE` | Find the SIMs and their operators. |
| `CAMERA` | Scan the QR code when connecting. |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Talk to the server. |
| `POST_NOTIFICATIONS`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `com.google.android.c2dm.permission.RECEIVE` | Added by Google's Firebase and WorkManager libraries for push messages and for trying again later. |

The app does not ask to read your SMS, make calls or see your phone number.

There is **no** access to contacts, photos, files, location, microphone or other apps.

## Privacy

- No analytics, crash reporter, advertising or third-party telemetry SDK is bundled.
- The only data that leaves the phone is what the service needs: recipient number,
  message text, SIM slot, the delivery result, and the phone's model, Android version, operator
  names and Firebase push address — sent **only to the Agenstack server**.
- The app cannot read your SMS inbox. It does not ask for that permission.
- The phone keeps the last texts it sent for seven days, without the words and with the middle
  of each number hidden. Nothing is copied to a backup.
- Nothing is sold, shared or profiled. The whole pipeline is this repository.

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

Requirements: Android Studio (Meerkat or newer), Android SDK 36.

```bash
git clone https://github.com/rabbybhuiyah/Agenstack-Client.git
cd Agenstack-Client
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # the tests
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

On Windows write the path with `/`, for example `C:/keys/release.jks`. Without those lines the
release build is left **unsigned**, so an APK with the wrong key cannot be published by accident.
The debug build works for anyone who clones the project.

Firebase: the app uses FCM, so a `google-services.json` matching your own Firebase
project is required for push to work. The one in this repo belongs to the production
Agenstack project — use your own for a fork, and change `SERVER` in `Gateway/Protocol.java`.

## Project layout

```
app/src/main/java/com/webry/agentstack/
├── Gateway/        Phone key, signed requests, checking and sending texts, saved results
├── Activities/     Splash, Instructions, Connect, Gateway (connected phone);
│                   Dashboard, History, Settings (phones connected the old way)
├── Services/       BackgroundService (receives the push)
├── Models/, Adapter/   History list (old way)
└── Utils/          Endpoints (old way)
```

### API endpoints used

All `POST` under `api/gateway/v1`, signed with the phone's key:

| Endpoint | Purpose |
|---|---|
| `enroll` | Connect with a one-time code. |
| `heartbeat` | Tell the server the push address, SIMs, permission and version. |
| `jobs/next` | Get the next text, signed by the server. |
| `jobs/{id}/report` | Report accepted, sent, delivered or failed with a reason. |

The old way, for phones connected before 2.6: `api/device/connect`, `api/device/get`,
`api/get/sms`, `api/update/sms`, `api/get/sms/by-device`.

These carry `Authorization: Bearer <api key>`.

## Responsible use

This is a tool for your own business messages — order updates, OTPs, delivery notices —
to people who expect them. Do not use it for unsolicited bulk SMS, and follow the rules of
your mobile operator and the laws of Bangladesh. Abuse gets the device and account
disabled.

## License

No license file yet — copyright the author. Open an issue if you want to reuse the code.
