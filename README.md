# Termux:MultiSplit

A minimal Android companion plug-in prototype for the GitHub pre-release of Termux. It launches Termux and its optional feature splits, and manages a set of APK splits for the companion app itself.

The Android application ID is `com.termux.multisplit`; the shared Android user ID remains `com.termux` for Termux plug-in compatibility. Because the earlier `v0.1.0` release used a different application ID (`com.termux.agentlauncher`), Android treats it as a separate app, not an in-place update. The old releases have been removed; install the current release cleanly.

## Target and signing

The target is the Termux GitHub pre-release **v0.119.0-beta.3**. Because a Termux plug-in shares the `com.termux` Android user ID, Android requires the plug-in and Termux to have matching signing certificates. The beta APKs are GitHub debug builds signed with Termux's community/test key.

The GitHub Actions workflow fetches the pinned Termux beta test keystore from the Termux tag and signs with it. For in-app builds, choose a signing key from the **App Build** menu; the keystore is not bundled in the APK. Termux explicitly labels this key untrusted: use it only for local testing with a matching GitHub debug/pre-release Termux build. It is not an official release key. Do not mix this APK with F-Droid, Play Store, or other differently signed Termux installations. Do not uninstall an existing Termux installation to test this without backing up its data first.

The checked-in app uses the legacy shared-user-ID pattern from current Termux plug-ins. Android deprecates shared user IDs; this is a compatibility prototype, not an endorsement for a production app.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and network access to Gradle/Maven/Google SDK repositories.

```sh
./gradlew assembleDebug
```

The base APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The GitHub Actions **Build** workflow builds the base, counter, webdroid, app-build, shizuku, superuser, secure-settings, run-command, nfc, and shortcut feature APKs, signs and verifies all of them with the pinned Termux beta test key, and uploads the base APK plus a ZIP containing `base.apk` and all feature APKs (`feature_counter.apk`, `feature_webdroid.apk`, `feature_app_build.apk`, `feature_shizuku.apk`, `feature_superuser.apk`, `feature_secure_settings.apk`, `feature_run_command.apk`, `feature_nfc.apk`, `feature_shortcut.apk`). The keystore is downloaded to the runner's temporary directory and is never uploaded.

For local signed builds that need to install beside the beta, obtain `testkey_untrusted.jks` and the debug signing values from the **same pinned upstream tag** (`termux/termux-app` `v0.119.0-beta.3`). Set `TERMUX_TEST_KEYSTORE`, `TERMUX_TEST_KEY_ALIAS`, `TERMUX_TEST_STORE_PASSWORD`, and `TERMUX_TEST_KEY_PASSWORD` in your local environment before running Gradle. Never commit a private release key or its credentials; for in-app builds, select the keystore file and enter its alias/passwords in the App Build menu. Without these variables, Gradle uses its normal debug key and the APK will not install beside the GitHub beta.

## Install and try

