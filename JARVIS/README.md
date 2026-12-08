# JARVIS Android

Standalone Android project for the JARVIS voice assistant. It is isolated under `JARVIS/` and does not modify the existing Apna Seva Kendra app.

## Current starter scope
- Android app ID: `com.asglobal.jarvis`
- Voice input using Android SpeechRecognizer (device language/service availability applies)
- Spoken response using Android TextToSpeech
- On-device API-key entry UI; do not commit API keys to source control
- Foreground microphone service scaffold

## Not implemented yet
- The custom "Hey Jarvis" wake-word model/detector
- Gemini network request and response handling
- Reliable Punjabi/Hindi/English auto language selection
- Background wake-word detection while the screen is off

The foreground service currently displays a notification only. It does not continuously listen for or detect "Hey Jarvis". Android requires runtime microphone permission and imposes background microphone restrictions.

## Build
Open this folder as an Android Gradle project, or run the repository workflow **Build JARVIS APK**.
