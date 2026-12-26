package com.termux.multisplit.feature_app_build;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Runs Gradle build task(s) for base, one or more split modules, or the standalone app. */
public final class BuildService extends Service {
    static final String EXTRA_REPO = "repo";
    static final String EXTRA_MODE = "mode";
    static final String EXTRA_SPLIT = "split";
    static final String EXTRA_SPLITS = "splits";
    static final String MODE_SPLIT = "split";
    static final String MODE_BASE = "base";
    static final String MODE_STANDALONE = "standalone";

    private static final String TAG = "AppBuildService";
    private static final String CHANNEL_ID = "app_build";
    private static final int NOTIFICATION_ID = 2;

    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String TERMUX_PREFIX = "/data/data/com.termux/files/usr";
    private static final String SIGNING_INIT_SCRIPT = "app_build_signing_init.gradle";

    private static final String SIGNING_INIT_SCRIPT_CONTENT =
        "allprojects { p ->\n" +
        "    p.afterEvaluate {\n" +
        "        def androidExt = p.extensions.findByName(\"android\")\n" +
        "        if (androidExt != null && p.plugins.hasPlugin(\"com.android.application\")) {\n" +
        "            def storePath = System.getenv(\"APP_BUILD_SIGNING_STORE_FILE\")\n" +
        "            if (storePath != null && !storePath.isEmpty()) {\n" +
        "                def signingConfigs = androidExt.signingConfigs\n" +
        "                def injected = signingConfigs.findByName(\"appBuildInjected\")\n" +
        "                if (injected == null) {\n" +
        "                    injected = signingConfigs.create(\"appBuildInjected\")\n" +
        "                }\n" +
        "                injected.storeFile = new File(storePath)\n" +
        "                injected.storePassword = System.getenv(\"APP_BUILD_SIGNING_STORE_PASSWORD\")\n" +
        "                injected.keyAlias = System.getenv(\"APP_BUILD_SIGNING_KEY_ALIAS\")\n" +
        "                injected.keyPassword = System.getenv(\"APP_BUILD_SIGNING_KEY_PASSWORD\")\n" +
        "                def debug = androidExt.buildTypes.findByName(\"debug\")\n" +
        "                if (debug != null) {\n" +
        "                    debug.signingConfig = injected\n" +
        "                }\n" +
        "            }\n" +
        "        }\n" +
        "    }\n" +
        "}\n";

    private Thread worker;
    private volatile Process currentProcess;

    @Override
    public void onCreate() {
        super.onCreate();
        BuildState.init(getApplicationContext());
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "App Build", NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String repoPath = intent == null ? null : intent.getStringExtra(EXTRA_REPO);
        String mode = intent == null ? null : intent.getStringExtra(EXTRA_MODE);
        String splitDir = intent == null ? null : intent.getStringExtra(EXTRA_SPLIT);
        ArrayList<String> splitDirs = intent == null
            ? null : intent.getStringArrayListExtra(EXTRA_SPLITS);
        if ((splitDirs == null || splitDirs.isEmpty())
            && splitDir != null && !splitDir.trim().isEmpty()) {
            splitDirs = new ArrayList<>();
            splitDirs.add(splitDir);
        }
        final List<String> requestedSplits = splitDirs;
        startForegroundCompat("Starting build...");
        if (BuildState.isRunning() || worker != null && worker.isAlive()) {
            return START_NOT_STICKY;
        }

        BuildState.reset("Starting build...");
        worker = new Thread(() -> runBuild(repoPath, mode, requestedSplits),
            "app-build-worker");
        worker.start();
        return START_NOT_STICKY;
    }

