# Termux Agent Launcher (prototype)

A minimal Android companion plug-in prototype for the GitHub pre-release of Termux. Its only UI is a button at the top-right that opens Termux.

The Android application ID is `com.termux.multisplit`; the shared Android user ID remains `com.termux` for Termux plug-in compatibility. Because the earlier `v0.1.0` release used a different application ID (`com.termux.agentlauncher`), Android treats this as a separate app, not an in-place update. Uninstall the earlier prototype app if you do not want both installed.

## Target and signing

The target is the latest GitHub pre-release found while preparing this prototype: **Termux v0.119.0-beta.3**. Because a Termux plug-in shares the `com.termux` Android user ID, Android requires the plug-in and Termux to have matching signing certificates. The beta APKs are GitHub debug builds signed with Termux's community test key.

The test keystore is fetched from the pinned Termux tag during the build and is **not stored in this repository**. Termux explicitly labels it untrusted: use it only for local testing with a matching GitHub debug/pre-release Termux build. It is not an official release key. Do not mix this APK with F-Droid, Play Store, or other differently signed Termux installations. Do not uninstall an existing Termux installation to test this without backing up its data first.

The checked-in app uses the legacy shared-user-ID pattern from current Termux plug-ins. Android deprecates shared user IDs; this is a compatibility prototype, not an endorsement for a production app.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and network access to Gradle/Maven/Google SDK repositories.

```sh
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The GitHub Actions **Build** workflow performs this build, signs it with the pinned Termux beta test key, prints the APK signer certificate, and uploads the APK as a workflow artifact. The keystore is downloaded to the runner's temporary directory and is never uploaded.

For local builds that need to install beside the beta, obtain `app/testkey_untrusted.jks` and the debug signing values from the **same pinned upstream tag** (`termux/termux-app` `v0.119.0-beta.3`). Set `TERMUX_TEST_KEYSTORE`, `TERMUX_TEST_KEY_ALIAS`, `TERMUX_TEST_STORE_PASSWORD`, and `TERMUX_TEST_KEY_PASSWORD` in your local environment before running Gradle. Keep the keystore and credentials out of the checkout and Git history. Without these variables, Gradle uses its normal debug key and the APK will not install beside the GitHub beta.

## Install and try

1. Install Termux v0.119.0-beta.3 from the [official GitHub pre-release](https://github.com/termux/termux-app/releases/tag/v0.119.0-beta.3), if that is the intended test environment.
2. Download `app-debug.apk` from a successful Build workflow artifact and open it on the Android device. Confirm Android's installer prompt.
3. Launch **Termux Agent Launcher**, then tap **Open Termux** in the top-right.

The development environment has no Android SDK or connected Android device, so local installation and on-device interaction have not been verified. See the Actions build result for compilation and APK-signature verification.

## Scope and next steps

This prototype does not run coding agents, stream output, or edit/rebuild/install itself. It only demonstrates a signed shared-UID companion app launching Termux. Before expanding it, validate the target Termux signing source/device, then add a documented command-execution adapter with explicit user approval and tests.
