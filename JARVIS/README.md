# JARVIS Android App

A separate Android-only personal voice assistant project. It is kept under the `JARVIS/` directory and does not replace or modify the existing Apna Seva Kendra app.

## Current implementation

- Native Android app, package: `com.asglobal.jarvis`.
- Local "Hey Jarvis" wake-word detection using the Android openWakeWord port and its bundled HEY_JARVIS model.
- Wake-word detection is performed on-device; the wake-word audio is not sent to Gemini.
- A microphone foreground service keeps the detector active after the user explicitly starts it from the app.
- After the wake phrase, Android SpeechRecognizer captures one spoken command, Gemini 2.5 Flash generates a response, and Android TextToSpeech reads it aloud.
- Supports Punjabi (Gurmukhi), Hindi and English response scripts; speech recognition language availability depends on the Android speech provider.
- Gemini API key is encrypted with AES-GCM using a key held by Android Keystore.
- Confirmed phone actions: opens the system dialer for a phone number, opens an SMS composer, or opens a WhatsApp chat with an optional prefilled message. JARVIS never presses Call or Send for you.

## First-time setup

1. Install the debug APK on the Android phone.
2. Open JARVIS and paste your Gemini API key.
3. Tap **Securely save API key**. The key stays encrypted on this phone; never share it in chat or commit it to GitHub.
4. Grant microphone permission.
5. Tap **Activate Hey Jarvis** while JARVIS is visible. Keep the ongoing JARVIS notification active.
6. Say **Hey Jarvis**, wait for the acknowledgement, then speak your command.
7. Use **Stop JARVIS** to stop the foreground microphone service.

## Phone-action limits

- Phone actions currently require a 10-digit Indian mobile number in the recognized speech. Contact-name lookup is not implemented yet.
- WhatsApp handoff opens the chat using a `wa.me` link. It does not read existing incoming messages or send a reply automatically; review the draft and press Send yourself.
- Calls open the Android dialer only. Review the number and press Call yourself.

## Important Android limitations

- Android requires the microphone foreground service to be started while the app is visible and microphone permission is granted. Do not expect it to start itself after a force-stop or reboot.
- Screen-off listening is intended to continue while the foreground service remains active, but must be verified on the target phone. Battery optimization, OEM power management, Android updates, and microphone privacy controls may stop or suspend it.
- Speech recognition requires a compatible Android speech provider and internet may be required by that provider. Punjabi/Hindi/English auto-detection is not guaranteed on every phone.
- Punjabi/Hindi text-to-speech voices must be installed in Android settings for spoken replies in those languages.
- This is a debug/testing build. It has not yet been device-tested on the target Motorola phone. Do not treat background reliability as verified until a real screen-off test is completed.

## Wake-word model licence

The Android wrapper code is Apache-2.0, but its bundled openWakeWord pretrained models are licensed CC BY-NC-SA 4.0. This model is suitable only for non-commercial personal testing under that licence; do not redistribute or use it commercially without replacing it with a model whose licence permits that use.

## Build

GitHub Actions workflow: `.github/workflows/jarvis-android.yml`.
