package com.termux.multisplit.feature_secure_settings;

import com.termux.multisplit.CapabilityActivity;

/** Placeholder screen for the Secure Settings capability split. */
public final class SecureSettingsActivity extends CapabilityActivity {

    @Override
    protected String splitTitle() {
        return "Secure Settings";
    }

    @Override
    protected String requiredPermission() {
        return "android.permission.WRITE_SECURE_SETTINGS";
    }

    @Override
    protected String permissionPurpose() {
        return "Future controls for system settings. WRITE_SECURE_SETTINGS is normally granted through ADB, root, or Shizuku rather than a system dialog.";
    }
}
