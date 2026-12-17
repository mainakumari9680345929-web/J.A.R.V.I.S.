# JARVIS Owner-Authorized Self-Update Plan

Status: design only — automatic downloading and installation are NOT implemented.

## Goal
Allow the owner to request an update check for the JARVIS app and its supported feature modules, inspect the proposed changes, and approve each installation explicitly.

## Required owner-controlled flow
1. The owner opens Settings > Updates and taps Check for updates. No background polling or silent update checks.
2. JARVIS reads release metadata only from the configured official JARVIS GitHub Releases location.
3. Before any download, show the installed version, candidate version, release notes, changed features, requested permissions, minimum Android version, download size, and signing identity.
4. The owner chooses Download. Downloading must not install or execute the package.
5. Verify the APK's package ID, version, signer certificate against a pinned trusted release certificate, and SHA-256 digest from authenticated release metadata. Reject mismatches, downgrades, unexpected package IDs, and untrusted sources.
6. Run available non-executing checks (metadata, signature, digest, compatibility). Report clearly that these checks are not a full security audit.
7. Show the results and ask for a separate, explicit Install approval for that exact version. Launch Android's system package installer; Android must retain final installation control.
8. Preserve user data. Never wipe app data, request unrelated permissions, or install a different version than the one approved.
9. Keep release notes and the previous version's recovery path available. If installation fails, leave the current app untouched; rollback to an older APK may require a user-confirmed reinstall and may be blocked by Android downgrade rules.

## Signing prerequisite — BLOCKER
The current CI debug APK is not a safe update channel. CI-generated debug signing may not be stable between builds. Before enabling updates, create a stable release-signing process with a private signing key kept outside the repository and CI logs. Pin the public certificate fingerprint in the app. Never commit the private keystore, passwords, API keys, or tokens.

## Scope
- Updates may replace the JARVIS application package only.
- Feature updates delivered inside the app must be part of a signed application release. Do not download and execute arbitrary scripts, plugins, shell commands, or code.
- No autonomous self-modification, no silent permission changes, no remote control, and no updates triggered by cloud AI messages.
- The user must be able to cancel at every stage.
- A general permission to check for updates is not blanket permission to install future versions. Each version requires its own approval.

## Release readiness checklist
- [ ] Stable release signing key created and securely backed up by the owner.
- [ ] Public signing certificate fingerprint pinned in the app.
- [ ] Official release metadata format and HTTPS endpoint defined.
- [ ] Metadata authenticity and APK digest verification implemented.
- [ ] Android package installer flow implemented with per-version approval.
- [ ] Cancellation, interrupted download, low-storage, and install-failure handling tested.
- [ ] Existing app data preservation tested.
- [ ] Release build installed and updated on a physical Android device.
- [ ] Independent review of update and signing implementation completed.

Until every required item is implemented and tested, JARVIS must direct the owner to the normal manually downloaded, manually installed release process and must not claim that self-updates are available.