1. Install Termux v0.119.0-beta.3 from the [official GitHub pre-release](https://github.com/termux/termux-app/releases/tag/v0.119.0-beta.3), if that is the intended test environment.
2. Download the release asset `Termux-MultiSplit-v1.0.0.apk` (the base APK) and install it, or download the APK-set ZIP for the full split package set. Confirm Android's installer prompt.
3. Launch **Termux:MultiSplit**. The base app uses a pure-black theme with a centered **MultiSplit** title. The top-left menu icon opens the split-management sidebar, and the terminal icon in the top-right launches Termux. Use **Install/Update Splits** in the sidebar to add `feature_counter.apk`, `feature_webdroid.apk`, `feature_app_build.apk`, `feature_shizuku.apk`, or any capability split. Installed features appear as rounded-square tiles in a four-column grid on the **Home** tab. The bottom navigation has **Home**, **Tools**, **Splits**, and **Settings** tabs: **Tools** hosts the permission dashboard, while **Splits** and **Settings** are placeholders for now. **Splits Info** in the sidebar lists only installed splits; each split's title, description, and version are read from that split APK itself.

## App Build split

Split modules live under `splits/` (`feature_counter`, `feature_webdroid`, `feature_app_build`, `feature_shizuku`, `feature_superuser`, `feature_secure_settings`, `feature_run_command`, `feature_nfc`, `feature_shortcut`) and can be built one at a time, e.g. `./gradlew :splits:feature_counter:assembleDebug`. `feature_app_build` adds an **App Build** menu that runs Gradle from the installed Termux toolchain. Pick a cloned repository folder, tap **Build Base** (`:app:assembleDebug`), tap the **Build <split>** button for one split from its `splits/` folder, or use **Create Standalone App** (builds `:app:assembleDebug`, e.g. the Split Lab repo). Select a signing key with **Select Split Key** for **Build Base** and the per-split builds, and optionally with **Select Standalone Key** for **Create Standalone App**. Each button opens a keystore file picker (starting in `~/.termux-keystore`) and asks for the key alias, keystore password, and key password; the selection is stored in app preferences and passed to Gradle. If no standalone key is selected, standalone builds use Gradle's normal default debug signing. After a successful build, **Install Built APK** launches the system installer for the produced APK.

Asset Studio is available from the same **App Build** menu. **Open Asset Studio** turns a picked image or vector XML (including pasted XML and Material Icons) into `drawable`/`mipmap` PNGs at base, mdpi–xxxhdpi sizes, with circle/square/rounded shapes, background color, foreground scale, and rounded-corner controls. **Browse Material Icons** opens the bundled Material Icons archive (6,862 vectors in baseline, outline, round, sharp, and twotone styles), lets you search and preview them, and copies or recolors a vector directly as XML into the target repo module's `src/main/res/drawable` or `src/main/res/mipmap` folder. The target is the repo path already selected in App Build plus a module path (`app` for base, or `splits/feature_xyz` for a split), editable on the Asset Studio or Material Icons screen and remembered in `asset_studio_prefs`. Asset Studio and Material Icons are ported from AndroidCodeStudio's Asset Studio (GPL-3.0).

## Shizuku and capability-test splits

`feature_shizuku` is a placeholder split for future privileged automation. Its `assets/split_info.properties` declares `required_permissions=moe.shizuku.manager.permission.API_V23` (Shizuku's `API_V23` permission). Because Android evaluates permissions per package, the base manifest is the canonical permission set: when a selected or launched split declares permissions missing from the installed base, the launcher explains the missing permissions and asks whether to rebuild the base now. Answering **Yes** adds the permissions to `app/src/main/AndroidManifest.xml`, rebuilds the base with the configured split signing key and Termux Gradle toolchain, and installs the rebuilt base with the selected/installed splits. Declaring the manifest permission still requires authorizing the app inside Shizuku Manager; the Shizuku API integration is not wired up yet.

When a split is removed with **Remove Split**, the launcher checks its declared permissions. Any permission that is declared in the base, isn't a core base permission, and isn't required by any remaining installed split is offered in a dialog: **Rebuild without** removes those permissions from the base manifest (plus the optional NFC `uses-feature` if NFC is removed), rebuilds the base with the same signing key/toolchain, and installs the rebuilt base with the remaining splits; **Keep permissions** removes only the split and leaves the base manifest untouched; **Cancel** does nothing.

Five small capability-test splits exercise the same automatic base-permission flow:

- `feature_superuser` — `android.permission.ACCESS_SUPERUSER`
- `feature_secure_settings` — `android.permission.WRITE_SECURE_SETTINGS`
- `feature_run_command` — `com.termux.permission.RUN_COMMAND`
- `feature_nfc` — `android.permission.NFC` (the rebuild also adds optional `<uses-feature android:name="android.hardware.nfc" android:required="false" />`)
- `feature_shortcut` — `com.android.launcher.permission.INSTALL_SHORTCUT`

Each opens a small status screen showing whether its permission is declared in the base manifest and granted by Android. They are placeholders for future integrations.

## Permission dashboard and split tile metadata

The **Tools** tab shows every permission declared by the installed base APK along with whether Android requests it and whether it is granted. For an ungranted runtime or special permission it offers a shortcut to the relevant system screen (overlay, all-files access, unknown-source install, notification/media runtime dialogs); other permissions offer a **Copy cmd** button that copies `pm grant com.termux.multisplit <permission>` to the clipboard for ADB, root, or Shizuku. A refresh button re-reads the base manifest and grant state.

Home tiles are entirely metadata-driven: every split APK carries `assets/split_info.properties` with `title`, `description`, optional `required_permissions`, `activity` (fully qualified launcher activity), `tile_color` (hex), and `tile_icon` (asset file name). The icon PNG is read from the split APK's `assets/` directory, so `MainActivity` contains no hardcoded split list, labels, icons, colors, or activity class names. Missing metadata falls back to the split name, a generated color, a generic tile icon, and a toast if no activity is declared.

## WebDroid Browser split

`feature_webdroid` packages the **WebDroid** browser automation app (ported from `AdrianM269/webdroid`, MIT; a fork of `takafu/webdroid`) as an on-demand dynamic feature split. Like every split, its title and description live inside the split APK at `assets/split_info.properties`, and its version comes from its own manifest. Its HTTP control API is the upstream WebDroid API.

1. Install or update `feature_webdroid.apk` with the matching base version code via **Install/Update Splits**, or install the full APK set.
2. Tap the **WebDroid Browser** tile on the Home tab. This starts the floating browser bubble and the automation HTTP server on `http://127.0.0.1:8765`. Termux runs in the same device network namespace, so it can call `http://127.0.0.1:8765` directly without `adb reverse`.
3. Grant **Display over other apps** to Termux:MultiSplit for the floating bubble (Settings → Apps → Termux:MultiSplit → Display over other apps, or `appops set com.termux.multisplit SYSTEM_ALERT_WINDOW allow` with adb/root). The HTTP API still responds if the bubble cannot be shown.
4. Check it from Termux: `curl http://127.0.0.1:8765/health`, then e.g. `curl -X POST http://127.0.0.1:8765/navigate -H 'Content-Type: application/json' -d '{"url":"https://example.com"}'` followed by `/snapshot`, `/screenshot`, `/html`, `/eval`, or `/logs`.

On Android 13 and newer, foreground-service and restore notifications need notification permission (`pm grant com.termux.multisplit android.permission.POST_NOTIFICATIONS`); the automation API works without it. The base manifest allows cleartext traffic so WebDroid can load local HTTP previews (for example a loopback server started in Termux).

## Import and manage APK sets on Termux

1. Download and extract `Termux-MultiSplit-v1.0.0-apk-set.zip` on the device. Keep selected APKs together (`base.apk`, `feature_counter.apk`, `feature_webdroid.apk`, `feature_app_build.apk`, `feature_shizuku.apk`, `feature_superuser.apk`, `feature_secure_settings.apk`, `feature_run_command.apk`, `feature_nfc.apk`, `feature_shortcut.apk`).
2. Open the sidebar (top-left menu icon) in the launcher, tap **Update Base Apk**, and select `base.apk` plus whichever feature APKs you want in the package set. This replaces the installed set; feature splits omitted from the selection are removed.
3. To add or update features without removing other installed splits, tap **Install/Update Splits** in the sidebar and select one or more feature APKs only. To remove a split, tap **Remove Split** and choose it. The base app cannot be removed through this action.

The importer reads each APK's binary manifest directly, so split APKs work on Android 17 where `PackageManager.getPackageArchiveInfo()` can return null for splits. It checks the application ID, split names, duplicate splits, and matching version codes before staging the APKs. Feature updates must match the installed base version. When a selected package set has a lower base version, the launcher hands its APK URIs to Android's share sheet instead of the public installer, which does not expose the downgrade flag. Choose a Shizuku-capable installer such as **Install with Options** or **Shizuku package installer**; the selected installer must accept multiple shared APKs, and Shizuku must be running and authorized as that installer requires. The launcher grants the selected app read access to those APKs. That downgrade handoff has not been fully tested on-device, and a compatible signing certificate is still required.

Split import, split removal, and process-preserving UI refresh were tested on-device on Android 17 with Termux v0.119.0-beta.3. Android may still restart the process for full package-set replacements or split removals; the activity is restored and refreshes its installed-split state automatically.

## Scope and next steps

This prototype does not run coding agents, stream output, or edit/rebuild/install itself. It demonstrates a signed shared-UID companion app, launches Termux and optional feature activities, and manages the app's own APK splits.
