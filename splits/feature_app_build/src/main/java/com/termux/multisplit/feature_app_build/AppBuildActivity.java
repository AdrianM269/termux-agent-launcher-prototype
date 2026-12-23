package com.termux.multisplit.feature_app_build;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Simple menu that builds a single split or a standalone app using Termux's toolchain. */
public final class AppBuildActivity extends Activity {
    private static final int PICK_REPO = 2001;
    private static final int PICK_SPLIT_KEY = 2002;
    private static final int PICK_STANDALONE_KEY = 2003;
    private static final String PREFS = "app_build_prefs";
    private static final String PREF_REPO = "repo_path";
    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String DEFAULT_REPO = TERMUX_HOME + "/termux-agent-launcher-prototype";
    private static final String SPLIT_LAB_REPO = TERMUX_HOME + "/workspace/split-lab";

    private static final int BACKGROUND = Color.parseColor("#121212");
    private static final int SURFACE = Color.parseColor("#1A1A1A");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int BORDER = Color.parseColor("#333333");
    private static final int LINK = Color.parseColor("#93C5FD");

    private EditText repoEdit;
    private Button selectSplitKeyButton;
    private TextView splitKeyStatusView;
    private Button selectStandaloneKeyButton;
    private TextView standaloneKeyStatusView;
    private Button baseButton;
    private LinearLayout splitButtonsContainer;
    private final List<Button> splitButtons = new ArrayList<>();
    private Button standaloneButton;
    private Button installButton;
    private TextView statusView;
    private TextView outputView;
    private TextView installStatusView;
    private TextView logView;
    private ScrollView scrollView;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String lastLogShown = "";
    private String lastStatusShown = "";
    private String lastOutputShown = "";
    private String lastInstallStatusShown = "";
    private Boolean lastRunning;
    private Boolean lastInstalling;
    private Boolean lastHasOutput;
    private boolean polling;

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!polling) return;
            refreshBuildState();
            handler.postDelayed(this, 300);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BuildState.init(getApplicationContext());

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
        title.setText("App Build");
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

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(16), dp(18), dp(24));

        TextView intro = new TextView(this);
        intro.setText("Uses the Termux toolchain installed on this device.");
        intro.setTextColor(MUTED);
        intro.setTextSize(13f);
        content.addView(intro);

        TextView repoLabel = new TextView(this);
        repoLabel.setText("Cloned repository");
        repoLabel.setTextColor(TEXT);
        repoLabel.setTextSize(14f);
        repoLabel.setTypeface(Typeface.DEFAULT_BOLD);
        repoLabel.setPadding(0, dp(18), 0, dp(6));
        content.addView(repoLabel);

        repoEdit = new EditText(this);
        repoEdit.setSingleLine(true);
        repoEdit.setTextSize(13f);
        repoEdit.setTextColor(TEXT);
        repoEdit.setHintTextColor(MUTED);
        repoEdit.setHint("Path to cloned repo");
        repoEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        repoEdit.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable fieldBg = new GradientDrawable();
        fieldBg.setColor(SURFACE);
        fieldBg.setCornerRadius(dp(10));
        fieldBg.setStroke(dp(1), BORDER);
        repoEdit.setBackground(fieldBg);
        content.addView(repoEdit, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button pickRepo = makeButton("Select Cloned Repo");
        LinearLayout.LayoutParams pickParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pickParams.topMargin = dp(8);
        pickRepo.setOnClickListener(v -> {
            Intent intent = new Intent(this, RepoPickerActivity.class);
            intent.putExtra(RepoPickerActivity.EXTRA_START, resolveRepoPath());
            startActivityForResult(intent, PICK_REPO);
        });
        content.addView(pickRepo, pickParams);

        TextView keyHint = new TextView(this);
        keyHint.setText("Signing keys: Build Base and splits require the split key; standalone builds use the standalone key if selected, otherwise Gradle's default debug key.");
        keyHint.setTextColor(MUTED);
        keyHint.setTextSize(12f);
        keyHint.setPadding(0, dp(16), 0, dp(4));
        content.addView(keyHint);

        selectSplitKeyButton = makeButton("Select Split Key");
        selectSplitKeyButton.setOnClickListener(v ->
            openKeyPicker(SigningConfigStore.CATEGORY_SPLIT));
        content.addView(selectSplitKeyButton, buttonParams());

        splitKeyStatusView = makeKeyStatusView();
        content.addView(splitKeyStatusView);

        TextView baseHint = new TextView(this);
        baseHint.setText("Base app builds the repo's :app module with the split signing key.");
        baseHint.setTextColor(MUTED);
        baseHint.setTextSize(12f);
        baseHint.setPadding(0, dp(16), 0, dp(4));
        content.addView(baseHint);

        baseButton = makeButton("Build Base");
        baseButton.setOnClickListener(v -> startBuild(BuildService.MODE_BASE, null));
        content.addView(baseButton, buttonParams());

        TextView splitHint = new TextView(this);
        splitHint.setText("Build one split from the repo's splits/ folder at a time.");
        splitHint.setTextColor(MUTED);
        splitHint.setTextSize(12f);
        splitHint.setPadding(0, dp(12), 0, dp(4));
        content.addView(splitHint);

        splitButtonsContainer = new LinearLayout(this);
        splitButtonsContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(splitButtonsContainer, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        selectStandaloneKeyButton = makeButton("Select Standalone Key");
        selectStandaloneKeyButton.setOnClickListener(v ->
            openKeyPicker(SigningConfigStore.CATEGORY_STANDALONE));
        content.addView(selectStandaloneKeyButton, buttonParams());

        standaloneKeyStatusView = makeKeyStatusView();
        content.addView(standaloneKeyStatusView);

        TextView standaloneHint = new TextView(this);
        standaloneHint.setText("Standalone app builds the repo's :app module. The standalone signing key is optional; without it Gradle uses its default debug key.\nSplit Lab: " + SPLIT_LAB_REPO);
        standaloneHint.setTextColor(MUTED);
        standaloneHint.setTextSize(12f);
        standaloneHint.setPadding(0, dp(14), 0, dp(4));
        content.addView(standaloneHint);

        standaloneButton = makeButton("Create Standalone App");
        standaloneButton.setOnClickListener(v -> startBuild(BuildService.MODE_STANDALONE, null));
        content.addView(standaloneButton, buttonParams());

        TextView statusLabel = new TextView(this);
        statusLabel.setText("Status");
        statusLabel.setTextColor(MUTED);
        statusLabel.setTextSize(12f);
        statusLabel.setTypeface(Typeface.DEFAULT_BOLD);
        statusLabel.setPadding(0, dp(18), 0, dp(4));
        content.addView(statusLabel);

        statusView = new TextView(this);
        statusView.setTextColor(TEXT);
        statusView.setTextSize(14f);
        statusView.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(statusView);

        outputView = new TextView(this);
        outputView.setTextColor(LINK);
        outputView.setTextSize(12f);
        outputView.setTextIsSelectable(true);
        outputView.setPadding(0, dp(6), 0, dp(6));
        content.addView(outputView);

        installButton = makeButton("Install Built APK");
        installButton.setOnClickListener(v -> installBuiltApk());
        content.addView(installButton, buttonParams());

        installStatusView = new TextView(this);
        installStatusView.setTextColor(LINK);
        installStatusView.setTextSize(12f);
        installStatusView.setPadding(0, 0, 0, dp(6));
        content.addView(installStatusView);

        TextView logLabel = new TextView(this);
        logLabel.setText("Build log");
        logLabel.setTextColor(MUTED);
        logLabel.setTextSize(12f);
        logLabel.setTypeface(Typeface.DEFAULT_BOLD);
        logLabel.setPadding(0, dp(10), 0, dp(4));
        content.addView(logLabel);

        logView = new TextView(this);
        logView.setTextColor(TEXT);
        logView.setTextSize(11f);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable logBg = new GradientDrawable();
        logBg.setColor(SURFACE);
        logBg.setCornerRadius(dp(10));
        logBg.setStroke(dp(1), BORDER);
        logView.setBackground(logBg);
        content.addView(logView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        scrollView.addView(content);
        page.addView(scrollView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);

        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = prefs.getString(PREF_REPO, null);
        repoEdit.setText(saved != null && !saved.trim().isEmpty()
            ? saved : defaultRepoPath());
        repoEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshSplitButtons();
            }
        });
        refreshSplitButtons();
        refreshKeyStatus();
        refreshBuildState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        polling = true;
        handler.post(pollRunnable);
    }

    @Override
    protected void onPause() {
        polling = false;
        handler.removeCallbacks(pollRunnable);
        saveRepo();
        super.onPause();
    }

    private String defaultRepoPath() {
        if (new File(DEFAULT_REPO).isDirectory()) return DEFAULT_REPO;
        if (new File(SPLIT_LAB_REPO).isDirectory()) return SPLIT_LAB_REPO;
        return TERMUX_HOME;
    }

    private String resolveRepoPath() {
        String raw = repoEdit.getText().toString().trim();
        if (raw.equals("~")) return TERMUX_HOME;
        if (raw.startsWith("~/")) return TERMUX_HOME + raw.substring(1);
        if (!raw.startsWith("/")) return TERMUX_HOME + "/" + raw;
        return raw;
    }

    private void saveRepo() {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_REPO, resolveRepoPath())
            .apply();
    }

    private List<String> discoverSplitModules() {
        List<String> result = new ArrayList<>();
        File splitsDir = new File(resolveRepoPath(), "splits");
        File[] children = splitsDir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory() && !child.getName().startsWith(".")
                    && isDynamicFeatureModule(child)) {
                    result.add("splits/" + child.getName());
                }
            }
        }
        Collections.sort(result, String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    private boolean isDynamicFeatureModule(File dir) {
        File buildFile = new File(dir, "build.gradle");
        if (!buildFile.isFile()) buildFile = new File(dir, "build.gradle.kts");
        if (!buildFile.isFile()) return false;
        return readSmallFile(buildFile).contains("dynamic-feature");
    }

    private String readSmallFile(File file) {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1 && builder.length() < 65536) {
                builder.append(buffer, 0, count);
            }
        } catch (Exception ignored) {
        }
        return builder.toString();
    }

    private void refreshSplitButtons() {
        if (splitButtonsContainer == null) return;
        splitButtonsContainer.removeAllViews();
        splitButtons.clear();

        List<String> modules = discoverSplitModules();
        if (modules.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No split modules found in splits/ of the selected repo.");
            empty.setTextColor(MUTED);
            empty.setTextSize(12f);
            empty.setPadding(dp(4), dp(8), dp(4), dp(8));
            splitButtonsContainer.addView(empty);
        } else {
            boolean enabled = !BuildState.isRunning() && !BuildState.isInstalling();
            for (String relativeDir : modules) {
                String name = relativeDir.substring(relativeDir.lastIndexOf('/') + 1);
                Button button = makeButton("Build " + name);
                button.setEnabled(enabled);
                button.setAlpha(enabled ? 1f : 0.5f);
                button.setOnClickListener(v -> startBuild(BuildService.MODE_SPLIT, relativeDir));
                splitButtons.add(button);
                splitButtonsContainer.addView(button, buttonParams());
            }
        }
        applyActionState(enabledForActions());
    }

    private boolean enabledForActions() {
        return !BuildState.isRunning() && !BuildState.isInstalling();
    }

    private void applyActionState(boolean actionsEnabled) {
        for (Button button : splitButtons) {
            button.setEnabled(actionsEnabled);
            button.setAlpha(actionsEnabled ? 1f : 0.5f);
        }
        baseButton.setEnabled(actionsEnabled);
        baseButton.setAlpha(actionsEnabled ? 1f : 0.5f);
        selectSplitKeyButton.setEnabled(actionsEnabled);
        selectSplitKeyButton.setAlpha(actionsEnabled ? 1f : 0.5f);
        selectStandaloneKeyButton.setEnabled(actionsEnabled);
        selectStandaloneKeyButton.setAlpha(actionsEnabled ? 1f : 0.5f);
        standaloneButton.setEnabled(actionsEnabled);
        standaloneButton.setAlpha(actionsEnabled ? 1f : 0.5f);
        String output = BuildState.getOutputPath();
        boolean hasOutput = output != null && !output.isEmpty() && new File(output).isFile();
        boolean installEnabled = actionsEnabled && hasOutput;
        installButton.setEnabled(installEnabled);
        installButton.setAlpha(installEnabled ? 1f : 0.5f);
    }

    private void startBuild(String mode, String splitDir) {
        if (BuildState.isRunning() || BuildState.isInstalling()) {
            Toast.makeText(this, "A build or install is already running.", Toast.LENGTH_SHORT).show();
            return;
        }
        String repoPath = resolveRepoPath();
        File repo = new File(repoPath);
        if (!repo.isDirectory()) {
            statusView.setText("Repository not found: " + repoPath);
            outputView.setText("");
            return;
        }
        if (BuildService.MODE_SPLIT.equals(mode)) {
            if (splitDir == null || splitDir.isEmpty()
                || !new File(repo, splitDir).isDirectory()) {
                statusView.setText("Split module not found: " + splitDir);
                outputView.setText("");
                return;
            }
        } else if (BuildService.MODE_BASE.equals(mode)
            || BuildService.MODE_STANDALONE.equals(mode)) {
            if (!new File(repo, "app").isDirectory()) {
                statusView.setText("Selected repository has no app module: " + repoPath);
                outputView.setText("");
                return;
            }
        }
        if (!BuildService.MODE_STANDALONE.equals(mode)) {
            String keyCategory = SigningConfigStore.CATEGORY_SPLIT;
            String keyLabel = SigningConfigStore.categoryLabel(keyCategory);
            SigningConfigStore.Config signing = SigningConfigStore.get(this, keyCategory);
            if (!signing.isComplete()) {
                statusView.setText("Select the " + keyLabel + " signing key first.");
                outputView.setText("");
                lastStatusShown = statusView.getText().toString();
                lastOutputShown = "";
                return;
            }
            if (!new File(signing.keyStorePath).isFile()) {
                statusView.setText(keyLabel + " signing key file not found: "
                    + signing.keyStorePath);
                outputView.setText("");
                lastStatusShown = statusView.getText().toString();
                lastOutputShown = "";
                return;
            }
        }
        repoEdit.setText(repoPath);
        saveRepo();

        Intent service = new Intent(this, BuildService.class);
        service.putExtra(BuildService.EXTRA_REPO, repoPath);
        service.putExtra(BuildService.EXTRA_MODE, mode);
        if (splitDir != null) service.putExtra(BuildService.EXTRA_SPLIT, splitDir);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        String starting;
        if (BuildService.MODE_SPLIT.equals(mode)) {
            String name = new File(splitDir).getName();
            starting = "Starting build of " + name + "...";
        } else if (BuildService.MODE_BASE.equals(mode)) {
            starting = "Starting base build...";
        } else {
            starting = "Starting standalone app build...";
        }
        statusView.setText(starting);
        lastStatusShown = starting;
        outputView.setText("");
        lastOutputShown = "";
        refreshBuildState();
    }

    private void installBuiltApk() {
        if (BuildState.isRunning() || BuildState.isInstalling()) return;
        String output = BuildState.getOutputPath();
        File apk = new File(output == null ? "" : output);
        if (!apk.isFile()) {
            BuildState.setInstallStatus("No built APK available to install.");
            refreshBuildState();
            return;
        }
        BuildState.startInstall("Preparing install...");
        refreshBuildState();
        new Thread(() -> {
            try {
                String message = ApkInstaller.install(getApplicationContext(), apk);
                BuildState.setInstallStatus(message);
            } catch (Throwable throwable) {
                String message = "Install failed: " + (throwable.getMessage() == null
                    ? throwable.getClass().getSimpleName() : throwable.getMessage());
                BuildState.finishInstall(false, message);
                runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
            }
        }, "app-build-install").start();
    }

    private void refreshBuildState() {
        boolean running = BuildState.isRunning();
        boolean installing = BuildState.isInstalling();
        String output = BuildState.getOutputPath();
        boolean hasOutput = output != null && !output.isEmpty() && new File(output).isFile();
        boolean actionsEnabled = !running && !installing;
        boolean widgetsChanged = lastRunning == null || lastInstalling == null
            || lastHasOutput == null
            || lastRunning != running || lastInstalling != installing
            || lastHasOutput != hasOutput;
        if (widgetsChanged) {
            applyActionState(actionsEnabled);
            lastRunning = running;
            lastInstalling = installing;
            lastHasOutput = hasOutput;
        }

        String status = BuildState.getStatus();
        if (!status.equals(lastStatusShown)) {
            lastStatusShown = status;
            statusView.setText(status);
        }
        String outputText = output == null || output.isEmpty() ? "" : "APK: " + output;
        if (!outputText.equals(lastOutputShown)) {
            lastOutputShown = outputText;
            outputView.setText(outputText);
        }
        String installStatus = BuildState.getInstallStatus();
        if (!installStatus.equals(lastInstallStatusShown)) {
            lastInstallStatusShown = installStatus;
            installStatusView.setText(installStatus);
        }

        String log = BuildState.getLog();
        String shown = log.length() > 16000
            ? "...\n" + log.substring(log.length() - 16000) : log;
        if (!shown.equals(lastLogShown)) {
            lastLogShown = shown;
            logView.setText(shown);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_REPO && resultCode == RESULT_OK && data != null) {
            String path = data.getStringExtra(RepoPickerActivity.EXTRA_RESULT);
            if (path != null) {
                repoEdit.setText(path);
                saveRepo();
            }
            return;
        }
        if ((requestCode == PICK_SPLIT_KEY || requestCode == PICK_STANDALONE_KEY)
            && resultCode == RESULT_OK && data != null) {
            String path = data.getStringExtra(KeyPickerActivity.EXTRA_RESULT);
            String category = requestCode == PICK_STANDALONE_KEY
                ? SigningConfigStore.CATEGORY_STANDALONE
                : SigningConfigStore.CATEGORY_SPLIT;
            if (path != null) {
                showKeyDialog(category, path);
            }
        }
    }

    private void openKeyPicker(String category) {
        if (BuildState.isRunning() || BuildState.isInstalling()) return;
        Intent intent = new Intent(this, KeyPickerActivity.class);
        SigningConfigStore.Config current = SigningConfigStore.get(this, category);
        if (current.keyStorePath != null && !current.keyStorePath.isEmpty()) {
            File file = new File(current.keyStorePath);
            File dir = file.isFile() ? file.getParentFile() : file;
            if (dir != null && dir.isDirectory()) {
                intent.putExtra(KeyPickerActivity.EXTRA_START, dir.getAbsolutePath());
            }
        }
        int requestCode = SigningConfigStore.CATEGORY_STANDALONE.equals(category)
            ? PICK_STANDALONE_KEY : PICK_SPLIT_KEY;
        startActivityForResult(intent, requestCode);
    }

    private void showKeyDialog(String category, String keyPath) {
        if (!new File(keyPath).isFile()) {
            Toast.makeText(this, "Key file not found: " + keyPath, Toast.LENGTH_LONG).show();
            return;
        }
        String label = SigningConfigStore.categoryLabel(category);
        SigningConfigStore.Config existing = SigningConfigStore.get(this, category);

        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), dp(8), dp(20), 0);

        TextView fileView = new TextView(this);
        fileView.setText("Key file: " + keyPath);
        fileView.setTextColor(MUTED);
        fileView.setTextSize(12f);
        fields.addView(fileView);

        EditText aliasField = makeKeyField("Key alias", existing.keyAlias, false);
        fields.addView(aliasField, keyFieldParams());
        EditText storePasswordField = makeKeyField(
            "Keystore password", existing.storePassword, true);
        fields.addView(storePasswordField, keyFieldParams());
        EditText keyPasswordField = makeKeyField(
            "Key password", existing.keyPassword, true);
        fields.addView(keyPasswordField, keyFieldParams());

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Select " + label + " Key")
            .setView(fields)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create();
        dialog.setOnShowListener(ignored ->
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String alias = aliasField.getText().toString().trim();
                String storePassword = storePasswordField.getText().toString();
                String keyPassword = keyPasswordField.getText().toString();
                if (alias.isEmpty()) {
                    aliasField.setError("Key alias is required");
                    return;
                }
                if (storePassword.isEmpty()) {
                    storePasswordField.setError("Keystore password is required");
                    return;
                }
                if (keyPassword.isEmpty()) {
                    keyPasswordField.setError("Key password is required");
                    return;
                }
                SigningConfigStore.save(this, category, keyPath, alias,
                    storePassword, keyPassword);
                refreshKeyStatus();
                dialog.dismiss();
                Toast.makeText(this, label + " signing key saved.", Toast.LENGTH_SHORT).show();
            }));
        dialog.show();
    }

    private void refreshKeyStatus() {
        if (splitKeyStatusView == null || standaloneKeyStatusView == null) return;
        updateKeyStatus(splitKeyStatusView, SigningConfigStore.CATEGORY_SPLIT);
        updateKeyStatus(standaloneKeyStatusView, SigningConfigStore.CATEGORY_STANDALONE);
    }

    private void updateKeyStatus(TextView view, String category) {
        String label = SigningConfigStore.categoryLabel(category);
        SigningConfigStore.Config config = SigningConfigStore.get(this, category);
        if (!config.isComplete()) {
            String suffix = SigningConfigStore.CATEGORY_STANDALONE.equals(category)
                ? " (optional)" : "";
            view.setText(label + " key: not selected" + suffix);
            view.setTextColor(MUTED);
            return;
        }
        File file = new File(config.keyStorePath);
        String missing = file.isFile() ? "" : " (file missing)";
        view.setText(label + " key: " + file.getName() + " (alias: "
            + config.keyAlias + ")" + missing);
        view.setTextColor(file.isFile() ? LINK : Color.parseColor("#FCA5A5"));
    }

    private TextView makeKeyStatusView() {
        TextView view = new TextView(this);
        view.setTextColor(MUTED);
        view.setTextSize(12f);
        view.setPadding(dp(4), dp(6), dp(4), 0);
        return view;
    }

    private EditText makeKeyField(String hint, String value, boolean password) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(14f);
        field.setTextColor(TEXT);
        field.setHintTextColor(MUTED);
        field.setHint(hint);
        field.setText(value == null ? "" : value);
        int inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        if (password) inputType |= InputType.TYPE_TEXT_VARIATION_PASSWORD;
        field.setInputType(inputType);
        field.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(SURFACE);
        shape.setCornerRadius(dp(10));
        shape.setStroke(dp(1), BORDER);
        field.setBackground(shape);
        return field;
    }

    private LinearLayout.LayoutParams keyFieldParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(10);
        return params;
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(15f);
        button.setTextColor(TEXT);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setPadding(dp(16), dp(12), dp(16), dp(12));
        button.setMinHeight(dp(48));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.parseColor("#252525"));
        shape.setCornerRadius(dp(12));
        shape.setStroke(dp(1), BORDER);
        button.setBackground(shape);
        if (Build.VERSION.SDK_INT >= 21) button.setStateListAnimator(null);
        return button;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        return params;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
