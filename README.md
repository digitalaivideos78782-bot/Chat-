# Voice Call AI

A lightweight native Android app for two-way live AI voice conversations. Android SpeechRecognizer captures Hindi/Indian English speech, OpenRouter generates replies over direct HTTPS, and Android TextToSpeech speaks them aloud. No paid calling API or separate backend server is used.

## Configuration

- Package: `com.voicecall.ai`
- Minimum SDK: 26
- Target / compile SDK: 35
- JDK: 17
- Gradle: 8.9

## Build locally

Install JDK 17, Android SDK platform 35, Android Build Tools 35.0.0, and Gradle 8.9. Run from the repository root:

```bash
gradle --no-daemon clean testDebugUnitTest assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push to `main` and manual `workflow_dispatch` runs unit tests and assembles a debug APK. Download the `voice-call-ai-debug-apk` artifact from the successful run's **Artifacts** section.

## First run on Android

1. Install the debug APK on the device and open **Voice Call AI**.
2. Open **Settings**, enter your OpenRouter API key, select a model (or keep `openrouter/free`), and save.
3. Start a call and grant microphone permission. Speak naturally; the app sends final recognized phrases to OpenRouter and reads responses aloud.
4. Use **Interrupt / Tap to Speak**, **Mute**, and **Speaker / Earpiece** during a call.

Speech recognition availability, language packs, voice quality, and audio routing depend on Android's installed speech/TTS services and device firmware. Enable Hindi/English voice data in Android Text-to-Speech settings if a preferred voice is not installed.

## Safety and scope

API keys remain in EncryptedSharedPreferences. If Android Keystore encryption is unavailable, settings fall back to process memory only and are not written in plaintext. The microphone is used only after the user starts a call and grants permission. The app does not use a foreground service; keep the call screen in the foreground while conversing.