    private void startForegroundCompat(String text) {
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        Intent open = new Intent(this, AppBuildActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = builder
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("App Build")
            .setContentText(text)
            .setContentIntent(pending)
            .setOngoing(true)
            .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void runBuild(String repoPath, String mode, List<String> requestedSplits) {
        List<String> outputPaths = new ArrayList<>();
        try {
            if (repoPath == null || repoPath.trim().isEmpty()) {
                throw new IllegalArgumentException("No repository selected.");
            }
            boolean split = MODE_SPLIT.equals(mode);
            boolean base = MODE_BASE.equals(mode);
            if (!split && !base && !MODE_STANDALONE.equals(mode)) {
                throw new IllegalArgumentException("Unknown build mode.");
            }
            File repo = new File(repoPath.trim());
            if (!repo.isDirectory()) {
                throw new IllegalArgumentException("Repository directory does not exist: " + repo);
            }

            List<String> tasks = new ArrayList<>();
            List<File> expectedApks = new ArrayList<>();
            List<File> outputDirs = new ArrayList<>();
            if (split) {
                if (requestedSplits == null || requestedSplits.isEmpty()) {
                    throw new IllegalArgumentException("No split module selected.");
                }
                for (String rawSplitDir : requestedSplits) {
                    if (rawSplitDir == null || rawSplitDir.trim().isEmpty()) {
                        throw new IllegalArgumentException("No split module selected.");
                    }
                    String splitDir = rawSplitDir.trim();
                    if (splitDir.startsWith("/") || splitDir.contains("..")) {
                        throw new IllegalArgumentException("Invalid split module path: " + splitDir);
                    }
                    File moduleDir = new File(repo, splitDir);
                    if (!moduleDir.isDirectory()) {
                        throw new IllegalArgumentException(
                            "Selected repository has no split module: " + moduleDir);
                    }
                    if (!new File(moduleDir, "build.gradle").isFile()
                        && !new File(moduleDir, "build.gradle.kts").isFile()) {
                        throw new IllegalArgumentException(
                            "Split module has no build.gradle: " + moduleDir);
                    }
                    String projectPath = ":" + splitDir.replace('/', ':').replace('\\', ':');
                    tasks.add(projectPath + ":assembleDebug");
                    File outputDir = new File(moduleDir, "build/outputs/apk/debug");
                    outputDirs.add(outputDir);
                    expectedApks.add(new File(outputDir, moduleDir.getName() + "-debug.apk"));
                }
            } else {
                File appDir = new File(repo, "app");
                if (!new File(appDir, "build.gradle").isFile()
                    && !new File(appDir, "build.gradle.kts").isFile()) {
                    throw new IllegalArgumentException(
                        "Selected repository has no app module: " + appDir);
                }
                tasks.add(":app:assembleDebug");
                File outputDir = new File(appDir, "build/outputs/apk/debug");
                outputDirs.add(outputDir);
                expectedApks.add(new File(outputDir, "app-debug.apk"));
            }

            SigningConfigStore.Config signing = resolveSigningConfig(mode);
            File initScript = null;
            if (signing != null) {
                initScript = writeSigningInitScript();
                BuildState.appendLog("Signing key: " + signing.keyStorePath
                    + " (alias " + signing.keyAlias + ")\n\n");
            } else {
                BuildState.appendLog(
                    "No standalone signing key selected; using Gradle default debug signing.\n\n");
            }

            List<String> command = buildCommand(repo, tasks, initScript);
            StringBuilder printable = new StringBuilder();
            for (String part : command) {
                if (printable.length() > 0) printable.append(' ');
                printable.append(part);
            }
            BuildState.appendLog("$ " + printable + "\n\n");
            BuildState.appendLog("Working directory: " + repo + "\n\n");

            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.directory(repo);
            processBuilder.redirectErrorStream(true);
            configureEnvironment(processBuilder.environment(), signing);

            currentProcess = processBuilder.start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    currentProcess.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    BuildState.appendLog(line + "\n");
                }
            }
            int exit = currentProcess.waitFor();
            currentProcess = null;
            BuildState.appendLog("\nExit code: " + exit + "\n");

            if (exit != 0) {
                BuildState.finish(false, "Build failed (exit " + exit + ")", "");
                return;
            }

            List<File> builtApks = new ArrayList<>();
            for (int i = 0; i < expectedApks.size(); i++) {
                File apk = findBuiltApk(expectedApks.get(i), outputDirs.get(i));
                if (apk == null) {
                    BuildState.finish(false,
                        "Build finished but output APK was not found: " + expectedApks.get(i), "");
                    return;
                }
                builtApks.add(apk);
            }
            for (File apk : builtApks) {
                String path = apk.getAbsolutePath();
                outputPaths.add(path);
                BuildState.appendLog("\nAPK: " + path + "\n");
            }
            String message;
            if (builtApks.size() == 1) {
                File apk = builtApks.get(0);
                message = "Build successful: " + apk.getName()
                    + " (" + formatSize(apk.length()) + ")";
            } else {
                message = "Build successful: " + builtApks.size() + " splits built";
            }
            BuildState.finish(true, message, outputPaths);
        } catch (Exception exception) {
            Log.e(TAG, "Build failed", exception);
            BuildState.appendLog("\nERROR: " + exception + "\n");
            BuildState.finish(false,
                "Build failed: " + (exception.getMessage() == null
                    ? exception.getClass().getSimpleName() : exception.getMessage()),
                "");
        } finally {
            currentProcess = null;
            stopForeground(true);
            stopSelf();
        }
    }

