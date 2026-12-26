package com.termux.multisplit.feature_app_build;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Color picker with a hex field and preset swatches, styled to match the
 * MultiSplit dark UI. Behaviour ported from AndroidCodeStudio's Asset Studio
 * (dialog_color_picker / ColorPickerDialog, GPL-3.0).
 */
final class ColorPickerDialog {
    private static final int SURFACE = Color.parseColor("#1A1A1A");
    private static final int FIELD = Color.parseColor("#252525");
    private static final int BORDER = Color.parseColor("#333333");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int ACCENT = Color.parseColor("#8B5CF6");

    static final int[] PRESET_COLORS = {
        Color.parseColor("#FF6200EE"),
        Color.parseColor("#FF03DAC6"),
        Color.parseColor("#FF018786"),
        Color.parseColor("#FF3F51B5"),
        Color.parseColor("#FF2196F3"),
        Color.parseColor("#FF00BCD4"),
        Color.parseColor("#FF4CAF50"),
        Color.parseColor("#FF8BC34A"),
        Color.parseColor("#FFFFEB3B"),
        Color.parseColor("#FFFFC107"),
        Color.parseColor("#FFFF9800"),
        Color.parseColor("#FFFF5722"),
        Color.parseColor("#FFF44336"),
        Color.parseColor("#FFE91E63"),
        Color.parseColor("#FF9C27B0"),
        Color.parseColor("#FF795548"),
        Color.parseColor("#FF9E9E9E"),
        Color.parseColor("#FF000000"),
        Color.parseColor("#FFFFFFFF")
    };

    interface OnColorPicked {
        void onColorPicked(int color);
    }

    private ColorPickerDialog() {
    }

    static void show(Context context, int initialColor, OnColorPicked listener) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), 0);

        TextView currentLabel = new TextView(context);
        currentLabel.setText("Current Color");
        currentLabel.setTextColor(TEXT);
        currentLabel.setTextSize(14f);
        currentLabel.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(currentLabel);

        LinearLayout currentRow = new LinearLayout(context);
        currentRow.setOrientation(LinearLayout.HORIZONTAL);
        currentRow.setGravity(Gravity.CENTER_VERTICAL);
        currentRow.setPadding(0, dp(context, 8), 0, dp(context, 14));

        View preview = new View(context);
        preview.setBackground(rounded(context, initialColor, dp(context, 8), BORDER, dp(context, 1)));
        currentRow.addView(preview, new LinearLayout.LayoutParams(dp(context, 38), dp(context, 38)));

        TextView hexView = new TextView(context);
        hexView.setText(String.format("#%08X", initialColor));
        hexView.setTextColor(TEXT);
        hexView.setTextSize(15f);
        hexView.setTypeface(Typeface.MONOSPACE);
        hexView.setPadding(dp(context, 14), 0, 0, 0);
        currentRow.addView(hexView);
        root.addView(currentRow);

        EditText hexInput = new EditText(context);
        hexInput.setSingleLine(true);
        hexInput.setTextSize(14f);
        hexInput.setTextColor(TEXT);
        hexInput.setHintTextColor(MUTED);
        hexInput.setHint("#FF6200EE");
        hexInput.setText(String.format("#%08X", initialColor));
        hexInput.setTypeface(Typeface.MONOSPACE);
        hexInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hexInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(9)});
        hexInput.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        hexInput.setBackground(rounded(context, FIELD, dp(context, 10), BORDER, dp(context, 1)));
        root.addView(hexInput, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final int[] selectedColor = {initialColor};
        hexInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                Integer parsed = parseHexOrNull(s.toString());
                if (parsed != null) {
                    selectedColor[0] = parsed;
                    preview.setBackground(rounded(context, parsed, dp(context, 8), BORDER, dp(context, 1)));
                    hexView.setText(String.format("#%08X", parsed));
                }
            }
        });

        TextView presetLabel = new TextView(context);
        presetLabel.setText("Presets");
        presetLabel.setTextColor(TEXT);
        presetLabel.setTextSize(14f);
        presetLabel.setTypeface(Typeface.DEFAULT_BOLD);
        presetLabel.setPadding(0, dp(context, 16), 0, dp(context, 8));
        root.addView(presetLabel);

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout swatches = new LinearLayout(context);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        for (int color : PRESET_COLORS) {
            Button swatch = new Button(context);
            swatch.setAllCaps(false);
            swatch.setText("");
            swatch.setBackground(rounded(context, color, dp(context, 8), BORDER, dp(context, 1)));
            swatch.setMinimumWidth(0);
            swatch.setMinimumHeight(0);
            swatch.setPadding(0, 0, 0, 0);
            if (android.os.Build.VERSION.SDK_INT >= 21) swatch.setStateListAnimator(null);
            LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(dp(context, 40), dp(context, 40));
            swatchParams.setMargins(dp(context, 2), 0, dp(context, 6), 0);
            swatch.setOnClickListener(v -> {
                selectedColor[0] = color;
                preview.setBackground(rounded(context, color, dp(context, 8), BORDER, dp(context, 1)));
                hexView.setText(String.format("#%08X", color));
                hexInput.setText(String.format("#%08X", color));
                hexInput.setSelection(hexInput.getText().length());
            });
            swatches.addView(swatch, swatchParams);
        }
        scroll.addView(swatches);
        root.addView(scroll);

        AlertDialog dialog = new AlertDialog.Builder(context)
            .setTitle("Select Color")
            .setView(root)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply", null)
            .create();
        dialog.setOnShowListener(ignored ->
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                Integer parsed = parseHexOrNull(hexInput.getText().toString());
                if (parsed == null) {
                    Toast.makeText(context, "Enter #RRGGBB or #AARRGGBB", Toast.LENGTH_SHORT).show();
                    return;
                }
                listener.onColorPicked(parsed);
                dialog.dismiss();
            }));
        dialog.show();
    }

    static GradientDrawable rounded(Context context, int color, int radius, int strokeColor,
                                     int strokeWidth) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        shape.setStroke(strokeWidth, strokeColor);
        return shape;
    }

    static Integer parseHexOrNull(String input) {
        if (input == null) return null;
        String value = input.trim();
        if (value.startsWith("#")) value = value.substring(1);
        try {
            if (value.length() == 6) {
                return Color.parseColor("#FF" + value);
            }
            if (value.length() == 8) {
                return Color.parseColor("#" + value);
            }
            if (value.length() == 3) {
                return Color.parseColor("#FF"
                    + value.charAt(0) + value.charAt(0)
                    + value.charAt(1) + value.charAt(1)
                    + value.charAt(2) + value.charAt(2));
            }
            if (value.length() == 4) {
                return Color.parseColor("#"
                    + value.charAt(0) + value.charAt(0)
                    + value.charAt(1) + value.charAt(1)
                    + value.charAt(2) + value.charAt(2)
                    + value.charAt(3) + value.charAt(3));
            }
        } catch (Exception ignored) {
        }
        return null;
    }
    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
