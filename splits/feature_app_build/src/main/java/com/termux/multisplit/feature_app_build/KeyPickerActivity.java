package com.termux.multisplit.feature_app_build;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** File browser for choosing a signing keystore under Termux's shared UID. */
public final class KeyPickerActivity extends Activity {
    static final String EXTRA_START = "start";
    static final String EXTRA_RESULT = "key_path";

    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String DEFAULT_KEY_DIR = TERMUX_HOME + "/.termux-keystore";

    private static final int BACKGROUND = Color.parseColor("#121212");
    private static final int SURFACE = Color.parseColor("#1A1A1A");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int BORDER = Color.parseColor("#333333");

    private File currentDir;
    private TextView pathView;
    private ListView listView;
    private final List<Item> items = new ArrayList<>();

    private static final class Item {
        final File file;
        final boolean directory;

        Item(File file, boolean directory) {
            this.file = file;
            this.directory = directory;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        File start = resolveStart(getIntent().getStringExtra(EXTRA_START));
        currentDir = start.isDirectory() ? start : new File(DEFAULT_KEY_DIR);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BACKGROUND);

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
        title.setText("Select Signing Key");
        title.setTextColor(TEXT);
        title.setTextSize(20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMarginStart(dp(8));
        topBar.addView(title, titleParams);
        page.addView(topBar);

        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        page.addView(divider, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(16));

        pathView = new TextView(this);
        pathView.setTextColor(MUTED);
        pathView.setTextSize(13f);
        pathView.setPadding(dp(4), 0, dp(4), dp(12));
        content.addView(pathView);

        Button up = makeButton("Up");
        up.setOnClickListener(v -> {
            File parent = currentDir.getParentFile();
            if (parent != null && parent.isDirectory()) {
                currentDir = parent;
                refresh();
            }
        });
        content.addView(up, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView hint = new TextView(this);
        hint.setText("Folders are shown with .jks/.keystore key files. Tap a key file to select it.");
        hint.setTextColor(MUTED);
        hint.setTextSize(12f);
        hint.setPadding(dp(4), dp(12), dp(4), dp(8));
        content.addView(hint);

        listView = new ListView(this);
        listView.setBackgroundColor(SURFACE);
        listView.setDividerHeight(1);
        listView.setPadding(0, dp(8), 0, 0);
        listView.setAdapter(new ArrayAdapter<Item>(this,
            android.R.layout.simple_list_item_1, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                Item item = getItem(position);
                view.setText(item == null ? "" : item.file.getName()
                    + (item.directory ? "/" : ""));
                view.setTextColor(TEXT);
                view.setTextSize(15f);
                view.setPadding(dp(14), dp(12), dp(14), dp(12));
                return view;
            }
        });
        listView.setOnItemClickListener((parent, view, position, id) -> {
            Item item = items.get(position);
            if (item.directory) {
                currentDir = item.file;
                refresh();
            } else {
                Intent result = new Intent();
                result.putExtra(EXTRA_RESULT, item.file.getAbsolutePath());
                setResult(RESULT_OK, result);
                finish();
            }
        });
        content.addView(listView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        page.addView(content, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);
        refresh();
    }

    private File resolveStart(String requested) {
        if (requested != null && !requested.trim().isEmpty()) {
            File file = new File(requested.trim());
            if (file.isFile()) return file.getParentFile();
            if (file.isDirectory()) return file;
        }
        File keyDir = new File(DEFAULT_KEY_DIR);
        if (keyDir.isDirectory()) return keyDir;
        return new File(TERMUX_HOME);
    }

    private void refresh() {
        pathView.setText(currentDir.getAbsolutePath());
        items.clear();
        File[] children = currentDir.listFiles();
        if (children != null) {
            Arrays.sort(children, Comparator
                .comparing((File file) -> !file.isDirectory())
                .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File child : children) {
                if (child.isDirectory()) {
                    items.add(new Item(child, true));
                } else if (child.isFile() && isKeyFile(child)) {
                    items.add(new Item(child, false));
                }
            }
        }
        ((ArrayAdapter<?>) listView.getAdapter()).notifyDataSetChanged();
    }

    private boolean isKeyFile(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".jks") || name.endsWith(".keystore")
            || name.endsWith(".p12") || name.endsWith(".pfx");
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14f);
        button.setTextColor(TEXT);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(SURFACE);
        shape.setCornerRadius(dp(10));
        shape.setStroke(dp(1), BORDER);
        button.setBackground(shape);
        return button;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
