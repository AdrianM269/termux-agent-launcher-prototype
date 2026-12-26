package com.termux.multisplit.feature_shortcut;

import com.termux.multisplit.CapabilityActivity;

/** Placeholder screen for the Shortcut capability split. */
public final class ShortcutActivity extends CapabilityActivity {

    @Override
    protected String splitTitle() {
        return "Shortcut";
    }

    @Override
    protected String requiredPermission() {
        return "com.android.launcher.permission.INSTALL_SHORTCUT";
    }

    @Override
    protected String permissionPurpose() {
        return "Future launcher shortcut creation. INSTALL_SHORTCUT behavior varies by launcher.";
    }
}
