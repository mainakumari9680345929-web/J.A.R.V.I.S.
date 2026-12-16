# JARVIS Android — 0.4.0 build foundation

A privacy-first Android assistant prototype built with Kotlin and Jetpack Compose.

## Included in this foundation\n- AndroidX BiometricPrompt owner gate on app launch and manual lock, using strong biometrics or the device PIN/pattern/password. No personal screens are shown until authentication succeeds.
- Dark dashboard, Code Lab and settings screens.
- Locally saved code in app-private storage.
- Locally changeable assistant display name.
- Tap-to-start speech input and Android text-to-speech replies.
- Basic offline command responses for time, date, greetings, and help.
- Private local notes with add/delete controls.
- Non-destructive in-app lock screen.
- Microphone permission is requested only when the user taps the voice control; no always-on listening.
- No multi-device pairing or remote-control functionality.
- User-triggered web search screen that hands queries to the phone browser; no in-app page scraping or background search.\n- GitHub Actions build check for the debug APK.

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
The app now gates its private screens behind AndroidX BiometricPrompt using a strong biometric or the configured device credential. This is an additional app-level gate, not a guarantee against device compromise; keep Android updated and use a strong screen lock. This app does not request network access and does not execute edited code. Never store passwords or API keys in source files.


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

The app includes a **Plugins** screen and a **Web Search** screen. Web Search opens the user-entered query in the phone browser only after the user taps Search; voice commands such as “search web for …” fill the query but do not submit it automatically. The app does not scrape browser pages, upload notes, or request network permission for this browser handoff. Advanced AI, Photo Understanding, and Video Tools remain not connected.
