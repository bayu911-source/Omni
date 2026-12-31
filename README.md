# OmniAgent Android

OmniAgent is a Kotlin and Jetpack Compose Android agent foundation. Version 0.5.0 introduces a bounded sequential task runtime with explicit approval gates.

## v0.5.0

- Sequential workflow state machine with run and step status tracking.
- Approval-gated steps pause before invoking handlers.
- Rejected approvals cancel the run without executing protected handlers.
- Unknown tools fail closed; retries are bounded to 1–3 attempts.
- Enforces unique step identifiers and a configurable maximum step count.
- Unit tests cover sequencing, approval, rejection, unknown tools, and plan limits.
- GitHub Actions runs unit tests and builds a debug APK.

This is a constrained execution framework, not unrestricted autonomy. Only explicitly registered handlers can execute. Do not register payment, messaging, deletion, shell/root, or arbitrary UI automation without additional security review and explicit consent controls.

## Build

Requires JDK 17, Android SDK Platform 35, and Gradle 8.9.

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

Production work remains: device testing, authenticated backend proxy for cloud model credentials, release signing, privacy/security review, and crash reporting.
