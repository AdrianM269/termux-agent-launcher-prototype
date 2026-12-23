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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Folder browser for picking a cloned repository under Termux's shared UID. */
public final class RepoPickerActivity extends Activity {
    static final String EXTRA_START = "start";
    static final String EXTRA_RESULT = "repo_path";

    private static final int BACKGROUND = Color.parseColor("#121212");
    private static final int SURFACE = Color.parseColor("#1A1A1A");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int BORDER = Color.parseColor("#333333");

    private File currentDir;
    private TextView pathView;
    private ListView listView;
    private final List<String> names = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        File start = new File(getIntent().getStringExtra(EXTRA_START) == null
            ? "/data/data/com.termux/files/home"
            : getIntent().getStringExtra(EXTRA_START));
        currentDir = start.isDirectory() ? start : new File("/data/data/com.termux/files/home");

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
        title.setText("Select Cloned Repo");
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

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button up = makeButton("Up");
        up.setOnClickListener(v -> {
            File parent = currentDir.getParentFile();
            if (parent != null && parent.isDirectory()) {
                currentDir = parent;
                refresh();
            }
        });
        actions.addView(up, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button use = makeButton("Use This Folder");
        use.setOnClickListener(v -> {
            Intent result = new Intent();
            result.putExtra(EXTRA_RESULT, currentDir.getAbsolutePath());
            setResult(RESULT_OK, result);
            finish();
        });
        LinearLayout.LayoutParams useParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        useParams.setMarginStart(dp(10));
        actions.addView(use, useParams);
        content.addView(actions);

        listView = new ListView(this);
        listView.setBackgroundColor(SURFACE);
        listView.setDividerHeight(1);
        listView.setPadding(0, dp(8), 0, 0);
        listView.setAdapter(new ArrayAdapter<String>(this,
            android.R.layout.simple_list_item_1, names) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                view.setTextColor(TEXT);
                view.setTextSize(15f);
                view.setPadding(dp(14), dp(12), dp(14), dp(12));
                return view;
            }
        });
        listView.setOnItemClickListener((parent, view, position, id) -> {
            File next = new File(currentDir, names.get(position));
            if (next.isDirectory()) {
                currentDir = next;
                refresh();
            }
        });
        content.addView(listView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        page.addView(content, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);
        refresh();
    }

    private void refresh() {
        pathView.setText(currentDir.getAbsolutePath());
        names.clear();
        File[] children = currentDir.listFiles();
        if (children != null) {
            Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File child : children) {
                if (child.isDirectory() && !child.getName().startsWith(".")) {
                    names.add(child.getName());
                }
            }
        }
        ((ArrayAdapter<?>) listView.getAdapter()).notifyDataSetChanged();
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
