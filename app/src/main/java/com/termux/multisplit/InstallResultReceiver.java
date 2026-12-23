package com.termux.multisplit;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

public class InstallResultReceiver extends BroadcastReceiver {

    static final String ACTION_INSTALL_FINISHED = "com.termux.multisplit.INSTALL_FINISHED";

    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (message == null) message = "unknown";

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirmIntent = null;
            if (Build.VERSION.SDK_INT >= 33) {
                confirmIntent = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
            } else {
                confirmIntent = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            }
            if (confirmIntent != null) {
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(confirmIntent);
            } else {
                Toast.makeText(context, "No confirmation intent received", Toast.LENGTH_LONG).show();
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            Toast.makeText(context, "Package set installed.", Toast.LENGTH_LONG).show();
            // Keep the app process alive. The system updates the LoadedApk/class loader and
            // sends ACTION_PACKAGE_REPLACED, then MainActivity refreshes its UI in place.
            context.sendBroadcast(new Intent(ACTION_INSTALL_FINISHED).setPackage(context.getPackageName()));
        } else {
            Toast.makeText(context, "Install failed (" + status + "): " + message, Toast.LENGTH_LONG).show();
        }
    }
}
