# JARVIS Android — 0.4.0 build foundation

A privacy-first Android assistant prototype built with Kotlin and Jetpack Compose.

## Included in this foundation
- Dark dashboard, Code Lab and settings screens.
- Locally saved code in app-private storage.
- Locally changeable assistant display name.
- Non-destructive in-app lock screen.
- No Internet or microphone permission in the manifest.
- No multi-device pairing or remote-control functionality.
- GitHub Actions build check for the debug APK.

## Build requirements
- JDK 17
- Android SDK Platform 35
- Gradle 8.9 (the CI workflow provisions this version)
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21

Open the repository in Android Studio and allow Gradle sync. If the Gradle wrapper is not present, Android Studio can use a configured local Gradle installation; the GitHub Actions workflow uses Gradle 8.9 directly.

## Build in CI
The workflow runs `gradle :app:assembleDebug` on pushes to the development branch and pull requests to main. A green workflow is required before calling this build verified.

## Not implemented yet
Voice input/wake phrase, speech output, AI/cloud connection, offline language model, biometric owner authentication, signed self-updates/rollback, syntax highlighting, code execution and APK release signing.

## Security notes
The local lock is only a UI pause, not a security boundary. This app does not request network access and does not execute edited code. Never store passwords or API keys in source files.
