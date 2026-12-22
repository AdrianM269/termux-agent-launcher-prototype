package com.termux.multisplit;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

public final class MainActivity extends Activity {

    private static final int PICK_APK_REQUEST = 1001;
    private static final int PICK_SPLIT_TO_REMOVE = 1002;

    private LinearLayout root;
    private TextView statusText;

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

        boolean counterInstalled = isSplitInstalled("feature_counter");
        boolean darkInstalled = isSplitInstalled("feature_darktheme");

        if (darkInstalled) {
            root.setBackgroundColor(Color.parseColor("#1E1E1E"));
            statusText.setTextColor(Color.WHITE);
        } else {
            root.setBackgroundColor(Color.parseColor("#F5F5F5"));
            statusText.setTextColor(Color.BLACK);
        }

        root.addView(makeButton("Open Termux", v -> launchTermux()));

        if (counterInstalled) {
            root.addView(makeButton("Open Counter Split", v -> launchCounter()));
        }

        if (darkInstalled) {
            TextView darkLabel = new TextView(this);
            darkLabel.setText("Dark mode active");
            darkLabel.setTextColor(Color.WHITE);
            root.addView(darkLabel);
        }

        root.addView(makeButton("Update Base App", v -> pickApk()));
        root.addView(makeButton("Install Split (pick APK)", v -> pickApk()));
        root.addView(makeButton("Remove Split", v -> showRemovePicker()));

        refreshStatus();
    }

    private boolean isSplitInstalled(String splitName) {
        try {
            android.content.pm.ApplicationInfo info = getPackageManager().getApplicationInfo(getPackageName(), android.content.pm.PackageManager.GET_META_DATA);
            if (info.splitNames != null) {
                for (String s : info.splitNames) {
                    if (s.equals(splitName)) return true;
                }
            }
        } catch (Exception e) {
            // ignore
        }
        return false;
    }

    private Button makeButton(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(listener);
        return b;
    }

    private void refreshStatus() {
        try {
            android.content.pm.ApplicationInfo info = getPackageManager().getApplicationInfo(getPackageName(), android.content.pm.PackageManager.GET_META_DATA);
            String[] splits = info.splitNames;
            StringBuilder sb = new StringBuilder();
            sb.append("Installed: ");
            if (splits == null || splits.length == 0) {
                sb.append("none (base only)");
            } else {
                for (String s : splits) {
                    sb.append(s.replace("feature_", "")).append("  ");
                }
            }
            statusText.setText(sb.toString());
        } catch (Exception e) {
            statusText.setText("Error: " + e.getMessage());
        }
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

    private void launchCounter() {
        try {
            Intent intent = new Intent();
            intent.setClassName(getPackageName(), "com.termux.multisplit.feature_counter.CounterActivity");
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Counter split not installed.", Toast.LENGTH_LONG).show();
        }
    }

    private void pickApk() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, PICK_APK_REQUEST);
    }

    private void showRemovePicker() {
        try {
            android.content.pm.ApplicationInfo info = getPackageManager().getApplicationInfo(getPackageName(), android.content.pm.PackageManager.GET_META_DATA);
            String[] splits = info.splitNames;
            if (splits == null || splits.length == 0) {
                Toast.makeText(this, "No splits installed.", Toast.LENGTH_LONG).show();
                return;
            }
            Intent intent = new Intent(this, SplitPickerActivity.class);
            intent.putExtra("splits", splits);
            startActivityForResult(intent, PICK_SPLIT_TO_REMOVE);
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_APK_REQUEST && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                installSplitFromUri(uri);
            }
        } else if (requestCode == PICK_SPLIT_TO_REMOVE && resultCode == RESULT_OK && data != null) {
            String splitName = data.getStringExtra("selected_split");
            if (splitName != null) {
                removeSplit(splitName);
            }
        }
    }

    private void installSplitFromUri(Uri uri) {
        try {
            File tempFile = new File(getCacheDir(), "picked_split.apk");
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new java.io.FileOutputStream(tempFile)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }

            String splitName = "picked_split";
            android.content.pm.PackageInfo pi = getPackageManager().getPackageArchiveInfo(tempFile.getAbsolutePath(), 0);
            if (pi != null && pi.packageName != null) {
                String[] parts = pi.packageName.split("\\.");
                if (parts.length > 0 && parts[parts.length - 1] != null && !parts[parts.length - 1].isEmpty()) {
                    splitName = parts[parts.length - 1];
                }
            }

            if (splitName == null || splitName.isEmpty() || splitName.equals("null")) {
                splitName = "picked_split";
            }

            PackageInstaller installer = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            int sessionId = installer.createSession(params);
            PackageInstaller.Session session = installer.openSession(sessionId);

            addFileToSession(session, getApplicationInfo().sourceDir, "base.apk");

            String[] existingSplits = getApplicationInfo().splitNames;
            String[] existingDirs = getApplicationInfo().splitSourceDirs;
            if (existingSplits != null && existingDirs != null) {
                int len = Math.min(existingSplits.length, existingDirs.length);
                for (int i = 0; i < len; i++) {
                    if (existingSplits[i] != null && existingDirs[i] != null && !existingSplits[i].equals(splitName)) {
                        addFileToSession(session, existingDirs[i], existingSplits[i] + ".apk");
                    }
                }
            }

            addFileToSession(session, tempFile.getAbsolutePath(), "split_" + splitName + ".apk");

            Intent callback = new Intent(this, InstallResultReceiver.class);
            PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this, sessionId, callback, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(pendingIntent.getIntentSender());
            session.close();

            Toast.makeText(this, "Installing " + splitName + "...", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Install failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void removeSplit(String splitName) {
        try {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            int sessionId = installer.createSession(params);
            PackageInstaller.Session session = installer.openSession(sessionId);

            addFileToSession(session, getApplicationInfo().sourceDir, "base.apk");

            String[] existingSplits = getApplicationInfo().splitNames;
            String[] existingDirs = getApplicationInfo().splitSourceDirs;
            if (existingSplits != null && existingDirs != null) {
                int len = Math.min(existingSplits.length, existingDirs.length);
                for (int i = 0; i < len; i++) {
                    if (existingSplits[i] != null && existingDirs[i] != null && !existingSplits[i].equals(splitName)) {
                        addFileToSession(session, existingDirs[i], existingSplits[i] + ".apk");
                    }
                }
            }

            Intent callback = new Intent(this, InstallResultReceiver.class);
            PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this, sessionId, callback, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(pendingIntent.getIntentSender());
            session.close();

            Toast.makeText(this, "Removing " + splitName + "...", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Remove failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void addFileToSession(PackageInstaller.Session session, String filePath, String name) throws Exception {
        File file = new File(filePath);
        try (InputStream in = new FileInputStream(file);
             OutputStream out = session.openWrite(name, 0, file.length())) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            session.fsync(out);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuildUI();
    }
}
