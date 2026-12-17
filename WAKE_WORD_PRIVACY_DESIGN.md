# Optional Hi JARVIS Wake-Word Mode — Safety Design

Status: design and implementation gate only. Continuous wake-word detection is NOT enabled by this document.

## User-approved behavior
- Wake-word mode is opt-in and OFF by default.
- The owner must unlock JARVIS with the separate JARVIS PIN, open Voice Settings, and explicitly enable it.
- A persistent Android foreground-service notification must say that the microphone is active and provide a one-tap Stop action.
- The service must stop when the owner disables it, taps Stop, revokes microphone permission, or the OS stops the service.
- No microphone capture or wake-word processing while the feature is OFF.
- No hidden boot auto-start. After reboot, the owner must unlock JARVIS and enable the feature again.
- Do not expose private notes, notifications, messages, API keys, or conversation history from the lock screen.

## Locked-screen response policy
When the wake engine detects the exact wake phrase, JARVIS may give a short, non-sensitive greeting/status response. Basic time/date/battery answers may be supported only after an explicit user setting. Any other request must be rejected with a generic unlock-JARVIS response. No cloud AI, web search, app launching, device setting changes, or private data access while locked.

## Required architecture before activation
1. A dedicated on-device wake-word engine with a documented license and model provenance. Do not use Android's general-purpose cloud speech recognizer as an always-on wake-word detector.
2. Keep wake-word inference local. Audio buffers must be short-lived and discarded immediately after inference; never save or upload raw microphone audio.
3. A foreground service started only from a visible, authenticated user action. On Android versions that require it, request notification permission and declare the microphone foreground-service permission/type.
4. A persistent notification with clear microphone-active wording and a Stop action. The UI must also show enabled/disabled state and last service status.
5. Store the opt-in preference locally. Permission denial, service failure, or missing model must leave the feature OFF and show a clear explanation.
6. Wake detection only triggers the greeting/locked-screen policy. It must not authorize the user or bypass the JARVIS PIN.
7. Rate-limit wake responses and provide sensitivity/false-trigger controls only if supported by the selected engine.

## Android platform and privacy constraints
- Android background microphone and foreground-service rules vary by OS version and device vendor. A foreground service does not guarantee uninterrupted operation or bypass battery restrictions.
- A visible notification is mandatory for this feature; never attempt stealth microphone operation.
- Do not request unrelated permissions (contacts, SMS, accessibility, device admin, or notification access).
- Do not add boot auto-start for microphone capture.
- Do not claim that voice recognition proves the speaker is the owner. Voice is not authentication.
- Respect microphone permission revocation and Android privacy indicators.

## Release gates
Do not expose an Enable switch that starts listening until all are true:
- An offline wake-word engine/model is selected, licensed, bundled or safely provisioned, and verified.
- Manifest permissions and service type are correct for the app's target SDK.
- Start/stop lifecycle, notification Stop action, lock-screen restrictions, permission denial, reboot, process death, and battery behavior are tested on a real Android device.
- Automated tests cover OFF-by-default and no-start-without-owner-action.
- A debug build succeeds and the resulting APK is installed and manually tested.

## Current implementation status
The current app uses tap-to-start Android speech recognition and TextToSpeech. This repository snapshot does not yet include a dedicated offline wake-word model/engine or a microphone foreground service. Therefore always-listening Hi JARVIS is not implemented and must remain unavailable until the release gates above are met.