# Voice Call AI

A lightweight, native Android foundation for a two-way live AI voice calling app. The planned conversation experience will use OpenRouter for AI responses and a casual Hindi/Hinglish voice style. Phase 1 provides the Android project, dark home screen, a JUnit sanity test, and an automated debug APK workflow. No API key or calling-service secret is stored in this repository.

## Android configuration

- Package: `com.voicecall.ai`
- Minimum SDK: 26 (Android 8.0)
- Target / compile SDK: 35
- JDK: 17
- Gradle: 8.9

## Build locally

Install JDK 17, Android SDK platform 35, Android Build Tools 35.0.0, and Gradle 8.9. From the project root run:

```bash
gradle --no-daemon testDebugUnitTest assembleDebug
```

The debug APK is created at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Open the project root in Android Studio as an alternative and let Gradle sync before running the `app` configuration.

## GitHub Actions APK

The `Build Debug APK` workflow runs automatically on every push to `main`, or manually from the repository's **Actions** tab using **Run workflow**. It sets up JDK 17, Gradle 8.9, and Android SDK 35; runs `testDebugUnitTest` and `assembleDebug`; then uploads the APK as the `voice-call-ai-debug-apk` artifact.

## Phase 1 scope

The Start Call and Settings buttons are visual placeholders. Voice capture, OpenRouter requests, secure API-key storage, and call/session controls are intentionally deferred to later phases.
