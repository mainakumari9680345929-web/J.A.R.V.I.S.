# JARVIS — Complete Project Specification

**Project target:** Personal AI assistant for Android, initially targeting the user's Motorola Edge 60 Fusion.  
**Current source baseline:** prototype 0.2.0 (Kotlin + Jetpack Compose).  
**Status note:** This document records the complete requested product scope. It does not mean every feature is already implemented. See the implementation status at the end.

## 1. Core purpose and interaction

JARVIS is a personal assistant with a futuristic interface, voice and touch interaction, online and offline operation, learning/teaching support, coding tools, and creative editing tools.

Requested core interactions:
- Voice conversations with spoken responses.
- Optional wake phrase such as “Hey JARVIS” and an on-screen button; the owner can enable or disable voice activation.
- Text/chat interaction as an alternative to voice.
- Launch supported apps, manage reminders, answer questions, and help search the web when online.
- Clearly indicate whether a task is running locally or requires an online service.

## 2. Adaptive learning and “consciousness” request

The user wants JARVIS to feel like an intelligent, adaptive assistant that can learn things the user teaches it and become more useful over time.

Design this as transparent adaptive behaviour, not a claim of sentience or genuine consciousness:
- Remember only user-approved preferences, instructions, project context, and learning notes.
- Let the owner review, correct, export, and delete stored assistant memories.
- Explain uncertainty and distinguish facts from guesses.
- Do not claim to have feelings, independent awareness, or consciousness.
- Do not silently train on private user data or share learning data with external services.

## 3. Online and offline modes

Both modes are required.

**Offline mode:**
- Basic device-side commands and local assistant interface.
- Access to locally saved notes, code snippets, and approved project data.
- Basic coding explanations/templates and other small local functions.
- No internet connection required for these local features.
- Optional small on-device language model only if device storage, RAM, battery, and performance allow it; it must be optional and removable.

**Online mode:**
- Advanced AI assistance and web search when the owner requests or enables it.
- Before sending private text, code, images, files, or other personal data to an online AI/service, show what will be sent and obtain explicit permission.
- Do not automatically upload conversations, files, telemetry containing private content, or learned memories.

## 4. Owner-only security and guest mode

- Personal JARVIS data and owner features are available only after owner authentication.
- Use Android BiometricPrompt (fingerprint/biometric where supported) with Android device credential/PIN as fallback for sensitive operations.
- Voice recognition may be an optional convenience signal, but must never be the only security factor because voices can be imitated or recorded.
- Guest mode must keep private notes, memories, conversations, code, and settings locked.
- Use Android application sandboxing, encrypted local storage, secure key storage, least-privilege permissions, and no hard-coded API secrets.
- Request microphone, camera, files/media, network, and other permissions only when a feature needs them.
- Never give another app or AI access to JARVIS data without the owner's explicit approval.
- Do not interfere with, hack, bypass, or attempt to control other apps, devices, or security boundaries.
- No app can promise to be impossible to hack. State realistic limits and rely on Android security updates and safe engineering.

## 5. Safe lock / “self-destruct” behaviour

The user's “self-destruct” request means a harmless JARVIS-only safety action:
- Immediately lock/deactivate JARVIS and its personal features.
- Clear temporary session state where appropriate.
- Require owner authentication to re-enable personal features.
- It must never damage the phone, factory-reset it, erase Android data, delete personal files, or sabotage another app/device.
- Provide a clear confirmation/status message and a recovery path for the owner.

## 6. Controlled self-upgrade system

JARVIS may prepare or apply its own software upgrades only when the owner explicitly commands it.

Required update workflow:
1. Explain the proposed changes and affected permissions/data.
2. Obtain owner approval before downloading or installing.
3. Verify update origin and cryptographic signature.
4. Inspect changes and run tests in an isolated test environment where feasible.
5. Run security, privacy, compatibility, and regression checks.
6. Report test results and known limitations before installation.
7. Refuse installation if critical security, data-protection, signature, or compatibility checks fail.
8. Preserve a known-good version and provide rollback where Android's package/update model permits it.
9. Verify the installed version after update and report success/failure.

No silent self-modification, permission escalation, or disabling of security controls.

## 7. Coding assistant and Code Lab

The assistant should help the owner:
- Generate code from natural-language instructions.
- Explain code and programming concepts.
- Find bugs and suggest fixes.
- Refactor and improve code.
- Create and edit projects, with approval before modifying project files.
- Support Python, Java, Kotlin, C++, JavaScript, HTML, and CSS at minimum.
- Provide offline templates/snippets and basic local help; use online AI for advanced help only with permission to send the relevant content.
- Show code changes before applying them.
- Never run generated code automatically. Require explicit approval and use a restricted/sandboxed environment with resource limits if code execution is added.

## 8. Learning with photos and videos

When asked, JARVIS should:
- Explain user-provided photos, diagrams, screenshots, charts, and educational images.
- Help find or use educational videos when online access is enabled.
- Summarize video content when the video or a transcript is available and the owner has permission to use it.
- Explain difficult topics step by step and create visual study notes/diagrams.
- Be clear when it cannot inspect a video directly and needs a link, file, or transcript.
- Ask before uploading a private photo/video to an online service.

