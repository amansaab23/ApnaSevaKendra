# JARVIS Android App

A separate Android-only personal voice assistant project. It is kept under the `JARVIS/` directory and does not replace or modify the existing Apna Seva Kendra app.

## Current build

- Native Android app, package: `com.asglobal.jarvis`
- Voice input through Android SpeechRecognizer.
- Gemini 2.5 Flash text responses over HTTPS.
- Android TextToSpeech replies, selecting Punjabi/Hindi/English voice from the script used in the response when the device has that voice installed.
- Gemini API key is encrypted with AES-GCM using a key held in Android Keystore.
- Debug APK is published as the `JARVIS-debug-apk` artifact after a successful GitHub Actions build.

## Setup

1. Install the debug APK on an Android phone.
2. Open JARVIS and paste your own Gemini API key in the setup field.
3. Tap **Securely save API key**. The key is encrypted on the phone; do not share it in chat or commit it to GitHub.
4. Tap **Speak to JARVIS** and speak. Android's installed speech recognition service must support the language you use.

## Not yet implemented

The phrase **Hey Jarvis** is not yet an active wake word. The foreground microphone service from the earliest scaffold is not a wake-word detector and is intentionally not presented as one. Continuous screen-off wake-word listening requires a dedicated on-device keyword model/runtime, explicit microphone foreground-service permissions and careful Android battery/OS handling. This is a separate next development stage; it must be tested on the target phone before claiming it works.

Speech recognition language availability depends on the Android speech provider and device settings. Text-to-speech requires the corresponding Punjabi/Hindi/English voice data to be installed. Android may restrict microphone foreground services when the app is not visibly started, and force-stop/battery policies can stop background operation.

## Build

GitHub Actions workflow: `.github/workflows/jarvis-android.yml`


The build workflow installs the Android SDK packages through the action's newline-separated package list.

The CI build now installs platform-tools via setup-android and the platform/build-tools separately with sdkmanager.
