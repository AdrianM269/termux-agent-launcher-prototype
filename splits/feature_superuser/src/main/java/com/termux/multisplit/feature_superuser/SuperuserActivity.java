package com.termux.multisplit.feature_superuser;

import com.termux.multisplit.CapabilityActivity;

/** Placeholder screen for the Superuser capability split. */
public final class SuperuserActivity extends CapabilityActivity {

    @Override
    protected String splitTitle() {
        return "Superuser";
    }

    @Override
    protected String requiredPermission() {
        return "android.permission.ACCESS_SUPERUSER";
    }

    @Override
    protected String permissionPurpose() {
        return "Future root-manager integration. ACCESS_SUPERUSER is a third-party permission; grant it from a compatible root manager or the command shown in the dashboard.";
    }
}
