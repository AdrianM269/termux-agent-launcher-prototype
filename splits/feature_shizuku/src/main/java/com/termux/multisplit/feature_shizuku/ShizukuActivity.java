package com.termux.multisplit.feature_shizuku;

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
 * Placeholder screen for the Shizuku split. The split declares
 * moe.shizuku.manager.permission.API_V23 in split_info.properties so the base manifest
 * gains it before this split is installed; the actual Shizuku binder integration comes later.
 */
public final class ShizukuActivity extends Activity {
    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final String SHIZUKU_PERMISSION =
        "moe.shizuku.manager.permission.API_V23";

    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int SURFACE = Color.parseColor("#161616");
    private static final int BORDER = Color.parseColor("#333333");

    private TextView statusView;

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
        title.setText("Shizuku");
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
        heading.setText("Shizuku privileged bridge");
        heading.setTextColor(TEXT);
        heading.setTextSize(18f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setGravity(Gravity.CENTER);
        content.addView(heading);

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
        buttonBg.setColor(Color.parseColor("#252525"));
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
        PackageManager pm = getPackageManager();
        String managerStatus;
        try {
            PackageInfo info = pm.getPackageInfo(SHIZUKU_PACKAGE, 0);
            managerStatus = "installed"
                + (info.versionName == null ? "" : " (v" + info.versionName + ")");
        } catch (PackageManager.NameNotFoundException exception) {
            managerStatus = "not installed";
        }
        boolean granted = Build.VERSION.SDK_INT < 23
            || checkSelfPermission(SHIZUKU_PERMISSION) == PackageManager.PERMISSION_GRANTED;
        statusView.setText(
            "Shizuku Manager: " + managerStatus + "\n\n"
                + "Base manifest permission:\n" + SHIZUKU_PERMISSION + "\n"
                + (granted ? "Android grant: granted" : "Android grant: not granted yet")
                + "\n\nShizuku API integration will be wired up here later.");
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
