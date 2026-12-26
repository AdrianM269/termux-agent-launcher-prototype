---
name: Termux:MultiSplit Split Workflow
description: Modify, build, sign, install, test, and release base app or dynamic-feature split changes for Termux:MultiSplit (shared-UID Termux companion app, v0.9.0-era architecture).
---

# Termux:MultiSplit Split Workflow

Use this skill when working on the Termux:MultiSplit Android project: changing a feature split, changing the base UI or split-management logic, adding/removing a split, installing on-device, or publishing a GitHub release.

## Project facts

- Repo: `~/termux-agent-launcher-prototype` (origin `https://github.com/AdrianM269/termux-multisplit`, branch `main`).
- App ID: `com.termux.multisplit`; shared Android user ID: `com.termux`.
- Target test environment: Android 17 (SDK 37), arm64-v8a, Termux v0.119.0-beta.3 from GitHub.
- Build config: `compileSdk 35`, `minSdk 24`, `targetSdk 28`; JDK 21 works (Gradle source/target 8 warnings are harmless).
- Signing cert SHA-256 for all APKs must be:
  `b6da01480eefd5fbf2cd3771b8d1021ec791304bdd6c4bf41d3faabad48ee5e1`
  (public untrusted Termux GitHub test key; matching Termux beta builds only).
