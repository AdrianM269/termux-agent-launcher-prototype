package com.termux.multisplit.feature_run_command;

import com.termux.multisplit.CapabilityActivity;

/** Placeholder screen for the Run Command capability split. */
public final class RunCommandActivity extends CapabilityActivity {

    @Override
    protected String splitTitle() {
        return "Run Command";
    }

    @Override
    protected String requiredPermission() {
        return "com.termux.permission.RUN_COMMAND";
    }

    @Override
    protected String permissionPurpose() {
        return "Future Termux RUN_COMMAND integration for executing shell commands from the split.";
    }
}
