# JARVIS Android — 0.4.0 build foundation

A privacy-first Android assistant prototype built with Kotlin and Jetpack Compose.

## Included in this foundation
- Dark dashboard, Code Lab and settings screens.
- Locally saved code in app-private storage.
- Locally changeable assistant display name.
- Tap-to-start speech input and Android text-to-speech replies.
- Basic offline command responses for time, date, greetings, and help.
- Private local notes with add/delete controls.
- Non-destructive in-app lock screen.
- Microphone permission is requested only when the user taps the voice control; no always-on listening.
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
Always-on wake phrase, advanced AI/cloud connection, offline language model, biometric owner authentication, signed self-updates/rollback, syntax highlighting, code execution, photo/video understanding and editing, and APK release signing.

## Security notes
The local lock is only a UI pause, not a security boundary. This app does not request network access and does not execute edited code. Never store passwords or API keys in source files.


## Offline AI brain foundation

The Assistant screen now routes messages through a modular local brain:
- Intent classification for supported time/date, greeting, identity, help, thanks, and repeat requests.
- Confidence labels and a conservative unknown-answer fallback rather than pretending to know.
- Short session context held in RAM only; it is discarded when the app process ends.
- An `AiProvider` interface is defined for a future explicitly enabled AI service, but no provider, network request, or API key is configured.
- The current brain is deterministic offline logic, not a generative model or human-like consciousness.


## Safe local tool router

The Assistant can route a small allow-listed set of navigation requests:
- "Open notes", "open code lab", "open settings", "open assistant", and "go home".
- The router returns typed outcomes (navigation, confirmation-required, or no match).
- The "lock app" voice/text request does not lock automatically; the user must tap the visible Lock control.
- The router does not execute arbitrary code, shell commands, URLs, or external Android intents.


## Plugin Center

The app now includes a **Plugins** screen in the main navigation. It lists the built-in Offline Brain, Tool Router, and Voice modules, and clearly marks planned integrations (Web Search, Advanced AI, Photo Understanding, and Video Tools) as not connected. This first version is an inventory only: it does not download plugin code, connect accounts, request extra permissions, or imply that future integrations are already available.