- Base module: `app/`.
- Feature split modules (Android dynamic features):
  - `splits/feature_counter/` — Counter split, activity `com.termux.multisplit.feature_counter.CounterActivity`.
  - `splits/feature_app_build/` — App Build split. Menu runs Gradle using the installed Termux toolchain to build the base app, one split from the repo's `splits/` folder at a time, or a standalone repo's `:app`; includes Install Built APK via `PackageInstaller`, a **Select Split Key** button (required for base/splits), and an optional **Select Standalone Key** button (without it standalone builds use Gradle's default debug signing). Selected keystore path/alias/passwords are stored in `app_build_prefs` and passed to Gradle via `TERMUX_TEST_*` env vars plus an init script for standalone repos.
  - `splits/feature_webdroid/` — **WebDroid Browser** split (first useful split), ported from `~/scratchpad/webdroid` / `https://github.com/AdrianM269/webdroid` (MIT, fork of `takafu/webdroid`). Namespace `io.github.takafu.webdroid`, entry activity `io.github.takafu.webdroid.BrowserActivity` (starts services and finishes), HTTP automation server on `127.0.0.1:8765`, floating bubble overlay, remote WebView. Kotlin module (`org.jetbrains.kotlin.android` 2.2.21 declared in root `build.gradle`; feature uses Java/Kotlin 17) with deps `androidx.webkit:webkit:1.8.0`, `org.nanohttpd:nanohttpd:2.3.1`, `com.google.code.gson:gson:2.10.1`. It ships its own Kotlin source, resources, services (`AutomationService` specialUse foreground service, `FloatingBubbleService`), `RestoreReceiver`, and `assets/split_info.properties`; its manifest components merge into the base manifest. Base manifest carries its permissions (INTERNET, FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE, POST_NOTIFICATIONS, SYSTEM_ALERT_WINDOW, legacy storage/MANAGE_EXTERNAL_STORAGE, READ_MEDIA_IMAGES) and `usesCleartextTraffic="true"`.
  - `splits/feature_shizuku/` — **Shizuku** placeholder split (`ShizukuActivity`) for future privileged automation. `assets/split_info.properties` declares `required_permissions=moe.shizuku.manager.permission.API_V23`; installing/launching it triggers the base-permission rebuild dialog, which injects missing permissions into the base manifest, rebuilds the base, and installs the package set. The actual Shizuku binder integration is not implemented yet.
  - `splits/feature_superuser/` — **Superuser** capability-test split (`SuperuserActivity`), requires `android.permission.ACCESS_SUPERUSER`.
  - `splits/feature_secure_settings/` — **Secure Settings** capability-test split (`SecureSettingsActivity`), requires `android.permission.WRITE_SECURE_SETTINGS`.
  - `splits/feature_run_command/` — **Run Command** capability-test split (`RunCommandActivity`), requires `com.termux.permission.RUN_COMMAND`.
  - `splits/feature_nfc/` — **NFC** capability-test split (`NfcActivity`), requires `android.permission.NFC`; base rebuild also adds optional `uses-feature` for `android.hardware.nfc`.
  - `splits/feature_shortcut/` — **Shortcut** capability-test split (`ShortcutActivity`), requires `com.android.launcher.permission.INSTALL_SHORTCUT`.
  - New capability activities extend `com.termux.multisplit.CapabilityActivity` in the base APK for the shared placeholder status screen.
- Base UI is pure black with a centered **MultiSplit** title. Top bar: menu icon left, title, Termux launcher icon right. Sidebar: **Update Base Apk**, **Install/Update Splits**, **Remove Split**, **Splits Info**, plus installed-splits status.
- Home tab shows only installed feature splits as colored rounded-square tiles in a four-column grid; tiles are generated from each split APK's metadata (`title`, `activity`, `tile_color`, and `tile_icon` PNG in `assets/`), with no hardcoded split list in `MainActivity`. **Tools** hosts the permission dashboard (base-declared permissions, Android grant state, special-settings shortcuts, runtime requests, and `pm grant` copy commands). Splits/Settings tabs are placeholders. App label is `Termux:MultiSplit`.
- Every split's `assets/split_info.properties` should include `title`, `description`, optional `required_permissions`, `activity=<FQCN>`, `tile_color=#RRGGBB`, and `tile_icon=tile_icon.png`; place the PNG in `src/main/assets/`.
- Splits Info lists only installed splits. Details live in the split APKs:
  - Each split has `src/main/assets/split_info.properties` with `title=` and `description=` (short, 5–7 words).
  - `SplitInfoActivity` reads those properties from the installed split APK (`ApplicationInfo.splitSourceDirs`) and reads versionName/versionCode from the split's own manifest using `ApkManifest`.
  - Do not hardcode a split list or split descriptions in the base app.
- `ApkManifest` is a custom binary `AndroidManifest.xml` parser because `PackageManager.getPackageArchiveInfo()` returns null/rejects split APKs on Android 17.
- `MainActivity` handles install/remove via `PackageInstaller` sessions, sets `setDontKillApp(true)`, listens for install-finished / `ACTION_PACKAGE_REPLACED` broadcasts, and refreshes UI in place. Android may still kill/restart the process for full package-set replacements or split removals; that is handled by UI refresh.
- Sidebar actions:
  - **Update Base Apk** = `MODE_FULL_INSTALL` package-set replacement. Selecting base + selected feature APKs replaces the set; omitted splits are removed.
  - If a selected/launched split declares permissions missing from the base manifest (from `split_info.properties` `required_permissions` or split manifest `uses-permission`), a Yes/No dialog asks to rebuild the base. **Yes** runs `BaseRebuilder`, which injects missing permissions into `app/src/main/AndroidManifest.xml`, runs `:app:assembleDebug` with the configured split signing key, and installs the rebuilt base with the selected/installed splits. Splits are trusted capabilities; auto-adding their declared permissions from signed splits is intentional.
  - **Install/Update Splits** = feature APKs only; split version codes must equal installed base version code.
  - **Remove Split** = removes a split from the installed set. If the removed split declared base permissions that are not core base permissions and no remaining installed split still requires (for example NFC, RUN_COMMAND, WRITE_SECURE_SETTINGS, Shizuku `API_V23`, INSTALL_SHORTCUT, or ACCESS_SUPERUSER), a dialog offers **Rebuild without** (remove those permissions and the optional NFC `uses-feature` from the base manifest, rebuild the base with `BaseRebuilder`, and install it with the remaining splits), **Keep permissions** (remove only the split and leave the base manifest unchanged), or **Cancel**. `BaseRebuilder` restores the source manifest if the Gradle build or validation fails.
  - **Splits Info** = installed split details.
- Versioning lives in `app/build.gradle` (`versionCode`, `versionName`); dynamic feature APKs inherit it. Split updates must keep matching version codes across base and splits. User preference: do not bump the app version just to add a split unless truly necessary; keep the same version and update the split description/info text instead.

## Signing environment

`app/build.gradle` requires these env vars for Termux-key signing:

```sh
TERMUX_TEST_KEYSTORE
TERMUX_TEST_KEY_ALIAS
TERMUX_TEST_STORE_PASSWORD
TERMUX_TEST_KEY_PASSWORD
```

On this device, local secrets are kept outside the repo at:

```sh
source ~/.config/opencode/skills/termux-multisplit/local.env
```

The keystore is `~/.termux-keystore/termux-testkey.jks`. It is the public Termux beta test key and is not bundled in the APK; select it in the App Build menu with **Select Split Key** (base and splits) or **Select Standalone Key**. Never commit `local.env` or a private release key. Without these vars in a manual Gradle build, Gradle uses its normal debug key and the APK will not install beside the Termux beta.

## Workflow: modify an existing split

1. Edit only the split module unless base behavior also changes:
   - Code: `splits/feature_<name>/src/main/java/...`
   - Resources: `splits/feature_<name>/src/main/res/...`
   - Split Info metadata: `splits/feature_<name>/src/main/assets/split_info.properties`
2. If the split activity class or package is renamed, update:
   - `splits/feature_<name>/src/main/AndroidManifest.xml`
   - `MainActivity.java` `launchSplit(...)` class name/button label
3. Do not bump `versionCode`/`versionName` unless necessary; keep versions matching across base and splits.
4. Build just that split individually, e.g. `./gradlew --no-daemon :splits:feature_<name>:assembleDebug` (rebuild base only if base changed).
5. Verify APK signature cert, versionCode/versionName, split name, and `assets/split_info.properties`.
6. Install updated package set on device automatically, then hand off testing to the user (do not control the screen unless explicitly asked).

Project workflow preference: the user tests on-device themselves after each build. Always install the updated base/splits after building changes; never ask for install confirmation, and leave UI interaction to the user.

## Workflow: add a new split

1. Create `splits/feature_<name>/` (copy an existing feature module or use Android dynamic-feature plugin) with:
   - `build.gradle` using `com.android.dynamic-feature` and `implementation project(":app")`
   - `src/main/AndroidManifest.xml` with `<dist:module>` on-demand config and an activity
   - Activity class under `com.termux.multisplit.feature_<name>`
   - `src/main/res/values/strings.xml`
   - `src/main/assets/split_info.properties` with `title` and short `description`
2. Add `include(":splits:feature_<name>")` to `settings.gradle`.
3. Add `":splits:feature_<name>"` to `dynamicFeatures = [...]` in `app/build.gradle`.
4. Add UI content/button in `MainActivity.java` gated by `isSplitInstalled(...)`, if the split should be launchable from the main screen.
5. Update `.github/workflows/build.yml`:
   - Gradle build command
   - APK signature verify loop
   - ZIP asset dictionary / APK list
6. Update README and split info text. Do not bump the app version just for a new split unless necessary.
7. Build base + the new split individually, verify, commit, push.

## Workflow: remove a split

1. Remove its UI in `MainActivity.java` if any.
2. Remove module from `settings.gradle`, `dynamicFeatures` in `app/build.gradle`.
3. Delete `splits/feature_<name>/` (use `git rm -r`).
4. Remove it from `.github/workflows/build.yml`, README, release ZIP/assets.
5. Build base + remaining splits individually, test, commit/push, replace release if needed.

## Build

```sh
source ~/.config/opencode/skills/termux-multisplit/local.env
cd ~/termux-agent-launcher-prototype
# Build individual modules separately (preferred):
./gradlew --no-daemon :app:assembleDebug
./gradlew --no-daemon :splits:feature_counter:assembleDebug
./gradlew --no-daemon :splits:feature_webdroid:assembleDebug
./gradlew --no-daemon :splits:feature_app_build:assembleDebug
./gradlew --no-daemon :splits:feature_shizuku:assembleDebug
./gradlew --no-daemon :splits:feature_superuser:assembleDebug
./gradlew --no-daemon :splits:feature_secure_settings:assembleDebug
./gradlew --no-daemon :splits:feature_run_command:assembleDebug
./gradlew --no-daemon :splits:feature_nfc:assembleDebug
./gradlew --no-daemon :splits:feature_shortcut:assembleDebug
```

Outputs:

- `app/build/outputs/apk/debug/app-debug.apk`
- `splits/feature_counter/build/outputs/apk/debug/feature_counter-debug.apk`
- `splits/feature_webdroid/build/outputs/apk/debug/feature_webdroid-debug.apk` (~1.5 MB, includes Kotlin stdlib + AndroidX WebKit/NanoHTTPD/Gson dex and resources)
- `splits/feature_app_build/build/outputs/apk/debug/feature_app_build-debug.apk`
- `splits/feature_shizuku/build/outputs/apk/debug/feature_shizuku-debug.apk`
- `splits/feature_superuser/build/outputs/apk/debug/feature_superuser-debug.apk`
- `splits/feature_secure_settings/build/outputs/apk/debug/feature_secure_settings-debug.apk`
- `splits/feature_run_command/build/outputs/apk/debug/feature_run_command-debug.apk`
- `splits/feature_nfc/build/outputs/apk/debug/feature_nfc-debug.apk`
- `splits/feature_shortcut/build/outputs/apk/debug/feature_shortcut-debug.apk`

If modules were added/removed, adjust the task list.

Verify before installing:

```sh
for apk in \
  app/build/outputs/apk/debug/app-debug.apk \
  splits/feature_counter/build/outputs/apk/debug/feature_counter-debug.apk \
  splits/feature_webdroid/build/outputs/apk/debug/feature_webdroid-debug.apk \
  splits/feature_app_build/build/outputs/apk/debug/feature_app_build-debug.apk \
  splits/feature_shizuku/build/outputs/apk/debug/feature_shizuku-debug.apk \
  splits/feature_superuser/build/outputs/apk/debug/feature_superuser-debug.apk \
  splits/feature_secure_settings/build/outputs/apk/debug/feature_secure_settings-debug.apk \
  splits/feature_run_command/build/outputs/apk/debug/feature_run_command-debug.apk \
  splits/feature_nfc/build/outputs/apk/debug/feature_nfc-debug.apk \
  splits/feature_shortcut/build/outputs/apk/debug/feature_shortcut-debug.apk; do
  echo "=== $apk"
  ~/android-sdk/build-tools/35.0.0/apksigner verify --print-certs "$apk" 2>&1 | grep -E 'DOES NOT|SHA-256 digest'
  ~/android-sdk/build-tools/35.0.0/aapt2 dump badging "$apk" | head -1
done
unzip -l splits/feature_counter/build/outputs/apk/debug/feature_counter-debug.apk | grep split_info.properties
unzip -l splits/feature_webdroid/build/outputs/apk/debug/feature_webdroid-debug.apk | grep split_info.properties
unzip -l splits/feature_app_build/build/outputs/apk/debug/feature_app_build-debug.apk | grep split_info.properties
unzip -l splits/feature_shizuku/build/outputs/apk/debug/feature_shizuku-debug.apk | grep split_info.properties
unzip -l splits/feature_superuser/build/outputs/apk/debug/feature_superuser-debug.apk | grep split_info.properties
unzip -l splits/feature_secure_settings/build/outputs/apk/debug/feature_secure_settings-debug.apk | grep split_info.properties
unzip -l splits/feature_run_command/build/outputs/apk/debug/feature_run_command-debug.apk | grep split_info.properties
unzip -l splits/feature_nfc/build/outputs/apk/debug/feature_nfc-debug.apk | grep split_info.properties
unzip -l splits/feature_shortcut/build/outputs/apk/debug/feature_shortcut-debug.apk | grep split_info.properties
```

## Install and test on device

Device shell is reachable via `rish`; prepend `export PATH=/system/bin:$PATH` for `pm`, `dumpsys`, `uiautomator`, `logcat`. `rish` output starts with `Entering shell...`.

Check installed state:

```sh
rish -c 'export PATH=/system/bin:$PATH; pm dump com.termux.multisplit | grep -E "versionCode=|splits=" | head -3'
```

Install/update base + selected splits via a `pm` session (omit `-p` for fresh install; entry name for splits is `split_<splitName>.apk`):

```sh
rish -c 'export PATH=/system/bin:$PATH
rm -rf /data/local/tmp/tm && mkdir -p /data/local/tmp/tm
cp /storage/emulated/0/HERMES/multisplit-vN/*.apk /data/local/tmp/tm/
cd /data/local/tmp/tm
out=$(pm install-create -r)
id=$(echo "$out" | sed -n "s/.*\[\([0-9]*\)\].*/\1/p")
pm install-write "$id" base.apk base.apk
pm install-write "$id" split_feature_counter.apk feature_counter.apk
pm install-write "$id" split_feature_webdroid.apk feature_webdroid.apk
pm install-write "$id" split_feature_app_build.apk feature_app_build.apk
pm install-write "$id" split_feature_shizuku.apk feature_shizuku.apk
pm install-write "$id" split_feature_superuser.apk feature_superuser.apk
pm install-write "$id" split_feature_secure_settings.apk feature_secure_settings.apk
pm install-write "$id" split_feature_run_command.apk feature_run_command.apk
pm install-write "$id" split_feature_nfc.apk feature_nfc.apk
pm install-write "$id" split_feature_shortcut.apk feature_shortcut.apk
pm install-commit "$id"
pm dump com.termux.multisplit | grep -E "versionCode=|splits=" | head -3'
```

WebDroid split test notes:
- Grant overlay and storage/notification permissions once before testing:
  `rish -c 'export PATH=/system/bin:$PATH; appops set com.termux.multisplit SYSTEM_ALERT_WINDOW allow; appops set com.termux.multisplit MANAGE_EXTERNAL_STORAGE allow; pm grant com.termux.multisplit android.permission.READ_EXTERNAL_STORAGE; pm grant com.termux.multisplit android.permission.WRITE_EXTERNAL_STORAGE; pm grant com.termux.multisplit android.permission.POST_NOTIFICATIONS'`
- Launch from the base screen's **Open WebDroid Browser** button (or `am start -n com.termux.multisplit/io.github.takafu.webdroid.BrowserActivity`). It starts both services and finishes immediately; the bubble is a `TYPE_APPLICATION_OVERLAY` window.
- The HTTP API is directly reachable from Termux on the same device: `curl http://127.0.0.1:8765/health`, `/ping`, `/navigate`, `/snapshot`, `/eval`, `/screenshot`, `/logs`, `/bubble/state`, etc. No `adb reverse` needed when curling from Termux itself.
- WebDroid services use `START_STICKY`; after `am force-stop` + `am start MainActivity`, they can restart and show the overlay on top. Use `am stopservice -n com.termux.multisplit/io.github.takafu.webdroid.AutomationService` and `...FloatingBubbleService` before clean UI dumps.
- Base manifest allows cleartext (`usesCleartextTraffic=true`) for `http://localhost` workspace previews; WebDroid targetSdk 28 matches the base.

Notes:
- `Update Base Apk` in the app replaces the package set with base + selected feature APKs; omitted splits are removed. Select all desired splits to keep them.
- `Install/Update Splits` accepts split APKs only and requires split versionCode == installed base versionCode.
- If the app opens `Settings$ManageAppExternalSourcesActivity` instead of installing, grant the install permission app-op:
  `rish -c 'export PATH=/system/bin:$PATH; appops set com.termux.multisplit REQUEST_INSTALL_PACKAGES allow'`
- UI test tips: `uiautomator dump /sdcard/ui.xml`, inspect bounds, use `screencap -p`; screenshot/UI dumps may be affected if the user is actively using the phone. Check `dumpsys window | grep mCurrentFocus` before sending input taps and verify SplitInfo/SplitPicker content by UI dump rather than relying on fixed coordinates.
- v0.8-era coordinates for reference (can change with UI edits): menu `(83,184)`, sidebar buttons centers roughly Update Base `(420,392)`, Install/Update Splits `(420,560)`, Remove Split `(420,728)`, Splits Info `(420,896)`.

## Publish a release

1. Bump `app/build.gradle` versionCode/versionName.
2. Update README version references/asset names and CI if module list changed.
3. Build as above; verify signature/version/assets.
4. Commit and push (repo has no default git identity; pass it explicitly):
   ```sh
   git add -A
   git -c user.name="AdrianM269" -c user.email="adrianm269@users.noreply.github.com" commit -m "Describe change"
   git push origin main
   ```
5. Stage release assets under `build/release-vX.Y.Z/`:
   - `Termux-MultiSplit-vX.Y.Z.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_counter.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_webdroid.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_app_build.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_shizuku.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_superuser.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_secure_settings.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_run_command.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_nfc.apk`
   - `Termux-MultiSplit-vX.Y.Z-feature_shortcut.apk`
   - `Termux-MultiSplit-vX.Y.Z-apk-set.zip` containing `base.apk`, `feature_counter.apk`, `feature_webdroid.apk`, `feature_app_build.apk`, `feature_shizuku.apk`, `feature_superuser.apk`, `feature_secure_settings.apk`, `feature_run_command.apk`, `feature_nfc.apk`, `feature_shortcut.apk`
6. Write release notes in `~/scratchpad/release-notes-vX.Y.Z.md`, including commit hash and test-key warning.
7. Replace the previous GitHub pre-release (user prefers only the current release):
   ```sh
   gh release delete vOLD --yes --cleanup-tag
   git tag -d vOLD
   gh release create vX.Y.Z --target main \
     --title "vX.Y.Z - Termux:MultiSplit ..." \
     --notes-file ~/scratchpad/release-notes-vX.Y.Z.md \
     --prerelease build/release-vX.Y.Z/...
   ```
8. Copy assets to device shared storage:
   `~/storage/shared/HERMES/Termux-MultiSplit-vX.Y.Z/`
   (and optionally working copies in `~/storage/shared/HERMES/multisplit-vN/`).
9. Check the GitHub Actions run (`gh run list`, `gh run watch <id> --exit-status`) for the pushed commit.
