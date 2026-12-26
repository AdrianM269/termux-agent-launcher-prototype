package com.termux.multisplit.feature_app_build;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Renders Android vector drawables without needing a compiled resource ID and
 * rewrites their tint. Ported from AndroidCodeStudio's Asset Studio
 * (ColorUtils / VectorRenderer, GPL-3.0).
 */
final class VectorUtils {
    static final int DEFAULT_TINT = 0xFFF3F4F6;

    private static final Pattern TINT_ATTR = Pattern.compile("android:tint=\"[^\"]*\"");

    private VectorUtils() {
    }

    static Bitmap renderXml(String xmlContent, int size, Integer overrideTint, int defaultTint) {
        if (xmlContent == null || xmlContent.trim().isEmpty() || size <= 0) {
            return null;
        }
        try {
            float viewportWidth = 24f;
            float viewportHeight = 24f;
            Integer vectorTint = null;
            List<VectorPath> paths = new ArrayList<>();

            XmlPullParser parser = android.util.Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            parser.setInput(new ByteArrayInputStream(xmlContent.getBytes(StandardCharsets.UTF_8)), "UTF-8");

            int eventType = parser.getEventType();
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    if ("vector".equals(name)) {
                        for (int i = 0; i < parser.getAttributeCount(); i++) {
                            String attr = parser.getAttributeName(i);
                            String value = parser.getAttributeValue(i);
                            if ("viewportWidth".equals(attr)) {
                                viewportWidth = parseFloat(value, 24f);
                            } else if ("viewportHeight".equals(attr)) {
                                viewportHeight = parseFloat(value, 24f);
                            } else if ("tint".equals(attr)) {
                                vectorTint = parseColor(value, defaultTint);
                            }
                        }
                    } else if ("path".equals(name)) {
                        String pathData = "";
                        int fillColor = Color.BLACK;
                        int strokeColor = Color.TRANSPARENT;
                        float strokeWidth = 0f;
                        float fillAlpha = 1f;
                        float strokeAlpha = 1f;
                        for (int i = 0; i < parser.getAttributeCount(); i++) {
                            String attr = parser.getAttributeName(i);
                            String value = parser.getAttributeValue(i);
                            if ("pathData".equals(attr)) {
                                pathData = value;
                            } else if ("fillColor".equals(attr)) {
                                Integer parsed = parseColor(value, defaultTint);
                                fillColor = parsed == null ? Color.TRANSPARENT : parsed;
                            } else if ("strokeColor".equals(attr)) {
                                Integer parsed = parseColor(value, defaultTint);
                                strokeColor = parsed == null ? Color.TRANSPARENT : parsed;
                            } else if ("strokeWidth".equals(attr)) {
                                strokeWidth = parseFloat(value, 0f);
                            } else if ("fillAlpha".equals(attr)) {
                                fillAlpha = parseFloat(value, 1f);
                            } else if ("strokeAlpha".equals(attr)) {
                                strokeAlpha = parseFloat(value, 1f);
                            }
                        }
                        if (!pathData.isEmpty()) {
                            paths.add(new VectorPath(pathData, fillColor, strokeColor,
                                strokeWidth, fillAlpha, strokeAlpha));
                        }
                    } else if ("group".equals(name)) {
                        // Material Icons entries do not use groups; ignore nested details safely.
                    }
                }
                eventType = parser.next();
            }

