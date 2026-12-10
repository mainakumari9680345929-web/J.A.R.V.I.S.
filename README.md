# JARVIS Android Project — prototype 0.3.0

This is an Android Studio source project for a privacy-first personal-assistant prototype.

## Included
- Dark JARVIS-inspired Compose interface
- Home dashboard and Code Lab
- Editable code area with language starter templates
- Save code to the app's private internal storage
- Safe in-app lock action; it does not erase or damage phone data
- Settings page to rename the assistant; name is saved locally and survives app restarts
- No Internet or microphone permission in this prototype

## Not implemented yet
- Voice input, wake phrase, speech output
- Online AI connection or internet search
- Offline language model
- Real owner authentication with Android BiometricPrompt
- Secure guest/owner separation
- Signed self-updates, isolated update testing, compatibility checks and rollback
- Syntax highlighting, project tree, compiler or code execution

The interface's local lock is only a prototype and is not a security boundary. Do not store secrets in this prototype.

## Build
1. Install Android Studio (current stable), JDK 17, and Android SDK Platform 35.
2. Open this folder in Android Studio.
3. Allow Gradle sync to finish.
4. Connect an Android phone with USB debugging enabled, or start an emulator.
5. Select **Run**.

To create an APK: **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

## Device compatibility
The app uses minSdk 26 (Android 8.0+) and targets SDK 35. Actual performance on a Motorola Edge 60 Fusion must be tested on the device.

## Privacy and safety design
- No network permission is declared, so this prototype cannot send code or personal data to a cloud AI.
- Saved code is stored in the app's private files directory.
- The app does not execute code.
- The lock action only changes the app's visible state; it does not wipe files or lock the Android device.

This is source code, not a compiled or tested APK. Build and test it in Android Studio before installing it.
