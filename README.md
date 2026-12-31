# OmniAgent Android

Kotlin + Jetpack Compose hybrid AI assistant for Android.

## v0.6.0 integration

- Restores hybrid chat UI with local offline fallback and OpenAI-compatible HTTPS chat completions.
- Stores conversation history locally in SQLite (last 500 messages); API keys are session-only and never persisted.
- Bounds model context to a recent conversation window.
- Restores an explicit-approval flow for opening a small allowlist of Android apps.
- Keeps the bounded sequential workflow engine, including retry-before-advance behavior.
- Adds Android CI for unit tests and debug APK assembly.

## Build

Requires JDK 17, Android SDK Platform 35 and Gradle 8.9 or compatible.

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

## Security and limitations

- The cloud API key remains in app memory for the current process/session only. For production, use an authenticated backend proxy or Android Keystore-backed secret handling.
- Device actions are limited to explicit app launches and require confirmation. No root, shell, accessibility automation, message sending, payments, or file deletion is enabled.
- The sequential runner executes only explicitly registered handlers; the chat UI does not expose arbitrary tool execution.
- Local Android SDK build and physical-device testing must pass in CI/device environments before a production release.
