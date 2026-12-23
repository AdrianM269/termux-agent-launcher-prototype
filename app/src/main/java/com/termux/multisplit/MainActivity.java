package com.termux.multisplit;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {

    private static final int PICK_FEATURE_APKS = 1001;
    private static final int PICK_PACKAGE_SET = 1002;
    private static final int PICK_SPLIT_TO_REMOVE = 1003;
    private static final Pattern VALID_SPLIT_NAME = Pattern.compile("[A-Za-z0-9_.]+");

    private LinearLayout root;
    private TextView statusText;
    private boolean packageChangeReceiverRegistered;
    private final BroadcastReceiver packageChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_PACKAGE_REPLACED.equals(intent.getAction())) {
                Uri data = intent.getData();
                if (data != null && getPackageName().equals(data.getSchemeSpecificPart())) {
                    rebuildUI();
                }
            } else if (InstallResultReceiver.ACTION_INSTALL_FINISHED.equals(intent.getAction())) {
                // PackageManager may deliver ACTION_PACKAGE_REPLACED slightly later, which
                // updates the cached ApplicationInfo and split class loader.
                statusText.postDelayed(() -> rebuildUI(), 500);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);

        statusText = new TextView(this);
        statusText.setTextSize(14f);
        root.addView(statusText);

        rebuildUI();
        setContentView(root);
    }

    private void rebuildUI() {
        while (root.getChildCount() > 1) {
            root.removeViewAt(1);
        }

        boolean darkInstalled = isSplitInstalled("feature_darktheme");

        if (darkInstalled) {
            root.setBackgroundColor(Color.parseColor("#1E1E1E"));
            statusText.setTextColor(Color.WHITE);
        } else {
            root.setBackgroundColor(Color.parseColor("#F5F5F5"));
            statusText.setTextColor(Color.BLACK);
        }

        root.addView(makeButton("Open Termux", v -> launchTermux()));
        root.addView(makeButton("Open Demo Split", v -> launchSplit(
            "feature_demo", "com.termux.multisplit.feature_demo.FeatureDemoActivity", "Demo")));
        root.addView(makeButton("Open Counter Split", v -> launchSplit(
            "feature_counter", "com.termux.multisplit.feature_counter.CounterActivity", "Counter")));

        if (darkInstalled) {
            TextView darkLabel = new TextView(this);
            darkLabel.setText("Dark mode active");
            darkLabel.setTextColor(Color.WHITE);
            root.addView(darkLabel);
        }

        root.addView(makeButton("Replace Package Set (select base + features)", v -> pickApks(PICK_PACKAGE_SET)));
        root.addView(makeButton("Install/Update Feature Splits", v -> pickApks(PICK_FEATURE_APKS)));
        root.addView(makeButton("Remove Split", v -> showRemovePicker()));

        refreshStatus();
    }

    private boolean isSplitInstalled(String splitName) {
        String[] splits = getApplicationInfo().splitNames;
        if (splits != null) {
            for (String split : splits) {
                if (splitName.equals(split)) return true;
            }
        }
        return false;
    }

    private Button makeButton(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(listener);
        return button;
    }

    private void refreshStatus() {
        String[] splits = getApplicationInfo().splitNames;
        StringBuilder status = new StringBuilder("Installed: ");
        if (splits == null || splits.length == 0) {
            status.append("none (base only)");
        } else {
            for (String split : splits) {
                status.append(split).append("  ");
            }
        }
        statusText.setText(status.toString());
    }

    private void launchTermux() {
        Intent launchIntent = getPackageManager().getLaunchIntentForPackage("com.termux");
        if (launchIntent == null) {
            Toast.makeText(this, "Termux is not installed.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            startActivity(launchIntent);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, "Unable to open Termux.", Toast.LENGTH_LONG).show();
        }
    }

    private void launchSplit(String splitName, String activityName, String label) {
        if (!isSplitInstalled(splitName)) {
            Toast.makeText(this, label + " split not installed.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent intent = new Intent();
            intent.setClassName(getPackageName(), activityName);
            if (intent.resolveActivity(getPackageManager()) == null) {
                Toast.makeText(this, label + " split not installed.", Toast.LENGTH_LONG).show();
                return;
            }
            startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, label + " split not installed.", Toast.LENGTH_LONG).show();
        }
    }

    private void pickApks(int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/vnd.android.package-archive");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(intent, requestCode);
    }

    private void showRemovePicker() {
        String[] splits = getApplicationInfo().splitNames;
        if (splits == null || splits.length == 0) {
            Toast.makeText(this, "No splits installed.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(this, SplitPickerActivity.class);
        intent.putExtra("splits", splits);
        startActivityForResult(intent, PICK_SPLIT_TO_REMOVE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_SPLIT_TO_REMOVE && resultCode == RESULT_OK && data != null) {
            String splitName = data.getStringExtra("selected_split");
            if (splitName != null) removeSplit(splitName);
            return;
        }
        if ((requestCode != PICK_FEATURE_APKS && requestCode != PICK_PACKAGE_SET)
            || resultCode != RESULT_OK || data == null) {
            return;
        }

        List<Uri> selected = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                selected.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            selected.add(data.getData());
        }
        if (selected.isEmpty()) {
            Toast.makeText(this, "No APKs selected.", Toast.LENGTH_LONG).show();
        } else if (requestCode == PICK_PACKAGE_SET) {
            replacePackageSet(selected);
        } else {
            installFeatureSplits(selected);
        }
    }

    private void replacePackageSet(List<Uri> uris) {
        try {
            List<ApkFile> apks = readApks(uris);
            ApkFile base = null;
            Set<String> splitNames = new HashSet<>();
            for (ApkFile apk : apks) {
                if (!getPackageName().equals(apk.manifest.packageName)) {
                    throw new IllegalArgumentException("Every APK must belong to " + getPackageName() + ".");
                }
                String splitName = apk.splitName;
                if (splitName == null) {
                    if (base != null) throw new IllegalArgumentException("Select exactly one base APK.");
                    base = apk;
                } else {
                    validateSplitName(splitName);
                    if (!splitNames.add(splitName)) {
                        throw new IllegalArgumentException("Duplicate split: " + splitName);
                    }
                }
            }
            if (base == null) throw new IllegalArgumentException("Select a base APK and any feature APKs.");
            long versionCode = base.manifest.versionCode;
            for (ApkFile apk : apks) {
                if (apk.manifest.versionCode != versionCode) {
                    throw new IllegalArgumentException("All APKs must have matching version codes.");
                }
            }
            long installedVersion = getVersionCode(getPackageManager().getPackageInfo(getPackageName(), 0));
            if (versionCode < installedVersion) {
                shareDowngradePackageSet(uris);
                return;
            }

            List<ApkFile> ordered = new ArrayList<>();
            ordered.add(base);
            for (ApkFile apk : apks) {
                if (apk != base) ordered.add(apk);
            }
            commitApkSet(ordered, "Replacing package set...");
        } catch (Exception exception) {
            showError("Package set rejected: ", exception);
        }
    }

    private void shareDowngradePackageSet(List<Uri> uris) {
        Intent share = new Intent(Intent.ACTION_SEND_MULTIPLE);
        share.setType("application/vnd.android.package-archive");
        share.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        ClipData clipData = new ClipData(
            "APK package set",
            new String[]{"application/vnd.android.package-archive"},
            new ClipData.Item(uris.get(0)));
        for (int i = 1; i < uris.size(); i++) {
            clipData.addItem(new ClipData.Item(uris.get(i)));
        }
        share.setClipData(clipData);

        Intent chooser = Intent.createChooser(share, "Install downgraded package set");
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(chooser);
    }

    private void installFeatureSplits(List<Uri> uris) {
        try {
            List<ApkFile> selected = readApks(uris);
            long installedVersion = getVersionCode(getPackageManager().getPackageInfo(getPackageName(), 0));
            Set<String> splitNames = new HashSet<>();
            for (ApkFile apk : selected) {
                if (!getPackageName().equals(apk.manifest.packageName)) {
                    throw new IllegalArgumentException("Every APK must belong to " + getPackageName() + ".");
                }
                String splitName = apk.splitName;
                if (splitName == null) {
                    throw new IllegalArgumentException("Select feature split APKs, not a base APK.");
                }
                validateSplitName(splitName);
                if (!splitNames.add(splitName)) {
                    throw new IllegalArgumentException("Duplicate split: " + splitName);
                }
                if (apk.manifest.versionCode != installedVersion) {
                    throw new IllegalArgumentException("Feature APK version codes must match the installed base.");
                }
            }

            List<ApkFile> packageSet = getInstalledPackageSet(splitNames);
            packageSet.addAll(selected);
            commitApkSet(packageSet, "Installing/updating feature splits...");
        } catch (Exception exception) {
            showError("Feature install rejected: ", exception);
        }
    }

    private List<ApkFile> readApks(List<Uri> uris) throws Exception {
        List<ApkFile> apks = new ArrayList<>();
        for (int i = 0; i < uris.size(); i++) {
            File file = new File(getCacheDir(), "selected_apk_" + i + ".apk");
            try (InputStream input = getContentResolver().openInputStream(uris.get(i));
                 OutputStream output = new FileOutputStream(file)) {
                if (input == null) throw new IllegalArgumentException("Unable to read a selected APK.");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            ApkManifest.Info manifest;
            try {
                manifest = ApkManifest.read(file);
            } catch (Exception exception) {
                throw new IllegalArgumentException("A selected file is not a readable APK.");
            }
            apks.add(ApkFile.selected(file, manifest));
        }
        return apks;
    }

    private long getVersionCode(PackageInfo packageInfo) {
        return Build.VERSION.SDK_INT >= 28 ? packageInfo.getLongVersionCode() : packageInfo.versionCode;
    }

    private void validateSplitName(String splitName) {
        if (splitName.isEmpty() || !VALID_SPLIT_NAME.matcher(splitName).matches()) {
            throw new IllegalArgumentException("Invalid feature split name: " + splitName);
        }
    }

    private List<ApkFile> getInstalledPackageSet(Set<String> replacedSplits) throws Exception {
        ApplicationInfo app = getApplicationInfo();
        List<ApkFile> packageSet = new ArrayList<>();
        packageSet.add(ApkFile.installed(new File(app.sourceDir), null));
        String[] names = app.splitNames;
        String[] paths = app.splitSourceDirs;
        if (names != null && paths != null) {
            if (names.length != paths.length) {
                throw new IllegalStateException("Installed split metadata is inconsistent.");
            }
            for (int i = 0; i < names.length; i++) {
                if (!replacedSplits.contains(names[i])) {
                    packageSet.add(ApkFile.installed(new File(paths[i]), names[i]));
                }
            }
        }
        return packageSet;
    }

    private void removeSplit(String splitName) {
        try {
            ApplicationInfo app = getApplicationInfo();
            String[] names = app.splitNames;
            String[] paths = app.splitSourceDirs;
            if (names == null || paths == null || names.length != paths.length) {
                throw new IllegalStateException("Installed split metadata is unavailable.");
            }
            List<ApkFile> packageSet = new ArrayList<>();
            packageSet.add(ApkFile.installed(new File(app.sourceDir), null));
            boolean found = false;
            for (int i = 0; i < names.length; i++) {
                if (names[i].equals(splitName)) {
                    found = true;
                } else {
                    packageSet.add(ApkFile.installed(new File(paths[i]), names[i]));
                }
            }
            if (!found) throw new IllegalArgumentException("That split is no longer installed.");
            commitApkSet(packageSet, "Removing " + splitName + "...");
        } catch (Exception exception) {
            showError("Remove failed: ", exception);
        }
    }

    private void commitApkSet(List<ApkFile> packageSet, String message) throws Exception {
        PackageInstaller installer = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
            new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(getPackageName());
        params.setDontKillApp(true);
        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = null;
        try {
            session = installer.openSession(sessionId);
            Set<String> writtenSplits = new HashSet<>();
            boolean wroteBase = false;
            for (ApkFile apk : packageSet) {
                String splitName = apk.splitName;
                String entryName;
                if (splitName == null) {
                    if (wroteBase) throw new IllegalArgumentException("Package set contains multiple base APKs.");
                    wroteBase = true;
                    entryName = "base.apk";
                } else {
                    validateSplitName(splitName);
                    if (!writtenSplits.add(splitName)) {
                        throw new IllegalArgumentException("Package set contains duplicate split: " + splitName);
                    }
                    entryName = "split_" + splitName + ".apk";
                }
                addFileToSession(session, apk.file, entryName);
            }
            if (!wroteBase) throw new IllegalArgumentException("Package set does not contain a base APK.");

            Intent callback = new Intent(this, InstallResultReceiver.class);
            PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this, sessionId, callback, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(pendingIntent.getIntentSender());
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        } catch (Exception exception) {
            installer.abandonSession(sessionId);
            throw exception;
        } finally {
            if (session != null) session.close();
        }
    }

    private void addFileToSession(PackageInstaller.Session session, File file, String name) throws Exception {
        try (InputStream input = new FileInputStream(file);
             OutputStream output = session.openWrite(name, 0, file.length())) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            session.fsync(output);
        }
    }

    private void showError(String prefix, Exception exception) {
        String message = exception.getMessage();
        Toast.makeText(this, prefix + (message == null ? exception.getClass().getSimpleName() : message),
            Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!packageChangeReceiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(InstallResultReceiver.ACTION_INSTALL_FINISHED);
            filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(packageChangeReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(packageChangeReceiver, filter);
            }
            packageChangeReceiverRegistered = true;
        }
    }

    @Override
    protected void onStop() {
        if (packageChangeReceiverRegistered) {
            unregisterReceiver(packageChangeReceiver);
            packageChangeReceiverRegistered = false;
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuildUI();
    }

    private static final class ApkFile {
        final File file;
        final ApkManifest.Info manifest;
        final String splitName;

        private ApkFile(File file, ApkManifest.Info manifest, String splitName) {
            this.file = file;
            this.manifest = manifest;
            this.splitName = splitName;
        }

        static ApkFile selected(File file, ApkManifest.Info manifest) {
            return new ApkFile(file, manifest, manifest.splitName);
        }

        static ApkFile installed(File file, String splitName) {
            return new ApkFile(file, null, splitName);
        }
    }
}
