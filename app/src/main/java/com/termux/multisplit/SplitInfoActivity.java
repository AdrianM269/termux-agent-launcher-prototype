package com.termux.multisplit;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class SplitInfoActivity extends Activity {

    private static final String[] SPLIT_NAMES = {
        "feature_demo",
        "feature_counter"
    };

    private static final String[] SPLIT_TITLES = {
        "Demo Split",
        "Counter Split"
    };

    private static final String[] SPLIT_DESCRIPTIONS = {
        "Launches the demo feature split screen.",
        "Opens a simple counter test screen."
    };

    private static final int BACKGROUND = Color.parseColor("#121212");
    private static final int SURFACE = Color.parseColor("#1A1A1A");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int ACCENT = Color.parseColor("#4ADE80");
    private static final int BORDER = Color.parseColor("#333333");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BACKGROUND);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(8), dp(8), dp(8), dp(8));

        ImageButton back = makeIconButton(R.drawable.ic_back, "Back", v -> finish());
        topBar.addView(back);

        TextView title = new TextView(this);
        title.setText("Splits Info");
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

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(20), dp(20), dp(20));

        String versionName = "unknown";
        long versionCode = 0;
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            versionName = info.versionName == null ? "unknown" : info.versionName;
            versionCode = getVersionCode(info);
        } catch (Exception ignored) {
            // Fall back to unknown version labels.
        }

        TextView summary = new TextView(this);
        summary.setText("Termux-Multisplit  v" + versionName + "  (versionCode "
            + versionCode + ")");
        summary.setTextColor(MUTED);
        summary.setTextSize(13f);
        summary.setPadding(dp(4), 0, dp(4), dp(16));
        content.addView(summary);

        for (int i = 0; i < SPLIT_NAMES.length; i++) {
            content.addView(makeSplitCard(
                SPLIT_TITLES[i],
                SPLIT_NAMES[i],
                versionName,
                SPLIT_DESCRIPTIONS[i],
                isSplitInstalled(SPLIT_NAMES[i])));
        }

        scroll.addView(content, new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(scroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(page);
    }

    private View makeSplitCard(String titleText, String splitName, String versionName,
                               String description, boolean installed) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(SURFACE);
        shape.setCornerRadius(dp(12));
        shape.setStroke(dp(1), BORDER);
        card.setBackground(shape);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(12);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(TEXT);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView status = new TextView(this);
        status.setText(installed ? "Installed" : "Not installed");
        status.setTextColor(installed ? ACCENT : MUTED);
        status.setTextSize(12f);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(status);

        card.addView(header, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView meta = new TextView(this);
        meta.setText(splitName + "  •  v" + versionName);
        meta.setTextColor(MUTED);
        meta.setTextSize(12f);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = dp(4);
        card.addView(meta, metaParams);

        TextView descriptionView = new TextView(this);
        descriptionView.setText(description);
        descriptionView.setTextColor(TEXT);
        descriptionView.setTextSize(14f);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(10);
        card.addView(descriptionView, descParams);

        card.setLayoutParams(cardParams);
        return card;
    }

    private boolean isSplitInstalled(String splitName) {
        String[] splits = getApplicationInfo().splitNames;
        if (splits != null) {
            for (String split : splits) {
                if (splitName.equals(split)) return true;
            }
        }
        return false;
    }

    private long getVersionCode(PackageInfo packageInfo) {
        return Build.VERSION.SDK_INT >= 28
            ? packageInfo.getLongVersionCode()
            : packageInfo.versionCode;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private ImageButton makeIconButton(int iconRes, String description,
                                       View.OnClickListener listener) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(iconRes);
        button.setContentDescription(description);
        button.setColorFilter(TEXT);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setPadding(dp(10), dp(10), dp(10), dp(10));
        TypedValue value = new TypedValue();
        if (getTheme().resolveAttribute(
            android.R.attr.selectableItemBackgroundBorderless, value, true)) {
            button.setBackgroundResource(value.resourceId);
        } else {
            button.setBackgroundColor(Color.TRANSPARENT);
        }
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        button.setOnClickListener(listener);
        return button;
    }
}
