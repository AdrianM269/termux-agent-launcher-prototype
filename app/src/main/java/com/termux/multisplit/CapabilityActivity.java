package com.termux.multisplit;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Shared placeholder screen for capability-test splits. Subclasses only supply the split title,
 * the permission they declare, and optional detail text.
 */
public abstract class CapabilityActivity extends Activity {

    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int SURFACE = Color.parseColor("#161616");
    private static final int BORDER = Color.parseColor("#333333");
    private static final int ACCENT = Color.parseColor("#252525");

    private TextView statusView;

    protected abstract String splitTitle();

    protected abstract String requiredPermission();

    protected String permissionPurpose() {
        return "";
    }

    protected String extraStatus() {
        return null;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.BLACK);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(8), dp(12), dp(8));

        TextView back = new TextView(this);
        back.setText("< Back");
        back.setTextColor(TEXT);
        back.setTextSize(15f);
        back.setPadding(dp(8), dp(8), dp(8), dp(8));
        back.setOnClickListener(v -> finish());
        topBar.addView(back);

        TextView title = new TextView(this);
        title.setText(splitTitle());
        title.setTextColor(TEXT);
        title.setTextSize(20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMarginStart(dp(8));
        topBar.addView(title, titleParams);
        page.addView(topBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        page.addView(divider, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(24), dp(24), dp(24), dp(24));
        content.setBackgroundColor(Color.BLACK);

        TextView heading = new TextView(this);
        heading.setText(splitTitle());
        heading.setTextColor(TEXT);
        heading.setTextSize(18f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setGravity(Gravity.CENTER);
        content.addView(heading);

        String purpose = permissionPurpose();
        if (purpose != null && !purpose.trim().isEmpty()) {
            TextView purposeView = new TextView(this);
            purposeView.setText(purpose.trim());
            purposeView.setTextColor(MUTED);
            purposeView.setTextSize(13f);
            purposeView.setGravity(Gravity.CENTER);
            purposeView.setLineSpacing(0f, 1.15f);
            LinearLayout.LayoutParams purposeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            purposeParams.topMargin = dp(10);
            content.addView(purposeView, purposeParams);
        }

        statusView = new TextView(this);
        statusView.setTextColor(TEXT);
        statusView.setTextSize(13f);
        statusView.setGravity(Gravity.CENTER);
        statusView.setLineSpacing(0f, 1.15f);
        statusView.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable card = new GradientDrawable();
        card.setColor(SURFACE);
        card.setCornerRadius(dp(12));
        card.setStroke(dp(1), BORDER);
        statusView.setBackground(card);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(16);
        content.addView(statusView, statusParams);

        Button refresh = new Button(this);
        refresh.setText("Refresh status");
        refresh.setAllCaps(false);
        refresh.setTextColor(TEXT);
        refresh.setTextSize(14f);
        refresh.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable buttonBg = new GradientDrawable();
        buttonBg.setColor(ACCENT);
        buttonBg.setCornerRadius(dp(12));
        buttonBg.setStroke(dp(1), BORDER);
        refresh.setBackground(buttonBg);
        if (Build.VERSION.SDK_INT >= 21) refresh.setStateListAnimator(null);
        refresh.setOnClickListener(v -> refreshStatus());
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonParams.topMargin = dp(16);
        content.addView(refresh, buttonParams);

        page.addView(content, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        String permission = requiredPermission();
        boolean requested = false;
        boolean granted = false;
        try {
            PackageInfo info = getPackageManager().getPackageInfo(
                getPackageName(), PackageManager.GET_PERMISSIONS);
            String[] names = info.requestedPermissions;
            int[] flags = info.requestedPermissionsFlags;
            if (names != null) {
                for (int i = 0; i < names.length; i++) {
                    if (permission.equals(names[i])) {
                        requested = true;
                        granted = flags != null && i < flags.length
                            && (flags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
            // Fall back to the runtime check below.
        }
        if (Build.VERSION.SDK_INT >= 23
            && checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            granted = true;
        }

        StringBuilder text = new StringBuilder();
        text.append("Required permission:\n").append(permission).append("\n\n");
        text.append("Base manifest: ")
            .append(requested ? "declared" : "not declared")
            .append("\nAndroid grant: ")
            .append(requested ? (granted ? "granted" : "not granted") : "not requested");
        String extra = extraStatus();
        if (extra != null && !extra.trim().isEmpty()) {
            text.append("\n\n").append(extra.trim());
        }
        text.append("\n\nIntegration will be wired up here later.");
        statusView.setText(text.toString());
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
