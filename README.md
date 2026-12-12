# AI Phone (prototype)

An Android home screen with no icons. You talk or type, and it calls, texts, reads your
messages, sets alarms and opens apps. Claude (via the official Anthropic SDK) decides what to do;
the phone does it with standard Android features.

## What works in this prototype

| Say | What happens |
| --- | --- |
| "Call Mum" | Finds Mum in contacts and calls. Asks which one if several match. |
| "Text Priya I'm running 10 minutes late" | Drafts the text and waits for "send" or a tap before sending. |
| "Send that on WhatsApp instead" | Replies from a recent WhatsApp notification, or opens the chat with the text ready. |
| "Any new messages?" / "Pull up my messages" | Shows recent texts and WhatsApp/Telegram/Signal messages as a card. |
| "Wake me at 6:30" / "Timer for 10 minutes" | Sets the alarm or timer in the clock app. |
| "Open the camera" / "Directions to Tesco" | Opens the app or maps. |
| "Emergency" / "999" | Opens the emergency dialler straight away, without the AI or internet. |
| "Done" | Clears the screen back to blank. |

Safety rules built in: nothing is sent without a yes, calls to numbers not in your contacts need a yes,
and emergency numbers never go through the AI.

## Install without Android Studio

Every push to `main` builds the app on GitHub (Actions tab › latest "Build APK" run › Artifacts › `ai-phone-apk`).

1. Download `ai-phone-apk` (a zip) on the phone, or on a computer and send it to the phone.
2. Open the zip in the Files app and tap `app-debug.apk`.
3. Allow "Install unknown apps" for that app when asked, then Install.
4. Open **AI Phone**, paste your Claude API key, press Save and allow the permissions.

## Run it from Android Studio (for development)

You need: a computer with [Android Studio](https://developer.android.com/studio), an Android phone
(Android 10 or newer) with a SIM, a USB cable, and a Claude API key from https://platform.claude.com.

1. Open this folder in Android Studio (File › Open). Let it sync; accept any suggested Gradle or plugin upgrades.
2. On the phone: Settings › About phone › tap "Build number" 7 times, then turn on Developer options › USB debugging.
3. Plug the phone in, pick it in the device list at the top of Android Studio, and press Run (▶).
4. The app opens on Settings: paste your API key and press Save. Allow microphone, contacts, phone and SMS when asked.
5. Optional: "Allow reading WhatsApp and other notifications" so it can read and reply to chat apps.
6. To make it the home screen: press the phone's Home button and choose **AI Phone**, or Settings › "Choose home screen".
   Switch back the same way at any time.

Press and hold the clock to open Settings again.

## How it's built

```
app/src/main/java/com/aiphone/launcher/
  MainActivity.kt          home screen activity, permissions, voice button
  AssistantViewModel.kt    conversation state, yes/no confirmations, emergency shortcut
  brain/Brain.kt           Claude tool loop (manual, so risky steps can wait for approval)
  brain/PhoneActions.kt    what the AI is allowed to do (no Android types: testable on a PC)
  actions/AndroidPhoneActions.kt  calls, SMS, contacts, alarms, apps, maps
  actions/NotificationReader.kt   reads and replies to chat app notifications
  voice/VoiceInput.kt, Speaker.kt speech to text and text to speech (phone's own services)
  ui/HomeScreen.kt, SettingsScreen.kt  Jetpack Compose screens
```

Model: `claude-opus-5-5` at low effort by default, with server-side refusal fallbacks switched on
(`fallbacks: "default"`). Change the model in Settings; `claude-haiku-5-5` is faster and much cheaper.

## Known limits (prototype)

- The API key is stored on the phone. Before release, move calls behind your own server.
- Google Play requires a declaration for SMS and call permissions (normally by becoming the default SMS/phone app).
  This build is for sideloading and testing only.
- Voice uses the phone's built-in speech recognition, so accuracy and speed depend on the phone.
- WhatsApp numbers starting with 0 are assumed to be UK numbers.
