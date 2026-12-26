package com.termux.multisplit;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads permissions required by split APKs and rebuilds the base when manifest permissions are
 * added or unused split permissions are removed with user approval.
 */
final class BaseRebuilder {

    interface ProgressListener {
        void onProgress(String message);
    }

    static final class Outcome {
        final File apkFile;
        final ApkManifest.Info manifest;
        final List<String> addedPermissions;
        final List<String> removedPermissions;

        Outcome(File apkFile, ApkManifest.Info manifest, List<String> addedPermissions,
                List<String> removedPermissions) {
            this.apkFile = apkFile;
            this.manifest = manifest;
            this.addedPermissions = addedPermissions;
            this.removedPermissions = removedPermissions;
        }
    }

    static final class BuildFailure extends Exception {
        BuildFailure(String message) {
            super(message);
        }
    }

    private static final String SPLIT_INFO_ENTRY = "assets/split_info.properties";
    private static final String REQUIRED_PERMISSIONS_KEY = "required_permissions";
    private static final String APP_BUILD_PREFS = "app_build_prefs";
    private static final String PREF_REPO = "repo_path";
    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String TERMUX_PREFIX = "/data/data/com.termux/files/usr";
    private static final String DEFAULT_REPO = TERMUX_HOME + "/termux-agent-launcher-prototype";
    private static final String LOCAL_ENV = ".config/opencode/skills/termux-multisplit/local.env";

    private static final Pattern VALID_PERMISSION = Pattern.compile("[A-Za-z0-9_.]+");
    private static final Pattern MANIFEST_PERMISSION_TAG =
        Pattern.compile("(?s)<uses-permission(?:-sdk-23)?\\b[^>]*>");
    private static final Pattern MANIFEST_FEATURE_TAG =
        Pattern.compile("(?s)<uses-feature\\b[^>]*>");
    private static final Pattern EXCESS_BLANK_LINES =
        Pattern.compile("\\n(?:[ \\t]*\\n){2,}");
    private static final Pattern ANDROID_NAME_ATTRIBUTE =
        Pattern.compile("android:name\\s*=\\s*\"([^\"]+)\"");

