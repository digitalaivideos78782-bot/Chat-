# Voice Call AI

A lightweight, native Android foundation for a two-way live AI voice calling app. The planned conversation experience uses OpenRouter for AI responses and a casual Hindi/Hinglish voice style. The app talks directly to OpenRouter over HTTPS; no separate backend server or paid calling API is used.

## Android configuration

- Package: `com.voicecall.ai`
- Minimum SDK: 26
- Target / compile SDK: 35
- JDK: 17
- Gradle: 8.9

## Build locally

Install JDK 17, Android SDK platform 35, Android Build Tools 35.0.0, and Gradle 8.9. From the project root run:

```bash
gradle --no-daemon testDebugUnitTest assembleDebug
```

The debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions APK

The `Build Debug APK` workflow runs on every push to `main`, or manually from the repository's **Actions** tab using **Run workflow**. It runs `testDebugUnitTest` and `assembleDebug`, then uploads the APK as the `voice-call-ai-debug-apk` artifact.

## Phase 2

- OpenRouter chat-completions and free-model listing use direct OkHttp HTTPS requests with a 25-second timeout.
- HTTP 401, 402, and 429 responses automatically retry with the optional backup key.
- API keys and app preferences use AndroidX EncryptedSharedPreferences. If encrypted storage cannot be initialized, the app uses session-only memory storage; it never falls back to plaintext key storage.
- Conversation history is limited to the latest 10 turns.
- The Settings screen configures credentials, model, names, language, persona, and future TTS speed/pitch preferences.

Speech recognition, speech synthesis, and the live voice-call loop are intentionally deferred to Phase 3. No API key or secret is committed to this repository.
