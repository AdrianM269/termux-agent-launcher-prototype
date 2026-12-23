# Termux Agent Launcher (prototype)

A minimal Android companion plug-in prototype for the GitHub pre-release of Termux. It can launch Termux and its demo/counter feature splits, and manage a set of APK splits for the companion app.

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

The base APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The GitHub Actions **Build** workflow builds the base, demo, and counter APKs, signs and verifies them with the pinned Termux beta test key, and uploads both the base APK and a ZIP containing `base.apk`, `feature_demo.apk`, and `feature_counter.apk`. The keystore is downloaded to the runner's temporary directory and is never uploaded.

For local builds that need to install beside the beta, obtain `app/testkey_untrusted.jks` and the debug signing values from the **same pinned upstream tag** (`termux/termux-app` `v0.119.0-beta.3`). Set `TERMUX_TEST_KEYSTORE`, `TERMUX_TEST_KEY_ALIAS`, `TERMUX_TEST_STORE_PASSWORD`, and `TERMUX_TEST_KEY_PASSWORD` in your local environment before running Gradle. Keep the keystore and credentials out of the checkout and Git history. Without these variables, Gradle uses its normal debug key and the APK will not install beside the GitHub beta.

## Install and try

1. Install Termux v0.119.0-beta.3 from the [official GitHub pre-release](https://github.com/termux/termux-app/releases/tag/v0.119.0-beta.3), if that is the intended test environment.
2. Download the `termux-agent-launcher-debug` artifact from a successful Build workflow and install `app-debug.apk`. Confirm Android's installer prompt.
3. Launch **Termux Agent Launcher**. Use **Open Termux** to launch Termux. Install the demo/counter test splits from the test APK set to enable their launch buttons.

## Import and manage APK sets on Termux

1. Download and extract the `termux-agent-launcher-test-apk-set` artifact on the device. Keep the three APKs together.
2. In the launcher, tap **Replace Package Set (select base + features)** and select `base.apk` plus whichever feature APKs you want in the package set. This replaces the installed set; feature splits omitted from the selection are removed.
3. To add or update features without removing other installed splits, tap **Install/Update Feature Splits** and select one or more feature APKs only. To remove a split, tap **Remove Split** and choose it. The base app cannot be removed through this action.

The importer checks the application ID, split names, duplicate splits, and matching version codes before staging the APKs. Feature updates must match the installed base version. When a selected package set has a lower base version, the launcher hands its APK URIs to Android's share sheet instead of the public installer, which does not expose the downgrade flag. Choose a Shizuku-capable installer such as **Install with Options** or **Shizuku package installer**; the selected installer must accept multiple shared APKs, and Shizuku must be running and authorized as that installer requires. The launcher grants the selected app read access to those APKs. This handoff has not been tested on-device, and a compatible signing certificate is still required.

Android's package installer confirmation and compatibility checks are device-only. This repository's build environment has no connected Android device, so installation and split import/removal have not been verified on-device. See the Actions build result for compilation and APK-signature verification.

## Scope and next steps

This prototype does not run coding agents, stream output, or edit/rebuild/install itself. It demonstrates a signed shared-UID companion app, launches Termux and optional test activities, and manages the app's own APK splits.
