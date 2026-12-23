package com.termux.multisplit.feature_app_build;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;

import com.termux.multisplit.ApkManifest;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Installs a built APK, assembling the full package set for this app's own base/splits. */
final class ApkInstaller {
    private ApkInstaller() {
    }

    static String install(Context context, File apk) throws Exception {
        ApkManifest.Info info = ApkManifest.read(apk);
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL);

        boolean ownPackage = context.getPackageName().equals(info.packageName);
        if (info.splitName != null && !ownPackage) {
            throw new IllegalArgumentException(
                "Split APK belongs to " + info.packageName + ", not " + context.getPackageName());
        }
        if (ownPackage) {
            long installedVersion = getVersionCode(context.getPackageManager()
                .getPackageInfo(context.getPackageName(), 0));
            if (info.versionCode != installedVersion) {
                throw new IllegalArgumentException(
                    (info.splitName == null ? "Base" : "Split") + " version code "
                        + info.versionCode + " does not match installed version "
                        + installedVersion + ". Rebuild with the current app version.");
            }
            params.setAppPackageName(context.getPackageName());
            params.setDontKillApp(true);
        } else {
            params.setAppPackageName(info.packageName);
        }

        int sessionId = installer.createSession(params);
        boolean committed = false;
        try {
            PackageInstaller.Session session = installer.openSession(sessionId);
            try {
                if (ownPackage) {
                    ApplicationInfo app = context.getApplicationInfo();
                    File baseFile = info.splitName == null
                        ? apk : new File(app.sourceDir);
                    writeEntry(session, baseFile, "base.apk");

                    String[] names = app.splitNames;
                    String[] dirs = app.splitSourceDirs;
                    if (names != null && dirs != null) {
                        int count = Math.min(names.length, dirs.length);
                        for (int i = 0; i < count; i++) {
                            if (info.splitName == null
                                || !info.splitName.equals(names[i])) {
                                writeEntry(session, new File(dirs[i]),
                                    "split_" + names[i] + ".apk");
                            }
                        }
                    }
                    if (info.splitName != null) {
                        writeEntry(session, apk, "split_" + info.splitName + ".apk");
                    }
                } else {
                    writeEntry(session, apk, "base.apk");
                }

                Intent callback = new Intent(context, BuildInstallReceiver.class);
                PendingIntent pendingIntent = PendingIntent.getBroadcast(context, sessionId, callback,
                    PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                session.commit(pendingIntent.getIntentSender());
                committed = true;
            } finally {
                session.close();
            }
        } finally {
            if (!committed) {
                try {
                    installer.abandonSession(sessionId);
                } catch (Exception ignored) {
                }
            }
        }
        if (info.splitName != null) {
            return "Confirm split install in the system dialog...";
        }
        return ownPackage
            ? "Confirm base install in the system dialog..."
            : "Confirm standalone app install in the system dialog...";
    }

    private static void writeEntry(PackageInstaller.Session session, File file, String name)
        throws Exception {
        try (InputStream input = new FileInputStream(file);
             OutputStream output = session.openWrite(name, 0, file.length())) {
            byte[] buffer = new byte[16384];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            session.fsync(output);
        }
    }

    private static long getVersionCode(PackageInfo packageInfo) {
        return Build.VERSION.SDK_INT >= 28
            ? packageInfo.getLongVersionCode()
            : packageInfo.versionCode;
    }
}
