package com.termux.multisplit.feature_app_build;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Material Icons browser and XML copier. Loads the bundled icons.zip of vector
 * drawables, renders them in a grid, and copies/edits them into the target
 * repository's res/drawable or res/mipmap directory. Ported from
 * AndroidCodeStudio's ActivityM3Icons and m3icons helpers (GPL-3.0), rewritten
 * for framework views and the MultiSplit repo/module layout.
 */
public final class MaterialIconsActivity extends Activity {
    static final String EXTRA_REPO = "material_icons_repo";
    static final String EXTRA_MODULE = "material_icons_module";
    static final String EXTRA_PICK_VECTOR = "material_icons_pick";
    static final String EXTRA_RESULT_XML = "vectorXml";
    static final String EXTRA_RESULT_NAME = "iconName";

    private static final String PREFS = "asset_studio_prefs";
    private static final String PREF_REPO = "repo_path";
    private static final String PREF_MODULE = "module_path";
    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String DEFAULT_REPO = TERMUX_HOME + "/termux-agent-launcher-prototype";

    private static final int BACKGROUND = Color.parseColor("#121212");
    private static final int SURFACE = Color.parseColor("#1A1A1A");
    private static final int FIELD = Color.parseColor("#252525");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int BORDER = Color.parseColor("#333333");
    private static final int ACCENT = Color.parseColor("#8B5CF6");

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> iconCache = new LruCache<>(800);
    private final Set<String> loadingIcons = Collections.synchronizedSet(new HashSet<>());

    private final List<IconEntry> allIcons = new ArrayList<>();
    private final List<IconEntry> shownIcons = new ArrayList<>();

    private String repoPath;
    private String modulePath = "app";
    private boolean pickMode;
    private ZipFile zipFile;
    private File zipCacheFile;

    private TextView targetView;
    private TextView statusView;
    private EditText searchInput;
    private GridView gridView;
    private IconAdapter adapter;
    private boolean iconsLoaded;
    private boolean destroyed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pickMode = getIntent().getBooleanExtra(EXTRA_PICK_VECTOR, false);

        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        repoPath = getIntent().getStringExtra(EXTRA_REPO);
        if (repoPath == null || repoPath.trim().isEmpty()) {
            repoPath = prefs.getString(PREF_REPO, null);
        }
        if (repoPath == null || repoPath.trim().isEmpty()) repoPath = DEFAULT_REPO;
        modulePath = getIntent().getStringExtra(EXTRA_MODULE);
        if (modulePath == null || modulePath.trim().isEmpty()) {
            modulePath = prefs.getString(PREF_MODULE, "app");
        }
        if (modulePath == null || modulePath.trim().isEmpty()) modulePath = "app";