    /** Permissions the base app itself needs; split removal must never drop these. */
    private static final Set<String> CORE_BASE_PERMISSIONS = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList(
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES"
        )));

    private BaseRebuilder() {
    }

    static List<String> requiredPermissions(File apk) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        try {
            ApkManifest.Info info = ApkManifest.read(apk);
            result.addAll(info.permissions);
        } catch (Exception ignored) {
            // Fall through to split_info.properties; install validation reports bad APKs.
        }
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry entry = zip.getEntry(SPLIT_INFO_ENTRY);
            if (entry != null) {
                Properties properties = new Properties();
                try (InputStream input = zip.getInputStream(entry)) {
                    properties.load(input);
                }
                String raw = properties.getProperty(REQUIRED_PERMISSIONS_KEY, "");
                for (String part : raw.split("[,\\s]+")) {
                    String permission = part.trim();
                    if (!permission.isEmpty()) {
                        result.add(permission);
                    }
                }
            }
        } catch (IOException ignored) {
            // No metadata; manifest permissions (if any) already collected above.
        }
        return new ArrayList<>(result);
    }

    static List<String> missingPermissions(Context context, Collection<File> splitApks) {
        return missingPermissions(splitApks, requestedPermissions(context));
    }

    static List<String> missingPermissions(Collection<File> splitApks,
                                           Set<String> basePermissions) {
        LinkedHashSet<String> missing = new LinkedHashSet<>();
        for (File apk : splitApks) {
            for (String permission : requiredPermissions(apk)) {
                if (!basePermissions.contains(permission)) {
                    missing.add(permission);
                }
            }
        }
        return new ArrayList<>(missing);
    }

    /** Permissions declared in the base that only the removed split still required. */
    static List<String> unusedPermissions(File removedSplit,
                                          Collection<File> remainingSplits,
                                          Set<String> basePermissions) {
        List<Set<String>> remainingRequired = new ArrayList<>();
        for (File split : remainingSplits) {
            remainingRequired.add(new HashSet<>(requiredPermissions(split)));
        }
        LinkedHashSet<String> unused = new LinkedHashSet<>();
        for (String permission : requiredPermissions(removedSplit)) {
            if (!basePermissions.contains(permission)
                || CORE_BASE_PERMISSIONS.contains(permission)) {
                continue;
            }
            boolean stillRequired = false;
            for (Set<String> required : remainingRequired) {
                if (required.contains(permission)) {
                    stillRequired = true;
                    break;
                }
            }
            if (!stillRequired) {
                unused.add(permission);
            }
        }
        return new ArrayList<>(unused);
    }

    private static Set<String> requestedPermissions(Context context) {
        Set<String> permissions = new HashSet<>();
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(
                context.getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions != null) {
                Collections.addAll(permissions, info.requestedPermissions);
            }
        } catch (Exception ignored) {
            // Treat as no declared permissions; the rebuild check catches anything missed.
        }
        return permissions;
    }

    static Outcome rebuildBaseWithPermissions(Context context,
                                              List<String> requiredPermissions,
                                              ProgressListener listener) throws Exception {
        return rebuildBase(context, requiredPermissions, Collections.emptyList(), listener);
    }

    static Outcome rebuildBaseWithoutPermissions(Context context,
                                                 List<String> permissionsToRemove,
                                                 ProgressListener listener) throws Exception {
        return rebuildBase(context, Collections.emptyList(), permissionsToRemove, listener);
    }

    private static Outcome rebuildBase(Context context,
                                       List<String> permissionsToAdd,
                                       List<String> permissionsToRemove,
                                       ProgressListener listener) throws Exception {
        File repo = findRepo(context);
        File manifestFile = new File(repo, "app/src/main/AndroidManifest.xml");
        if (!manifestFile.isFile()) {
            throw new IllegalStateException(
                "Base source repo not found or missing app manifest: " + repo);
        }
        if (!new File(repo, "gradlew").isFile()) {
            throw new IllegalStateException("Base repo has no gradlew: " + repo);
        }

        SigningKey signing = loadSigningKey(context);
        if (signing == null || !signing.isComplete()) {
            throw new IllegalStateException(
                "No split signing key configured. Open App Build and use Select Split Key first.");
        }
        if (!new File(signing.keyStorePath).isFile()) {
            throw new IllegalStateException(
                "Split signing key file not found: " + signing.keyStorePath);
        }

        String originalManifest = readText(manifestFile);
        try {
            if (!permissionsToAdd.isEmpty()) {
                listener.onProgress("Adding permissions to base manifest...");
            } else if (!permissionsToRemove.isEmpty()) {
                listener.onProgress("Removing permissions from base manifest...");
            }
            List<String> added = permissionsToAdd.isEmpty()
                ? new ArrayList<>() : injectPermissions(manifestFile, permissionsToAdd);
            List<String> removed = permissionsToRemove.isEmpty()
                ? new ArrayList<>() : removePermissions(manifestFile, permissionsToRemove);

            listener.onProgress("Building base APK with the Termux toolchain...");
            StringBuilder log = new StringBuilder();
            int exit = runGradleBuild(repo, signing, log, listener);
            if (exit != 0) {
                throw new BuildFailure("Gradle build failed (exit " + exit + ").\n\n"
                    + tail(log.toString(), 4000));
            }

            File apk = new File(repo, "app/build/outputs/apk/debug/app-debug.apk");
            if (!apk.isFile()) {
                throw new BuildFailure("Gradle finished but the built base APK was not found: "
                    + apk);
            }

            ApkManifest.Info built = ApkManifest.read(apk);
            if (!context.getPackageName().equals(built.packageName) || built.splitName != null) {
                throw new BuildFailure("Built APK is not the base package "
                    + context.getPackageName());
            }

            PackageInfo installed = context.getPackageManager().getPackageInfo(
                context.getPackageName(), 0);
            long installedVersion = Build.VERSION.SDK_INT >= 28
                ? installed.getLongVersionCode() : installed.versionCode;
            if (built.versionCode != installedVersion) {
                throw new BuildFailure("Rebuilt base versionCode " + built.versionCode
                    + " does not match installed versionCode " + installedVersion + ".");
            }
            if (installed.versionName != null && !installed.versionName.isEmpty()
                && built.versionName != null
                && !installed.versionName.equals(built.versionName)) {
                throw new BuildFailure("Rebuilt base versionName " + built.versionName
                    + " does not match installed versionName " + installed.versionName + ".");
            }

            Set<String> builtPermissions = new HashSet<>(built.permissions);
            List<String> stillMissing = new ArrayList<>();
            for (String permission : permissionsToAdd) {
                if (!builtPermissions.contains(permission)) {
                    stillMissing.add(permission);
                }
            }
            if (!stillMissing.isEmpty()) {
                throw new BuildFailure("Rebuilt base is still missing permissions: "
                    + join(stillMissing, ", "));
            }
            List<String> stillPresent = new ArrayList<>();
            for (String permission : permissionsToRemove) {
                if (builtPermissions.contains(permission)) {
                    stillPresent.add(permission);
                }
            }
            if (!stillPresent.isEmpty()) {
                throw new BuildFailure("Rebuilt base still declares permissions: "
                    + join(stillPresent, ", "));
            }
            return new Outcome(apk, built, added, removed);
        } catch (Exception exception) {
            try {
                if (!originalManifest.equals(readText(manifestFile))) {
                    writeText(manifestFile, originalManifest);
                }
            } catch (Exception restoreFailure) {
                exception.addSuppressed(restoreFailure);
            }
            throw exception;
        }
    }

    private static List<String> injectPermissions(File manifestFile,
                                                 Collection<String> permissions)
        throws IOException {
        String text = readText(manifestFile);
        Set<String> declared = new HashSet<>();
        Matcher tagMatcher = MANIFEST_PERMISSION_TAG.matcher(text);
        while (tagMatcher.find()) {
            Matcher nameMatcher = ANDROID_NAME_ATTRIBUTE.matcher(tagMatcher.group());
            if (nameMatcher.find()) {
                declared.add(nameMatcher.group(1));
            }
        }

        LinkedHashSet<String> added = new LinkedHashSet<>();
        StringBuilder additions = new StringBuilder();
        for (String permission : permissions) {
            if (permission == null || !VALID_PERMISSION.matcher(permission).matches()) {
                throw new IllegalArgumentException("Invalid permission name: " + permission);
            }
            if (declared.contains(permission)) {
                continue;
            }
            additions.append("    <uses-permission android:name=\"")
                .append(permission)
                .append("\" />\n");
            declared.add(permission);
            added.add(permission);
        }
        if (declared.contains("android.permission.NFC")
            && !hasAndroidName(text, "android.hardware.nfc")) {
            additions.append("    <uses-feature android:name=\"android.hardware.nfc\" ")
                .append("android:required=\"false\" />\n");
        }

        if (additions.length() == 0) {
            return new ArrayList<>();
        }

        int queries = text.indexOf("\n    <queries");
        int application = text.indexOf("\n    <application");
        int insert = queries >= 0 ? queries : application;
        if (queries >= 0 && application >= 0 && application < queries) {
            insert = application;
        }
        if (insert < 0) {
            throw new IOException("Could not find an insertion point in " + manifestFile);
        }
        String updated = text.substring(0, insert + 1)
            + additions
            + "\n"
            + text.substring(insert + 1);
        writeText(manifestFile, updated);
        return new ArrayList<>(added);
    }

    private static List<String> removePermissions(File manifestFile,
                                                  Collection<String> permissions)
        throws IOException {
        Set<String> toRemove = new LinkedHashSet<>();
        for (String permission : permissions) {
            if (permission == null || !VALID_PERMISSION.matcher(permission).matches()) {
                throw new IllegalArgumentException("Invalid permission name: " + permission);
            }
            toRemove.add(permission);
        }
        if (toRemove.isEmpty()) {
            return new ArrayList<>();
        }

        String text = readText(manifestFile);
        StringBuilder updated = new StringBuilder();
        Set<String> removed = new LinkedHashSet<>();
        Matcher matcher = MANIFEST_PERMISSION_TAG.matcher(text);
        int last = 0;
        while (matcher.find()) {
            Matcher nameMatcher = ANDROID_NAME_ATTRIBUTE.matcher(matcher.group());
            if (!nameMatcher.find() || !toRemove.contains(nameMatcher.group(1))) {
                continue;
            }
            int[] range = removalRange(text, matcher.start(), matcher.end());
            updated.append(text, last, range[0]);
            last = range[1];
            removed.add(nameMatcher.group(1));
        }
        if (removed.isEmpty()) {
            return new ArrayList<>();
        }
        updated.append(text, last, text.length());
        text = updated.toString();

        if (removed.contains("android.permission.NFC") && !declaresPermission(text,
            "android.permission.NFC")) {
            text = removeOptionalNfcFeature(text);
        }
        text = EXCESS_BLANK_LINES.matcher(text).replaceAll("\n\n");
        writeText(manifestFile, text);
        return new ArrayList<>(removed);
    }

    private static boolean declaresPermission(String text, String permission) {
        Matcher matcher = MANIFEST_PERMISSION_TAG.matcher(text);
        while (matcher.find()) {
            Matcher nameMatcher = ANDROID_NAME_ATTRIBUTE.matcher(matcher.group());
            if (nameMatcher.find() && permission.equals(nameMatcher.group(1))) {
                return true;
            }
        }
        return false;
    }

    private static String removeOptionalNfcFeature(String text) {
        StringBuilder updated = new StringBuilder();
        Matcher matcher = MANIFEST_FEATURE_TAG.matcher(text);
        int last = 0;
        boolean changed = false;
        while (matcher.find()) {
            String tag = matcher.group();
            Matcher nameMatcher = ANDROID_NAME_ATTRIBUTE.matcher(tag);
            if (!nameMatcher.find()
                || !"android.hardware.nfc".equals(nameMatcher.group(1))
                || !tag.contains("android:required=\"false\"")) {
                continue;
            }
            int[] range = removalRange(text, matcher.start(), matcher.end());
            updated.append(text, last, range[0]);
            last = range[1];
            changed = true;
        }
        if (!changed) {
            return text;
        }
        updated.append(text, last, text.length());
        return updated.toString();
    }

    /** Removes a tag's whole line when it is alone on the line, otherwise just the tag. */
    private static int[] removalRange(String text, int start, int end) {
        int lineStart = start;
        while (lineStart > 0
            && (text.charAt(lineStart - 1) == ' ' || text.charAt(lineStart - 1) == '\t')) {
            lineStart--;
        }
        boolean ownLine = lineStart == 0
            || text.charAt(lineStart - 1) == '\n'
            || text.charAt(lineStart - 1) == '\r';
        if (!ownLine) {
            return new int[]{start, end};
        }
        int lineEnd = end;
        while (lineEnd < text.length()
            && (text.charAt(lineEnd) == ' ' || text.charAt(lineEnd) == '\t')) {
            lineEnd++;
        }
        if (lineEnd < text.length() && text.charAt(lineEnd) == '\r') {
            lineEnd++;
        }
        if (lineEnd < text.length() && text.charAt(lineEnd) == '\n') {
            lineEnd++;
        }
        return new int[]{lineStart, lineEnd};
    }

    private static boolean hasAndroidName(CharSequence text, String name) {
        Matcher matcher = ANDROID_NAME_ATTRIBUTE.matcher(text);
        while (matcher.find()) {
            if (name.equals(matcher.group(1))) {
                return true;
            }
        }
        return false;
    }

    private static File findRepo(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
            APP_BUILD_PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(PREF_REPO, null);
        if (raw == null || raw.trim().isEmpty()) {
            raw = DEFAULT_REPO;
        }
        raw = raw.trim();
        if ("~".equals(raw)) {
            raw = TERMUX_HOME;
        } else if (raw.startsWith("~/")) {
            raw = TERMUX_HOME + raw.substring(1);
        } else if (!raw.startsWith("/")) {
            raw = TERMUX_HOME + "/" + raw;
        }
        return new File(raw);
    }

    private static SigningKey loadSigningKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
            APP_BUILD_PREFS, Context.MODE_PRIVATE);
        SigningKey fromPrefs = new SigningKey(
            prefs.getString("split_key_path", ""),
            prefs.getString("split_key_alias", ""),
            prefs.getString("split_key_store_password", ""),
            prefs.getString("split_key_key_password", ""));
        if (fromPrefs.isComplete() && new File(fromPrefs.keyStorePath).isFile()) {
            return fromPrefs;
        }

        SigningKey fromEnv = signingKeyFromEnv(TERMUX_HOME);
        if (fromEnv != null && fromEnv.isComplete()
            && new File(fromEnv.keyStorePath).isFile()) {
            return fromEnv;
        }
        return fromPrefs;
    }

    private static SigningKey signingKeyFromEnv(String home) {
        Map<String, String> values = new HashMap<>();
        putEnvIfSet(values, "TERMUX_TEST_KEYSTORE", System.getenv("TERMUX_TEST_KEYSTORE"));
        putEnvIfSet(values, "TERMUX_TEST_KEY_ALIAS", System.getenv("TERMUX_TEST_KEY_ALIAS"));
        putEnvIfSet(values, "TERMUX_TEST_STORE_PASSWORD",
            System.getenv("TERMUX_TEST_STORE_PASSWORD"));
        putEnvIfSet(values, "TERMUX_TEST_KEY_PASSWORD", System.getenv("TERMUX_TEST_KEY_PASSWORD"));

        File envFile = new File(home, LOCAL_ENV);
        if (envFile.isFile()) {
            try {
                for (String line : readText(envFile).split("\r?\n")) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                        continue;
                    }
                    if (trimmed.startsWith("export ")) {
                        trimmed = trimmed.substring("export ".length()).trim();
                    }
                    int equals = trimmed.indexOf('=');
                    if (equals <= 0) {
                        continue;
                    }
                    String key = trimmed.substring(0, equals).trim();
                    String value = trimmed.substring(equals + 1).trim();
                    if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
                        value = value.substring(1, value.length() - 1);
                    }
                    value = value.replace("${HOME}", home).replace("$HOME", home);
                    values.put(key, value);
                }
            } catch (Exception ignored) {
                // Fall back to other signing key sources.
            }
        }
        SigningKey result = new SigningKey(
            values.getOrDefault("TERMUX_TEST_KEYSTORE", ""),
            values.getOrDefault("TERMUX_TEST_KEY_ALIAS", ""),
            values.getOrDefault("TERMUX_TEST_STORE_PASSWORD", ""),
            values.getOrDefault("TERMUX_TEST_KEY_PASSWORD", ""));
        return result.isComplete() ? result : null;
    }

    private static void putEnvIfSet(Map<String, String> values, String key, String value) {
        if (value != null && !value.isEmpty()) {
            values.put(key, value);
        }
    }

    private static int runGradleBuild(File repo, SigningKey signing, StringBuilder log,
                                      ProgressListener listener) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(TERMUX_PREFIX + "/bin/bash");
        command.add(new File(repo, "gradlew").getAbsolutePath());
        command.add("--no-daemon");
        command.add("-Pandroid.aapt2FromMavenOverride=" + TERMUX_PREFIX + "/bin/aapt2");
        command.add(":app:assembleDebug");

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.directory(repo);
        processBuilder.redirectErrorStream(true);
        Map<String, String> env = processBuilder.environment();
        env.put("HOME", TERMUX_HOME);
        env.put("PREFIX", TERMUX_PREFIX);
        env.put("PATH", TERMUX_PREFIX + "/bin:" + TERMUX_HOME + "/bin:/system/bin:/system/xbin");
        env.put("LD_LIBRARY_PATH", TERMUX_PREFIX + "/lib");
        env.put("TMPDIR", TERMUX_PREFIX + "/tmp");
        env.put("JAVA_HOME", findJavaHome());
        env.put("ANDROID_HOME", TERMUX_HOME + "/android-sdk");
        env.put("ANDROID_SDK_ROOT", TERMUX_HOME + "/android-sdk");
        env.put("GRADLE_USER_HOME", TERMUX_HOME + "/.gradle");
        env.put("ANDROID_USER_HOME", TERMUX_HOME + "/.android");
        env.put("TERM", "xterm-256color");
        env.put("LANG", "C.UTF-8");
        env.put("TERMUX_TEST_KEYSTORE", signing.keyStorePath);
        env.put("TERMUX_TEST_KEY_ALIAS", signing.keyAlias);
        env.put("TERMUX_TEST_STORE_PASSWORD", signing.storePassword);
        env.put("TERMUX_TEST_KEY_PASSWORD", signing.keyPassword);
        env.put("APP_BUILD_SIGNING_STORE_FILE", signing.keyStorePath);
        env.put("APP_BUILD_SIGNING_KEY_ALIAS", signing.keyAlias);
        env.put("APP_BUILD_SIGNING_STORE_PASSWORD", signing.storePassword);
        env.put("APP_BUILD_SIGNING_KEY_PASSWORD", signing.keyPassword);

        Process process = processBuilder.start();
        long lastProgress = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (log.length() > 150000) {
                    log.delete(0, log.length() - 150000);
                }
                log.append(line).append('\n');
                long now = SystemClock.uptimeMillis();
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && now - lastProgress > 400) {
                    lastProgress = now;
                    listener.onProgress(trimmed.length() > 120
                        ? trimmed.substring(0, 120) + "..." : trimmed);
                }
            }
        }
        return process.waitFor();
    }

    private static String findJavaHome() {
        File jvmRoot = new File(TERMUX_PREFIX, "lib/jvm");
        File[] children = jvmRoot.listFiles();
        if (children != null) {
            for (File child : children) {
                if (new File(child, "bin/java").isFile()) {
                    return child.getAbsolutePath();
                }
            }
        }
        return TERMUX_PREFIX + "/lib/jvm/java-21-openjdk";
    }

    private static String readText(File file) throws IOException {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                builder.append(buffer, 0, count);
            }
        }
        return builder.toString();
    }

    private static void writeText(File file, String text) throws IOException {
        try (OutputStream output = new FileOutputStream(file)) {
            output.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String tail(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }
        return "...\n" + text.substring(text.length() - maxLength);
    }

    private static String join(List<String> values, String separator) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) builder.append(separator);
            builder.append(values.get(i));
        }
        return builder.toString();
    }

    private static final class SigningKey {
        final String keyStorePath;
        final String keyAlias;
        final String storePassword;
        final String keyPassword;

        SigningKey(String keyStorePath, String keyAlias, String storePassword,
                   String keyPassword) {
            this.keyStorePath = keyStorePath;
            this.keyAlias = keyAlias;
            this.storePassword = storePassword;
            this.keyPassword = keyPassword;
        }

        boolean isComplete() {
            return keyStorePath != null && !keyStorePath.trim().isEmpty()
                && keyAlias != null && !keyAlias.trim().isEmpty()
                && storePassword != null && !storePassword.isEmpty()
                && keyPassword != null && !keyPassword.isEmpty();
        }
    }
}