    private List<String> buildCommand(File repo, List<String> tasks, File initScript) {
        List<String> command = new ArrayList<>();
        File gradlew = new File(repo, "gradlew");
        if (gradlew.isFile()) {
            command.add(TERMUX_PREFIX + "/bin/bash");
            command.add(gradlew.getAbsolutePath());
        } else {
            File localGradle = new File(TERMUX_HOME, "tools/gradle-8.13/bin/gradle");
            File termuxGradle = new File(TERMUX_PREFIX, "bin/gradle");
            if (localGradle.isFile()) {
                command.add(TERMUX_PREFIX + "/bin/bash");
                command.add(localGradle.getAbsolutePath());
            } else if (termuxGradle.isFile()) {
                command.add(termuxGradle.getAbsolutePath());
            } else {
                command.add(TERMUX_PREFIX + "/bin/bash");
                command.add("-c");
                command.add("gradle \"$@\"");
                command.add("gradle");
            }
        }
        command.add("--no-daemon");
        if (initScript != null) {
            command.add("-I");
            command.add(initScript.getAbsolutePath());
        }
        command.add("-Pandroid.aapt2FromMavenOverride=" + TERMUX_PREFIX + "/bin/aapt2");
        command.addAll(tasks);
        return command;
    }

    private SigningConfigStore.Config resolveSigningConfig(String mode) {
        boolean standalone = MODE_STANDALONE.equals(mode);
        String category = standalone
            ? SigningConfigStore.CATEGORY_STANDALONE : SigningConfigStore.CATEGORY_SPLIT;
        SigningConfigStore.Config signing = SigningConfigStore.get(this, category);
        if (standalone) {
            if (!signing.isComplete() || !new File(signing.keyStorePath).isFile()) {
                return null;
            }
            return signing;
        }
        String label = "Split";
        if (!signing.isComplete()) {
            throw new IllegalArgumentException(
                "No " + label + " signing key selected. Use the Select " + label
                    + " Key button in App Build first.");
        }
        if (!new File(signing.keyStorePath).isFile()) {
            throw new IllegalArgumentException(
                "Selected " + label + " signing key file was not found: "
                    + signing.keyStorePath);
        }
        return signing;
    }

    private File writeSigningInitScript() throws Exception {
        File script = new File(getFilesDir(), SIGNING_INIT_SCRIPT);
        try (Writer writer = new OutputStreamWriter(
                new FileOutputStream(script), StandardCharsets.UTF_8)) {
            writer.write(SIGNING_INIT_SCRIPT_CONTENT);
        }
        return script;
    }

    private void configureEnvironment(Map<String, String> env,
                                      SigningConfigStore.Config signing) {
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

        if (signing != null) {
            // Used directly by this project's app/build.gradle.
            env.put("TERMUX_TEST_KEYSTORE", signing.keyStorePath);
            env.put("TERMUX_TEST_KEY_ALIAS", signing.keyAlias);
            env.put("TERMUX_TEST_STORE_PASSWORD", signing.storePassword);
            env.put("TERMUX_TEST_KEY_PASSWORD", signing.keyPassword);

            // Used by the injected Gradle init script for standalone/other repos.
            env.put("APP_BUILD_SIGNING_STORE_FILE", signing.keyStorePath);
            env.put("APP_BUILD_SIGNING_KEY_ALIAS", signing.keyAlias);
            env.put("APP_BUILD_SIGNING_STORE_PASSWORD", signing.storePassword);
            env.put("APP_BUILD_SIGNING_KEY_PASSWORD", signing.keyPassword);
        } else {
            env.remove("TERMUX_TEST_KEYSTORE");
            env.remove("TERMUX_TEST_KEY_ALIAS");
            env.remove("TERMUX_TEST_STORE_PASSWORD");
            env.remove("TERMUX_TEST_KEY_PASSWORD");
            env.remove("APP_BUILD_SIGNING_STORE_FILE");
            env.remove("APP_BUILD_SIGNING_KEY_ALIAS");
            env.remove("APP_BUILD_SIGNING_STORE_PASSWORD");
            env.remove("APP_BUILD_SIGNING_KEY_PASSWORD");
        }
    }

    private String findJavaHome() {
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

    private File findBuiltApk(File expected, File outputDir) {
        if (expected.isFile()) return expected;
        File[] files = outputDir.listFiles();
        if (files == null) return null;
        File newest = null;
        for (File file : files) {
            if (file.isFile() && file.getName().endsWith(".apk")
                && (newest == null || file.lastModified() > newest.lastModified())) {
                newest = file;
            }
        }
        return newest;
    }

    private String formatSize(long bytes) {
        if (bytes >= 1024 * 1024) return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
        if (bytes >= 1024) return String.format("%.1f KB", bytes / 1024.0);
        return bytes + " B";
    }
}
