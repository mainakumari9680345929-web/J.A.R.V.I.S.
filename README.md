# JARVIS Android — v0.4.0 development

JARVIS is a privacy-first Android assistant project. This branch is the staged v0.4.0 implementation; it is not yet a finished release APK.

## Current foundation milestone

- Restored a standard Gradle multi-module layout with an `:app` Android application module.
- Preserved the Compose dashboard, local Code Lab and assistant display-name setting.
- Added a baseline Android configuration unit test and GitHub Actions build workflow.
- Kept the original v0.3.0 branch unchanged.
- No paid API, provider key, backend or subscription is required for this foundation milestone.

## Not yet implemented in this milestone

Biometric owner authentication, secure guest separation, voice input/output, hybrid AI provider adapters, local encrypted memory, approved-app automation, website learning, reusable command routines, coding AI, multi-phone pairing and signed updates remain future milestones. The existing media-understanding source is staged outside the Android source set because its former OpenAI-only dependency does not meet the project's free-provider requirement.

## Build

The GitHub Actions workflow installs JDK 17 and Gradle 8.9, then runs:

```bash
gradle :app:testDebugUnitTest :app:assembleDebug
```

For local Android Studio builds, open the repository root with Android Studio and use a compatible JDK 17 / Android SDK Platform 35 installation.

## Privacy and cost

The foundation build does not request microphone, accessibility, or network permissions. It does not send data to a cloud provider. The Code Lab stores files in the app-private directory and does not execute generated code. Future online features must be optional, disclose data sent, and offer a free/offline alternative where practical. Free provider quotas are not guaranteed to be unlimited.

## Release status

This is source code on `feature/jarvis-v0.4.0-full-app`, not a verified final APK. Do not install or describe it as the completed assistant until the full test and device verification process is complete.
