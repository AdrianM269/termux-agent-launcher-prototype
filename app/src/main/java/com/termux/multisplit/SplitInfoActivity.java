package com.termux.multisplit;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class SplitInfoActivity extends Activity {

    /** Metadata entry bundled inside each feature split APK. */
    private static final String SPLIT_INFO_ENTRY = "assets/split_info.properties";

    private static final int BACKGROUND = Color.parseColor("#121212");
    private static final int SURFACE = Color.parseColor("#1A1A1A");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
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

        List<SplitDetails> installed = readInstalledSplits();
        if (installed.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No feature splits installed");
            empty.setTextColor(MUTED);
            empty.setTextSize(14f);
            empty.setPadding(dp(4), dp(4), dp(4), dp(4));
            content.addView(empty);
        } else {
            TextView summary = new TextView(this);
            summary.setText("Installed splits (" + installed.size() + ")");
            summary.setTextColor(MUTED);
            summary.setTextSize(13f);
            summary.setPadding(dp(4), 0, dp(4), dp(16));
            content.addView(summary);

            for (SplitDetails details : installed) {
                content.addView(makeSplitCard(details));
            }
        }

        scroll.addView(content, new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(scroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(page);
    }

    private List<SplitDetails> readInstalledSplits() {
        List<SplitDetails> result = new ArrayList<>();
        ApplicationInfo app = getApplicationInfo();
        String[] names = app.splitNames;
        String[] dirs = app.splitSourceDirs;
        if (names == null || dirs == null) {
            return result;
        }

        int count = Math.min(names.length, dirs.length);
        for (int i = 0; i < count; i++) {
            File splitApk = new File(dirs[i]);
            SplitDetails details = new SplitDetails();
            details.splitName = names[i];

            try {
                ApkManifest.Info manifest = ApkManifest.read(splitApk);
                details.versionName = manifest.versionName;
                details.versionCode = manifest.versionCode;
            } catch (Exception ignored) {
                // Fall back to the split name without version details.
            }

            Properties properties = new Properties();
            try (ZipFile zip = new ZipFile(splitApk)) {
                ZipEntry entry = zip.getEntry(SPLIT_INFO_ENTRY);
                if (entry != null) {
                    try (InputStream input = zip.getInputStream(entry)) {
                        properties.load(input);
                    }
                }
            } catch (IOException ignored) {
                // Missing or unreadable metadata falls back to the split name.
            }

            String fallbackTitle = details.splitName;
            details.title = properties.getProperty("title", fallbackTitle).trim();
            if (details.title.isEmpty()) {
                details.title = fallbackTitle;
            }
            details.description = properties.getProperty("description", "").trim();
            result.add(details);
        }

        Collections.sort(result, (a, b) -> a.title.compareToIgnoreCase(b.title));
        return result;
    }

    private View makeSplitCard(SplitDetails details) {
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
        title.setText(details.title);
        title.setTextColor(TEXT);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView version = new TextView(this);
        version.setText(formatVersion(details));
        version.setTextColor(MUTED);
        version.setTextSize(12f);
        version.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(version);

        card.addView(header, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView meta = new TextView(this);
        meta.setText(details.splitName);
        meta.setTextColor(MUTED);
        meta.setTextSize(12f);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = dp(4);
        card.addView(meta, metaParams);

        if (!details.description.isEmpty()) {
            TextView descriptionView = new TextView(this);
            descriptionView.setText(details.description);
            descriptionView.setTextColor(TEXT);
            descriptionView.setTextSize(14f);
            LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            descParams.topMargin = dp(10);
            card.addView(descriptionView, descParams);
        }

        card.setLayoutParams(cardParams);
        return card;
    }

    private String formatVersion(SplitDetails details) {
        if (details.versionName == null || details.versionName.isEmpty()) {
            return details.versionCode > 0 ? "v? (" + details.versionCode + ")" : "";
        }
        return details.versionCode > 0
            ? "v" + details.versionName + " (" + details.versionCode + ")"
            : "v" + details.versionName;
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

    private static final class SplitDetails {
        String splitName;
        String title;
        String description;
        String versionName;
        long versionCode;
    }
}
