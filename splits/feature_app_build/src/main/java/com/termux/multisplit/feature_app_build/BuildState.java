package com.termux.multisplit.feature_app_build;

import android.content.Context;
import android.content.SharedPreferences;

/** Shared in-process state between the build activity, service, and install receiver. */
final class BuildState {
    static final Object LOCK = new Object();

    private static final String PREFS = "app_build_state";
    private static final String KEY_STATUS = "status";
    private static final String KEY_OUTPUT = "output_path";
    private static final String KEY_LOG = "log";
    private static final String KEY_INSTALL_STATUS = "install_status";

    static boolean running;
    static String status = "Ready";
    static String outputPath = "";
    static String log = "";

    static boolean installing;
    static String installStatus = "";

    private static SharedPreferences prefs;
    private static boolean loaded;
    private static Context appContext;

    private BuildState() {
    }

    static void init(Context context) {
        synchronized (LOCK) {
            appContext = context.getApplicationContext();
            prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (!loaded && !running && !installing) {
                loaded = true;
                status = prefs.getString(KEY_STATUS, "Ready");
                outputPath = prefs.getString(KEY_OUTPUT, "");
                log = prefs.getString(KEY_LOG, "");
                installStatus = prefs.getString(KEY_INSTALL_STATUS, "");
            }
        }
    }

    private static void saveLocked() {
        if (prefs == null) return;
        prefs.edit()
            .putString(KEY_STATUS, status)
            .putString(KEY_OUTPUT, outputPath)
            .putString(KEY_LOG, log)
            .putString(KEY_INSTALL_STATUS, installStatus)
            .apply();
    }

    static void reset(String initialStatus) {
        synchronized (LOCK) {
            running = true;
            status = initialStatus;
            outputPath = "";
            log = "";
            installStatus = "";
            loaded = true;
            saveLocked();
        }
    }

    static void appendLog(String text) {
        synchronized (LOCK) {
            log = log + text;
            if (log.length() > 200000) {
                log = log.substring(log.length() - 200000);
            }
        }
    }

    static void finish(boolean success, String message, String output) {
        synchronized (LOCK) {
            running = false;
            status = message;
            outputPath = output == null ? "" : output;
            saveLocked();
        }
    }

    static String getStatus() {
        synchronized (LOCK) {
            return status;
        }
    }

    static String getOutputPath() {
        synchronized (LOCK) {
            return outputPath;
        }
    }

    static String getLog() {
        synchronized (LOCK) {
            return log;
        }
    }

    static boolean isRunning() {
        synchronized (LOCK) {
            return running;
        }
    }

    static void startInstall(String message) {
        synchronized (LOCK) {
            installing = true;
            installStatus = message;
            saveLocked();
        }
    }

    static void setInstallStatus(String message) {
        synchronized (LOCK) {
            installStatus = message;
            saveLocked();
        }
    }

    static void finishInstall(boolean success, String message) {
        synchronized (LOCK) {
            installing = false;
            installStatus = message;
            saveLocked();
        }
    }

    static boolean isInstalling() {
        synchronized (LOCK) {
            return installing;
        }
    }

    static String getInstallStatus() {
        synchronized (LOCK) {
            return installStatus;
        }
    }
}
