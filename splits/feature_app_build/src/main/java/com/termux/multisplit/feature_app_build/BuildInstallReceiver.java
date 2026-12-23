package com.termux.multisplit.feature_app_build;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

/** Receives PackageInstaller confirmation/results for the App Build install button. */
public final class BuildInstallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        BuildState.init(context);
        int status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (message == null) message = "unknown";

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            BuildState.setInstallStatus("Confirm installation in the system dialog...");
            Intent confirm = null;
            if (Build.VERSION.SDK_INT >= 33) {
                confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
            } else {
                confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            }
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(confirm);
            } else {
                BuildState.finishInstall(false, "No install confirmation intent received.");
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            BuildState.finishInstall(true, "Installed successfully.");
            Toast.makeText(context, "APK installed.", Toast.LENGTH_LONG).show();
        } else {
            String text = "Install failed (" + status + "): " + message;
            BuildState.finishInstall(false, text);
            Toast.makeText(context, text, Toast.LENGTH_LONG).show();
        }
    }
}
