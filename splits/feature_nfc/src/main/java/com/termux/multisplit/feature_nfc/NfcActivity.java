package com.termux.multisplit.feature_nfc;

import android.content.pm.PackageManager;
import com.termux.multisplit.CapabilityActivity;

/** Placeholder screen for the NFC capability split. */
public final class NfcActivity extends CapabilityActivity {

    @Override
    protected String splitTitle() {
        return "NFC";
    }

    @Override
    protected String requiredPermission() {
        return "android.permission.NFC";
    }

    @Override
    protected String permissionPurpose() {
        return "Future NFC tag and reader integration. The base rebuild also adds the optional android.hardware.nfc uses-feature entry.";
    }

    @Override
    protected String extraStatus() {
        boolean available = getPackageManager().hasSystemFeature(PackageManager.FEATURE_NFC);
        return "NFC hardware: " + (available ? "available" : "not available");
    }
}
