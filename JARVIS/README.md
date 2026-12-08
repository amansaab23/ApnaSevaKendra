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
- Explicit voice call commands place a call directly using Android CALL_PHONE permission. Explicit SMS send commands submit the SMS directly using Android SEND_SMS permission. If either permission is denied, JARVIS falls back to the system dialer or SMS composer.
- WhatsApp commands open the WhatsApp chat with optional prefilled text; Android does not provide a safe standard intent for silently pressing WhatsApp Send, so the user must review and tap Send.

## First-time setup

1. Install the debug APK on the Android phone.
2. Open JARVIS and paste your Gemini API key.
3. Tap **Securely save API key**. The key stays encrypted on this phone; never share it in chat or commit it to GitHub.
4. Grant microphone, phone-call and SMS permissions. Call/SMS permissions are needed for direct voice actions; if denied, the app falls back to the phone dialer or SMS composer.
5. Tap **Activate Hey Jarvis** while JARVIS is visible. Keep the ongoing JARVIS notification active.
6. Say **Hey Jarvis**, wait for the acknowledgement, then speak your command.
7. Use **Stop JARVIS** to stop the foreground microphone service.

## Phone-action limits

- Phone actions currently require a 10-digit Indian mobile number in the recognized speech. Contact-name lookup is not implemented yet.
- A clear spoken call command with a number starts the call directly after Android CALL_PHONE permission is granted. Check the recognized number carefully; calls may incur charges.
- A clear spoken SMS send command with a number and message submits the SMS directly after Android SEND_SMS permission is granted. Delivery depends on SIM, carrier and network; the app does not guarantee delivery.
- WhatsApp opens the chat using a `wa.me` link with optional prefilled text. It does not read existing incoming messages or send a reply automatically; review the draft and press Send yourself.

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