## 9. Editing studio

Requested creative and productivity assistance:
- Photo/image editing and creation.
- Video editing assistance.
- Text and document editing.
- Help plan edits, apply approved changes, and preview results before overwriting originals.
- Keep originals unchanged by default; create a separate edited copy unless the owner explicitly chooses otherwise.

## 10. User interface and device constraints

- Futuristic JARVIS-style interface, but simple and usable.
- Voice and touch controls.
- Lightweight design and minimal storage use.
- Cloud AI online; local commands offline; optional on-device model only if practical.
- Initial target device: Motorola Edge 60 Fusion. Previously supplied device information: 8 GB physical RAM plus 4 GB RAM Boost (virtual memory, not equivalent to physical RAM); approximately 63 GB storage used. Total capacity was not confirmed.
- Measure actual app size, memory, battery use, and performance on the target phone before deciding whether to bundle a local model.

## 12. Privacy defaults

- Private by default; local-first where practical.
- No sharing with another AI or app unless the owner explicitly approves the specific data and destination.
- No automatic cloud uploads of personal conversations, images, code, or memories.
- Explain what information leaves the device before online requests or device sync.
- Encrypt sensitive local data and network transfers.
- Keep an audit/history of sensitive actions, with owner controls to clear it.

## 13. Customizable assistant name

The owner can rename the assistant on request (for example, “Change your name to NOVA”):
- Update the displayed name and future assistant introductions.
- Persist the chosen name locally across app restarts.
- Preserve projects, settings, and stored learning data when renamed.
- When voice support is added, update the configured wake phrase/name recognition.
- Require owner authorization for identity-setting changes in the production security implementation.
- A rename changes the assistant's label/persona configuration; it does not create consciousness or change the underlying AI model.

## 14. Development and release requirements

- Build with supported Android SDK/Android Studio toolchain.
- Test on emulator and the actual Motorola device.
- Add automated unit/UI tests for authentication gates, guest isolation, local storage, permission prompts, lock/recovery, and update verification.
- Do not label a feature “implemented” until code exists and its tests pass.
- A source ZIP is not an APK; provide a separately built and tested APK only after a successful build.

## 15. Current implementation status (prototype 0.3.0)

**Present in the current source (voice/notes additions are prototype-level and require device testing):**
- JARVIS-style Compose dashboard.
- Basic Code Lab with editable code, language selection/templates, and local save to app-private storage.
- Safe in-app lock screen/state (prototype only; not a security boundary).
- Customizable assistant display name in Settings, persisted locally using app preferences.
- Tap-to-start speech recognition using the Android speech recognition service, with an explicit microphone permission request.
- Text-to-speech replies using Android's installed speech engine.
- Basic offline command responses for time, date, greetings, identity, and help.
- Private notes with local add/delete and app-private preference storage.
- No network permission; microphone permission is requested only for tap-to-start voice input. Web search is handed to the browser after an explicit tap.

**Added in the current development branch (prototype brain, tool routing, and authentication gate):**\n- App launch and manual lock now require AndroidX BiometricPrompt authentication using a strong biometric or device credential. This is an app-level gate, not an absolute security guarantee.
- Allow-listed local tool router for navigation to Home, Assistant, Notes, Code Lab, Web Search, and Settings.\n- Web Search screen: explicit user-triggered handoff to a Google HTTPS search page in the external browser; voice phrases can prefill but do not submit a query.
- Typed routing outcomes and a confirmation-required response for the app-lock request; no sensitive action is silently executed.
- No arbitrary code, shell, URL, or external intent execution through the router.
- Modular offline brain with intent classification, confidence labels, conservative unknown-answer handling, and repeat-last-reply support.
- Short conversation session context held in RAM only; it is not persisted or uploaded.
- Provider interface for a future owner-approved AI service; no cloud provider or network connection is currently configured.

**Not yet implemented:**
- External plugin installation/connection, plugin permission manager, and runtime execution; the current Plugins screen is an inventory only.
- Voice-command name changes and wake-phrase updates (display-name setting exists; voice is not implemented).
- Secure guest isolation and encrypted storage for all sensitive local content. The biometric/device-credential app gate is implemented, but requires testing on the target phone.
- Always-on wake phrase or background listening.
- Online AI integration or offline AI model. Browser-based web search is now implemented as an explicit handoff; JARVIS does not read or summarize browser results.
- Generative AI model integration (cloud or on-device), semantic understanding beyond the small intent set, and owner-controlled persistent memory/adaptive learning.
- Photo/video understanding and educational video workflows.
- Photo/video/document editing tools.
- Real code generation/debugging AI, syntax highlighting, compiler, or sandboxed execution.

- Signed self-updates, isolated update testing, compatibility checks, and rollback.
- Production-grade encryption/key management and audit controls.

**Important:** The current app is an early prototype. The complete list above is the intended project specification, not a statement that every feature is already built or tested.