        setContentView(buildPage());
        loadIconList();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        executor.shutdownNow();
        synchronized (this) {
            if (zipFile != null) {
                try {
                    zipFile.close();
                } catch (Exception ignored) {
                }
                zipFile = null;
            }
        }
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private View buildPage() {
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
        title.setText("Material Icons");
        title.setTextColor(TEXT);
        title.setTextSize(20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMarginStart(dp(8));
        topBar.addView(title, titleParams);

        Button targetButton = makeSmallButton("Target");
        targetButton.setOnClickListener(v -> showTargetDialog());
        topBar.addView(targetButton);
        page.addView(topBar);

        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        page.addView(divider, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(16), dp(10), dp(16), dp(8));

        targetView = new TextView(this);
        targetView.setTextColor(MUTED);
        targetView.setTextSize(12f);
        targetView.setTextIsSelectable(false);
        header.addView(targetView);

        TextView hint = new TextView(this);
        hint.setText(pickMode
            ? "Tap an icon to use it in Asset Studio."
            : "Tap an icon to copy or edit it into your repo's res/drawable or res/mipmap.");
        hint.setTextColor(MUTED);
        hint.setTextSize(12f);
        hint.setPadding(0, dp(4), 0, 0);
        header.addView(hint);

        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setTextSize(14f);
        searchInput.setTextColor(TEXT);
        searchInput.setHintTextColor(MUTED);
        searchInput.setHint("Search icons...");
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        searchInput.setBackground(rounded(FIELD, dp(10), BORDER, dp(1)));
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        searchParams.topMargin = dp(10);
        header.addView(searchInput, searchParams);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filterIcons(s == null ? "" : s.toString());
            }
        });
        page.addView(header);

        statusView = new TextView(this);
        statusView.setText("Loading icons...");
        statusView.setTextColor(MUTED);
        statusView.setTextSize(13f);
        statusView.setPadding(dp(16), dp(8), dp(16), dp(8));
        page.addView(statusView);

        gridView = new GridView(this);
        gridView.setNumColumns(3);
        gridView.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gridView.setHorizontalSpacing(dp(4));
        gridView.setVerticalSpacing(dp(8));
        gridView.setPadding(dp(8), dp(4), dp(8), dp(16));
        gridView.setClipToPadding(false);
        gridView.setBackgroundColor(BACKGROUND);
        adapter = new IconAdapter();
        gridView.setAdapter(adapter);
        gridView.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < shownIcons.size()) {
                onIconTapped(shownIcons.get(position));
            }
        });
        page.addView(gridView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        updateTargetView();
        return page;
    }

    private void updateTargetView() {
        String module = modulePath.trim();
        while (module.startsWith("/")) module = module.substring(1);
        while (module.endsWith("/")) module = module.substring(0, module.length() - 1);
        if (module.isEmpty()) module = "app";
        targetView.setText("Saves to: " + repoPath + "/" + module
            + "/src/main/res/{drawable|mipmap}");
    }

    private void showTargetDialog() {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(dp(20), dp(8), dp(20), 0);

        TextView repoLabel = new TextView(this);
        repoLabel.setText("Cloned repository");
        repoLabel.setTextColor(MUTED);
        repoLabel.setTextSize(12f);
        wrapper.addView(repoLabel);
        EditText repoEdit = makeField("Repo path");
        repoEdit.setText(repoPath);
        wrapper.addView(repoEdit, fieldParams());

        TextView moduleLabel = new TextView(this);
        moduleLabel.setText("Module (app or splits/feature_xyz)");
        moduleLabel.setTextColor(MUTED);
        moduleLabel.setTextSize(12f);
        moduleLabel.setPadding(0, dp(12), 0, 0);
        wrapper.addView(moduleLabel);
        EditText moduleEdit = makeField("app");
        moduleEdit.setText(modulePath);
        wrapper.addView(moduleEdit, fieldParams());

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Save target")
            .setView(wrapper)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create();
        dialog.setOnShowListener(ignored ->
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String repo = repoEdit.getText().toString().trim();
                String module = moduleEdit.getText().toString().trim();
                if (repo.isEmpty()) {
                    repoEdit.setError("Repo path is required");
                    return;
                }
                if (module.isEmpty()) module = "app";
                if (module.contains("..")) {
                    moduleEdit.setError("Invalid module path");
                    return;
                }
                repoPath = repo;
                modulePath = module;
                getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(PREF_REPO, repoPath)
                    .putString(PREF_MODULE, modulePath)
                    .apply();
                updateTargetView();
                dialog.dismiss();
            }));
        dialog.show();
    }

    private void loadIconList() {
        statusView.setText("Loading icons...");
        executor.execute(() -> {
            List<IconEntry> loaded = new ArrayList<>();
            String error = null;
            try {
                File cacheFile = new File(getCacheDir(), "material_icons.zip");
                try (InputStream asset = getAssets().open("icons.zip");
                     FileOutputStream out = new FileOutputStream(cacheFile)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = asset.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                }
                zipCacheFile = cacheFile;
                ZipFile zip = new ZipFile(cacheFile);
                synchronized (this) {
                    zipFile = zip;
                }
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    String name = entry.getName();
                    if (!name.endsWith(".xml")) continue;
                    IconEntry icon = IconEntry.fromEntry(name);
                    if (icon != null) loaded.add(icon);
                }
                Collections.sort(loaded, new Comparator<IconEntry>() {
                    @Override
                    public int compare(IconEntry a, IconEntry b) {
                        int byName = a.displayName.compareToIgnoreCase(b.displayName);
                        if (byName != 0) return byName;
                        return Integer.compare(a.styleOrder, b.styleOrder);
                    }
                });
            } catch (Exception exception) {
                error = exception.getMessage();
            }
            final String finalError = error;
            mainHandler.post(() -> {
                if (destroyed) return;
                if (finalError != null) {
                    statusView.setText("Could not load icons: " + finalError);
                    return;
                }
                allIcons.clear();
                allIcons.addAll(loaded);
                iconsLoaded = true;
                filterIcons(searchInput.getText().toString());
            });
        });
    }

    private void filterIcons(String query) {
        if (!iconsLoaded) return;
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        shownIcons.clear();
        if (needle.isEmpty()) {
            shownIcons.addAll(allIcons);
        } else {
            for (IconEntry icon : allIcons) {
                if (icon.displayName.toLowerCase(Locale.ROOT).contains(needle)
                    || icon.style.toLowerCase(Locale.ROOT).contains(needle)
                    || icon.entryName.toLowerCase(Locale.ROOT).contains(needle)) {
                    shownIcons.add(icon);
                }
            }
        }
        adapter.notifyDataSetChanged();
        gridView.setSelection(0);
        statusView.setVisibility(View.VISIBLE);
        statusView.setText(shownIcons.size() + " icons");
    }

    private void onIconTapped(IconEntry icon) {
        if (pickMode) {
            loadXml(icon, new XmlCallback() {
                @Override
                public void onXml(String xml) {
                    if (destroyed) return;
                    Intent result = new Intent();
                    result.putExtra(EXTRA_RESULT_XML, xml);
                    result.putExtra(EXTRA_RESULT_NAME, icon.suggestedName());
                    setResult(RESULT_OK, result);
                    finish();
                }

                @Override
                public void onError(String message) {
                    if (!destroyed) {
                        Toast.makeText(MaterialIconsActivity.this,
                            "Could not load icon: " + message, Toast.LENGTH_SHORT).show();
                    }
                }
            });
            return;
        }
        loadXml(icon, new XmlCallback() {
            @Override
            public void onXml(String xml) {
                if (destroyed) return;
                String[] options = {"Copy to", "Edit and Copy"};
                new AlertDialog.Builder(MaterialIconsActivity.this)
                    .setTitle(icon.displayName + (icon.style.isEmpty() ? "" : " (" + icon.style + ")"))
                    .setItems(options, (dialog, which) -> {
                        dialog.dismiss();
                        if (which == 0) {
                            showCopyDialog(icon, xml);
                        } else {
                            showEditDialog(icon, xml);
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            }

            @Override
            public void onError(String message) {
                if (!destroyed) {
                    Toast.makeText(MaterialIconsActivity.this,
                        "Could not load icon: " + message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void loadXml(IconEntry icon, XmlCallback callback) {
        executor.execute(() -> {
            String xml = null;
            String error = null;
            try {
                synchronized (MaterialIconsActivity.this) {
                    if (zipFile == null) throw new IllegalStateException("Icon archive not ready");
                    ZipEntry entry = zipFile.getEntry(icon.entryName);
                    if (entry == null) throw new IllegalStateException("Icon entry missing");
                    try (InputStream in = zipFile.getInputStream(entry);
                         ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                        byte[] buffer = new byte[4096];
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                        }
                        xml = new String(out.toByteArray(), StandardCharsets.UTF_8);
                    }
                }
            } catch (Exception exception) {
                error = exception.getMessage();
            }
            final String finalXml = xml;
            final String finalError = error;
            mainHandler.post(() -> {
                if (destroyed) return;
                if (finalXml != null) {
                    callback.onXml(finalXml);
                } else {
                    callback.onError(finalError == null ? "unknown error" : finalError);
                }
            });
        });
    }

    private void showCopyDialog(IconEntry icon, String xml) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setGravity(Gravity.CENTER_HORIZONTAL);
        wrapper.setPadding(dp(20), dp(12), dp(20), 0);

        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        preview.setBackground(rounded(FIELD, dp(12), BORDER, dp(1)));
        preview.setPadding(dp(12), dp(12), dp(12), dp(12));
        preview.setImageBitmap(VectorUtils.renderXml(xml, 96, null, VectorUtils.DEFAULT_TINT));
        wrapper.addView(preview, new LinearLayout.LayoutParams(dp(96), dp(96)));

        TextView nameLabel = new TextView(this);
        nameLabel.setText("File name");
        nameLabel.setTextColor(MUTED);
        nameLabel.setTextSize(12f);
        nameLabel.setPadding(0, dp(14), 0, 0);
        wrapper.addView(nameLabel);
        EditText nameInput = makeField("ic_name");
        nameInput.setText(icon.defaultResourceName);
        nameInput.setSingleLine(true);
        wrapper.addView(nameInput, fieldParams());

        TextView destLabel = new TextView(this);
        destLabel.setText("Destination");
        destLabel.setTextColor(MUTED);
        destLabel.setTextSize(12f);
        destLabel.setPadding(0, dp(14), 0, dp(2));
        wrapper.addView(destLabel);
        RadioGroup group = makeDestinationGroup();
        wrapper.addView(group);

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Copy to")
            .setView(wrapper)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Copy", null)
            .create();
        dialog.setOnShowListener(ignored ->
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String fileName = sanitizeResourceName(nameInput.getText().toString(),
                    icon.defaultResourceName);
                String destination = selectedDestination(group);
                File file = writeXmlResource(fileName, destination, xml);
                if (file != null) {
                    dialog.dismiss();
                }
            }));
        dialog.show();
    }

    private void showEditDialog(IconEntry icon, String xml) {
        final int[] currentColor = {Color.WHITE};

        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setGravity(Gravity.CENTER_HORIZONTAL);
        wrapper.setPadding(dp(20), dp(12), dp(20), 0);

        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        preview.setBackground(rounded(FIELD, dp(12), BORDER, dp(1)));
        preview.setPadding(dp(10), dp(10), dp(10), dp(10));
        preview.setImageBitmap(VectorUtils.renderXml(xml, 96, currentColor[0],
            VectorUtils.DEFAULT_TINT));
        wrapper.addView(preview, new LinearLayout.LayoutParams(dp(104), dp(104)));

        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams colorRowParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        colorRowParams.topMargin = dp(14);
        wrapper.addView(colorRow, colorRowParams);

        View swatch = new View(this);
        swatch.setBackground(rounded(currentColor[0], dp(8), BORDER, dp(1)));
        colorRow.addView(swatch, new LinearLayout.LayoutParams(dp(38), dp(38)));

        Button pickColor = makeButton("Choose Color");
        pickColor.setLayoutParams(new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams pickParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pickParams.setMarginStart(dp(10));
        colorRow.addView(pickColor, pickParams);

        pickColor.setOnClickListener(v -> ColorPickerDialog.show(
            this, currentColor[0], color -> {
                currentColor[0] = color;
                swatch.setBackground(rounded(color, dp(8), BORDER, dp(1)));
                preview.setImageBitmap(VectorUtils.renderXml(xml, 96, color,
                    VectorUtils.DEFAULT_TINT));
            }));

        TextView nameLabel = new TextView(this);
        nameLabel.setText("File name");
        nameLabel.setTextColor(MUTED);
        nameLabel.setTextSize(12f);
        nameLabel.setPadding(0, dp(14), 0, 0);
        wrapper.addView(nameLabel);
        EditText nameInput = makeField("ic_name");
        nameInput.setText(icon.defaultResourceName);
        nameInput.setSingleLine(true);
        wrapper.addView(nameInput, fieldParams());

        TextView destLabel = new TextView(this);
        destLabel.setText("Destination");
        destLabel.setTextColor(MUTED);
        destLabel.setTextSize(12f);
        destLabel.setPadding(0, dp(14), 0, dp(2));
        wrapper.addView(destLabel);
        RadioGroup group = makeDestinationGroup();
        wrapper.addView(group);

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Edit and Copy")
            .setView(wrapper)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save & Copy", null)
            .create();
        dialog.setOnShowListener(ignored ->
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String fileName = sanitizeResourceName(nameInput.getText().toString(),
                    icon.defaultResourceName);
                String destination = selectedDestination(group);
                String modifiedXml = VectorUtils.modifyXmlTint(xml, currentColor[0]);
                File file = writeXmlResource(fileName, destination, modifiedXml);
                if (file != null) {
                    dialog.dismiss();
                }
            }));
        dialog.show();
    }

    private RadioGroup makeDestinationGroup() {
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(RadioGroup.VERTICAL);
        RadioButton drawable = new RadioButton(this);
        drawable.setId(View.generateViewId());
        drawable.setText("drawable");
        drawable.setTextColor(TEXT);
        drawable.setTextSize(14f);
        drawable.setTag("drawable");
        RadioButton mipmap = new RadioButton(this);
        mipmap.setId(View.generateViewId());
        mipmap.setText("mipmap");
        mipmap.setTextColor(TEXT);
        mipmap.setTextSize(14f);
        mipmap.setTag("mipmap");
        group.addView(drawable);
        group.addView(mipmap);
        group.check(drawable.getId());
        return group;
    }

    private String selectedDestination(RadioGroup group) {
        int checked = group.getCheckedRadioButtonId();
        View child = group.findViewById(checked);
        if (child != null && "mipmap".equals(child.getTag())) return "mipmap";
        return "drawable";
    }

    private File writeXmlResource(String fileName, String destination, String xml) {
        String repo = repoPath.trim();
        if (repo.startsWith("~")) {
            repo = TERMUX_HOME + repo.substring(1);
        }
        File repoDir = new File(repo);
        if (!repoDir.isDirectory()) {
            Toast.makeText(this, "Repo folder not found: " + repo, Toast.LENGTH_LONG).show();
            return null;
        }
        String module = modulePath.trim();
        while (module.startsWith("/")) module = module.substring(1);
        while (module.endsWith("/")) module = module.substring(0, module.length() - 1);
        if (module.isEmpty()) module = "app";
        if (module.contains("..")) {
            Toast.makeText(this, "Invalid module path: " + module, Toast.LENGTH_SHORT).show();
            return null;
        }
        try {
            File resDir = new File(repoDir, module + "/src/main/res");
            File dir = new File(resDir, destination);
            if (!dir.mkdirs() && !dir.isDirectory()) {
                Toast.makeText(this, "Could not create " + dir.getAbsolutePath(),
                    Toast.LENGTH_LONG).show();
                return null;
            }
            File file = new File(dir, fileName + ".xml");
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(xml.getBytes(StandardCharsets.UTF_8));
            }
            String message = "Copied to " + repoDir.getName() + "/" + module
                + "/src/main/res/" + destination + "/" + fileName + ".xml";
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            return file;
        } catch (Exception exception) {
            Toast.makeText(this, "Error copying icon: " + exception.getMessage(),
                Toast.LENGTH_LONG).show();
            return null;
        }
    }

    private static String sanitizeResourceName(String raw, String fallback) {
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (value.endsWith(".xml")) value = value.substring(0, value.length() - 4);
        value = value.replaceAll("[^a-z0-9_]+", "_");
        value = value.replaceAll("_+", "_");
        while (value.startsWith("_")) value = value.substring(1);
        while (value.endsWith("_")) value = value.substring(0, value.length() - 1);
        if (value.isEmpty()) return fallback;
        if (Character.isDigit(value.charAt(0))) return "ic_" + value;
        return value;
    }

    private interface XmlCallback {
        void onXml(String xml);
        void onError(String message);
    }

    private void renderIcon(IconEntry icon, ImageView target) {
        Bitmap cached = iconCache.get(icon.entryName);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }
        target.setTag(icon.entryName);
        target.setImageDrawable(null);
        if (!loadingIcons.add(icon.entryName)) return;
        executor.execute(() -> {
            Bitmap bitmap = null;
            try {
                String xml;
                synchronized (this) {
                    if (zipFile == null) {
                        loadingIcons.remove(icon.entryName);
                        return;
                    }
                    ZipEntry entry = zipFile.getEntry(icon.entryName);
                    if (entry != null) {
                        try (InputStream in = zipFile.getInputStream(entry);
                             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                            byte[] buffer = new byte[4096];
                            int read;
                            while ((read = in.read(buffer)) != -1) {
                                out.write(buffer, 0, read);
                            }
                            xml = new String(out.toByteArray(), StandardCharsets.UTF_8);
                        }
                        bitmap = VectorUtils.renderXml(xml, 96, null, VectorUtils.DEFAULT_TINT);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                loadingIcons.remove(icon.entryName);
            }
            final Bitmap finalBitmap = bitmap;
            if (finalBitmap != null) iconCache.put(icon.entryName, finalBitmap);
            mainHandler.post(() -> {
                if (destroyed) return;
                if (icon.entryName.equals(target.getTag()) && finalBitmap != null) {
                    target.setImageBitmap(finalBitmap);
                }
            });
        });
    }

    private final class IconAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shownIcons.size();
        }

        @Override
        public Object getItem(int position) {
            return shownIcons.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            IconView view;
            if (convertView instanceof IconView) {
                view = (IconView) convertView;
            } else {
                view = new IconView(MaterialIconsActivity.this);
            }
            IconEntry icon = shownIcons.get(position);
            view.bind(icon);
            return view;
        }
    }

    private final class IconView extends LinearLayout {
        private final ImageView imageView;
        private final TextView nameView;

        IconView(Context context) {
            super(context);
            setOrientation(LinearLayout.VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            setPadding(dp(4), dp(6), dp(4), dp(6));

            imageView = new ImageView(context);
            imageView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            imageView.setPadding(dp(12), dp(12), dp(12), dp(12));
            imageView.setBackground(rounded(FIELD, dp(12), BORDER, dp(1)));
            addView(imageView, new LinearLayout.LayoutParams(dp(76), dp(76)));

            nameView = new TextView(context);
            nameView.setTextColor(TEXT);
            nameView.setTextSize(11f);
            nameView.setGravity(Gravity.CENTER);
            nameView.setMaxLines(2);
            nameView.setPadding(0, dp(6), 0, 0);
            addView(nameView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        void bind(IconEntry icon) {
            nameView.setText(icon.displayName);
            renderIcon(icon, imageView);
        }
    }

    private static final class IconEntry {
        final String entryName;
        final String displayName;
        final String style;
        final int styleOrder;
        final String defaultResourceName;

        IconEntry(String entryName, String displayName, String style, int styleOrder,
                  String defaultResourceName) {
            this.entryName = entryName;
            this.displayName = displayName;
            this.style = style;
            this.styleOrder = styleOrder;
            this.defaultResourceName = defaultResourceName;
        }

        static IconEntry fromEntry(String entryName) {
            int slash = entryName.lastIndexOf('/');
            String fileName = slash >= 0 ? entryName.substring(slash + 1) : entryName;
            if (!fileName.endsWith(".xml")) return null;
            String base = fileName.substring(0, fileName.length() - 4);
            if (base.endsWith("_24")) base = base.substring(0, base.length() - 3);
            String style = "";
            int order = 0;
            String clean = base;
            if (base.startsWith("baseline_")) {
                clean = base.substring("baseline_".length());
                order = 0;
            } else if (base.startsWith("outline_")) {
                clean = base.substring("outline_".length());
                style = "outline";
                order = 1;
            } else if (base.startsWith("round_")) {
                clean = base.substring("round_".length());
                style = "round";
                order = 2;
            } else if (base.startsWith("sharp_")) {
                clean = base.substring("sharp_".length());
                style = "sharp";
                order = 3;
            } else if (base.startsWith("twotone_")) {
                clean = base.substring("twotone_".length());
                style = "twotone";
                order = 4;
            }
            if (clean.isEmpty()) return null;
            String display = clean.replace('_', ' ');
            String resource = "ic_" + (style.isEmpty() ? "" : style + "_")
                + clean.toLowerCase(Locale.ROOT);
            return new IconEntry(entryName, display, style, order, resource);
        }

        String suggestedName() {
            return defaultResourceName.startsWith("ic_")
                ? defaultResourceName.substring(3) : defaultResourceName;
        }
    }

    private EditText makeField(String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(14f);
        field.setTextColor(TEXT);
        field.setHintTextColor(MUTED);
        field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setPadding(dp(12), dp(10), dp(12), dp(10));
        field.setBackground(rounded(FIELD, dp(10), BORDER, dp(1)));
        return field;
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14f);
        button.setTextColor(TEXT);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(10), dp(10), dp(10));
        button.setMinHeight(dp(44));
        button.setBackground(rounded(FIELD, dp(12), BORDER, dp(1)));
        if (Build.VERSION.SDK_INT >= 21) button.setStateListAnimator(null);
        return button;
    }

    private Button makeSmallButton(String text) {
        Button button = makeButton(text);
        button.setTextSize(12f);
        button.setPadding(dp(12), dp(6), dp(12), dp(6));
        button.setMinHeight(dp(36));
        button.setBackground(rounded(ACCENT, dp(10), ACCENT, dp(1)));
        button.setTextColor(Color.WHITE);
        return button;
    }

    private LinearLayout.LayoutParams fieldParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(6);
        return params;
    }

    private GradientDrawable rounded(int fill, int radius, int strokeColor, int strokeWidth) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(radius);
        shape.setStroke(strokeWidth, strokeColor);
        return shape;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
