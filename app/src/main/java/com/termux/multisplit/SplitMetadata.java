package com.termux.multisplit;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;

import java.io.File;
import java.io.InputStream;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Metadata used to render a split's home tile. Everything comes from the split APK itself, so the
 * base app does not need to hardcode titles, icons, colors, or activity class names.
 */
final class SplitMetadata {

    private static final String SPLIT_INFO_ENTRY = "assets/split_info.properties";
    private static final String ASSETS_PREFIX = "assets/";
    private static final int[] FALLBACK_COLORS = {
        Color.rgb(176, 107, 46),
        Color.rgb(36, 122, 138),
        Color.rgb(106, 86, 163),
        Color.rgb(67, 56, 202),
        Color.rgb(185, 28, 28),
        Color.rgb(15, 118, 110),
        Color.rgb(71, 85, 105),
        Color.rgb(3, 105, 161),
        Color.rgb(190, 24, 93)
    };

    final String splitName;
    final String title;
    final String description;
    final String activityName;
    final int color;
    final Bitmap icon;

    private SplitMetadata(String splitName, String title, String description,
                          String activityName, int color, Bitmap icon) {
        this.splitName = splitName;
        this.title = title;
        this.description = description;
        this.activityName = activityName;
        this.color = color;
        this.icon = icon;
    }

    static SplitMetadata read(String splitName, File apk) {
        Properties properties = new Properties();
        Bitmap icon = null;
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry infoEntry = zip.getEntry(SPLIT_INFO_ENTRY);
            if (infoEntry != null) {
                try (InputStream input = zip.getInputStream(infoEntry)) {
                    properties.load(input);
                }
            }
            String iconName = properties.getProperty("tile_icon", "").trim();
            if (isSafeAssetName(iconName)) {
                ZipEntry iconEntry = zip.getEntry(ASSETS_PREFIX + iconName);
                if (iconEntry != null) {
                    try (InputStream input = zip.getInputStream(iconEntry)) {
                        icon = BitmapFactory.decodeStream(input);
                    }
                }
            }
        } catch (Exception ignored) {
            // Missing metadata falls back to the split name and generic tile styling.
        }

        String title = trim(properties.getProperty("title"));
        if (title.isEmpty()) {
            title = splitName;
        }
        String description = trim(properties.getProperty("description"));
        String activityName = trim(properties.getProperty("activity"));
        int color = parseColor(properties.getProperty("tile_color"), fallbackColor(splitName));
        return new SplitMetadata(splitName, title, description, activityName, color, icon);
    }

    private static boolean isSafeAssetName(String name) {
        return !name.isEmpty()
            && !name.startsWith("/")
            && !name.contains("..")
            && !name.contains("\\");
    }

    private static int parseColor(String raw, int fallback) {
        if (raw == null) {
            return fallback;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return fallback;
        }
        if (!value.startsWith("#")) {
            value = "#" + value;
        }
        try {
            return Color.parseColor(value);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    private static int fallbackColor(String splitName) {
        int index = (splitName.hashCode() & 0x7fffffff) % FALLBACK_COLORS.length;
        return FALLBACK_COLORS[index];
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