            if (viewportWidth <= 0f) viewportWidth = 24f;
            if (viewportHeight <= 0f) viewportHeight = 24f;

            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.TRANSPARENT);

            float scaleX = size / viewportWidth;
            float scaleY = size / viewportHeight;
            float scale = Math.min(scaleX, scaleY);

            canvas.save();
            canvas.scale(scale, scale);
            canvas.translate((size / scale - viewportWidth) / 2f,
                (size / scale - viewportHeight) / 2f);

            Integer finalTint = overrideTint != null ? overrideTint : vectorTint;
            for (VectorPath vectorPath : paths) {
                try {
                    Path path = SmallPathParser.parse(vectorPath.pathData);
                    if (path == null) continue;

                    int fillColor = finalTint != null ? finalTint : vectorPath.fillColor;
                    if (fillColor != Color.TRANSPARENT) {
                        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                        fillPaint.setStyle(Paint.Style.FILL);
                        fillPaint.setColor(applyAlpha(fillColor, vectorPath.fillAlpha));
                        canvas.drawPath(path, fillPaint);
                    }

                    if (vectorPath.strokeColor != Color.TRANSPARENT && vectorPath.strokeWidth > 0f) {
                        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                        strokePaint.setStyle(Paint.Style.STROKE);
                        strokePaint.setStrokeWidth(vectorPath.strokeWidth);
                        strokePaint.setColor(applyAlpha(vectorPath.strokeColor, vectorPath.strokeAlpha));
                        canvas.drawPath(path, strokePaint);
                    }
                } catch (Exception ignored) {
                    // Skip a malformed path but keep rendering the remaining ones.
                }
            }
            canvas.restore();
            return bitmap;
        } catch (Exception exception) {
            return null;
        }
    }

    static String modifyXmlTint(String xmlContent, int color) {
        String hex = String.format("#%08X", color);
        if (xmlContent == null) return "";
        if (xmlContent.contains("android:tint=")) {
            return TINT_ATTR.matcher(xmlContent).replaceFirst("android:tint=\"" + hex + "\"");
        }
        int vectorStart = xmlContent.indexOf("<vector");
        if (vectorStart < 0) return xmlContent;
        int tagEnd = xmlContent.indexOf('>', vectorStart);
        if (tagEnd < 0) return xmlContent;
        boolean selfClosing = tagEnd > 0 && xmlContent.charAt(tagEnd - 1) == '/';
        int insertAt = selfClosing ? tagEnd - 1 : tagEnd;
        return xmlContent.substring(0, insertAt)
            + "\n    android:tint=\"" + hex + "\""
            + xmlContent.substring(insertAt);
    }

    static Integer parseColor(String colorString, int fallback) {
        if (colorString == null) return null;
        String value = colorString.trim();
        try {
            if (value.isEmpty()) return null;
            if (value.startsWith("?")) {
                return fallback;
            }
            if (value.startsWith("@android:color/")) {
                String name = value.substring("@android:color/".length()).toLowerCase();
                switch (name) {
                    case "white":
                        return Color.WHITE;
                    case "black":
                        return Color.BLACK;
                    case "transparent":
                        return Color.TRANSPARENT;
                    case "holo_blue_light":
                        return 0xFF33B5E5;
                    case "holo_blue_dark":
                        return 0xFF0099CC;
                    case "darker_gray":
                        return 0xFFAAAAAA;
                    default:
                        return fallback;
                }
            }
            if (value.startsWith("@")) {
                return fallback;
            }
            if (value.startsWith("#")) {
                String hex = value.substring(1);
                if (hex.length() == 3) {
                    int r = Integer.parseInt(hex.substring(0, 1), 16);
                    int g = Integer.parseInt(hex.substring(1, 2), 16);
                    int b = Integer.parseInt(hex.substring(2, 3), 16);
                    return Color.rgb(r * 17, g * 17, b * 17);
                }
                if (hex.length() == 4) {
                    int a = Integer.parseInt(hex.substring(0, 1), 16);
                    int r = Integer.parseInt(hex.substring(1, 2), 16);
                    int g = Integer.parseInt(hex.substring(2, 3), 16);
                    int b = Integer.parseInt(hex.substring(3, 4), 16);
                    return Color.argb(a * 17, r * 17, g * 17, b * 17);
                }
                if (hex.length() == 6) {
                    return Color.parseColor("#FF" + hex);
                }
                if (hex.length() == 8) {
                    return Color.parseColor("#" + hex);
                }
                return fallback;
            }
            switch (value.toLowerCase()) {
                case "white":
                    return Color.WHITE;
                case "black":
                    return Color.BLACK;
                case "transparent":
                    return Color.TRANSPARENT;
                case "red":
                    return Color.RED;
                case "green":
                    return Color.GREEN;
                case "blue":
                    return Color.BLUE;
                case "gray":
                case "grey":
                    return Color.GRAY;
                default:
                    return fallback;
            }
        } catch (Exception exception) {
            return fallback;
        }
    }

    static int parseHexColor(String input, int fallback) {
        if (input == null) return fallback;
        String value = input.trim();
        if (value.startsWith("#")) value = value.substring(1);
        if (value.isEmpty()) return fallback;
        Integer parsed = parseColor("#" + value, fallback);
        return parsed == null ? fallback : parsed;
    }

    private static int applyAlpha(int color, float alpha) {
        if (alpha >= 1f) return color;
        int a = Math.round(Color.alpha(color) * Math.max(0f, alpha));
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static float parseFloat(String value, float fallback) {
        try {
            return Float.parseFloat(value.trim());
        } catch (Exception exception) {
            return fallback;
        }
    }

    private static final class VectorPath {
        final String pathData;
        final int fillColor;
        final int strokeColor;
        final float strokeWidth;
        final float fillAlpha;
        final float strokeAlpha;

        VectorPath(String pathData, int fillColor, int strokeColor, float strokeWidth,
                   float fillAlpha, float strokeAlpha) {
            this.pathData = pathData;
            this.fillColor = fillColor;
            this.strokeColor = strokeColor;
            this.strokeWidth = strokeWidth;
            this.fillAlpha = fillAlpha;
            this.strokeAlpha = strokeAlpha;
        }
    }
}
