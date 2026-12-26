package com.termux.multisplit.feature_app_build;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Builds base, one or more splits, or a standalone app using Termux's toolchain. */
public final class AppBuildActivity extends Activity {
    private static final int PICK_REPO = 2001;
    private static final int PICK_SPLIT_KEY = 2002;
    private static final int PICK_STANDALONE_KEY = 2003;
    private static final String PREFS = "app_build_prefs";
    private static final String PREF_REPO = "repo_path";
    private static final String PREF_MODE = "build_mode";
    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String DEFAULT_REPO = TERMUX_HOME + "/termux-agent-launcher-prototype";
    private static final String SPLIT_LAB_REPO = TERMUX_HOME + "/workspace/split-lab";

    private static final int BACKGROUND = Color.parseColor("#0B0D12");
    private static final int SURFACE = Color.parseColor("#151821");
    private static final int FIELD = Color.parseColor("#1B1F2A");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int BORDER = Color.parseColor("#2A2F3A");
    private static final int LINK = Color.parseColor("#93C5FD");
    private static final int PRIMARY = Color.parseColor("#6366F1");
    private static final int GREEN = Color.parseColor("#4ADE80");
    private static final int GREEN_BG = Color.parseColor("#14261A");
    private static final int GREEN_BORDER = Color.parseColor("#2E6B45");
    private static final int DANGER = Color.parseColor("#FCA5A5");

    private String repoPath = "";
    private String mode = BuildService.MODE_SPLIT;

    private TextView repoPathView;
    private Button tabSplitButton;
    private Button tabStandaloneButton;
    private LinearLayout splitSection;
    private LinearLayout standaloneSection;
    private Button baseButton;
    private Button buildSplitsButton;
    private Button splitMenuButton;
    private PopupWindow splitMenuPopup;
    private Button standaloneButton;
    private final Set<String> selectedSplits = new LinkedHashSet<>();
    private Button selectKeyButton;
    private TextView keyStatusView;
    private Button installButton;
    private TextView statusView;
    private TextView outputView;
    private TextView installStatusView;
    private TextView logView;
    private ScrollView logScroll;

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

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(10), dp(16), dp(12));
        page.addView(content, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = prefs.getString(PREF_REPO, null);
        repoPath = saved != null && !saved.trim().isEmpty()
            ? saved.trim() : defaultRepoPath();
        String savedMode = prefs.getString(PREF_MODE, BuildService.MODE_SPLIT);
        mode = BuildService.MODE_STANDALONE.equals(savedMode)
            ? BuildService.MODE_STANDALONE : BuildService.MODE_SPLIT;

        // Repository header: path + Change.
        LinearLayout repoRow = new LinearLayout(this);
        repoRow.setOrientation(LinearLayout.HORIZONTAL);
        repoRow.setGravity(Gravity.CENTER_VERTICAL);
        repoPathView = new TextView(this);
        repoPathView.setText(repoPath);
        repoPathView.setTextColor(MUTED);
        repoPathView.setTextSize(15f);
        repoPathView.setSingleLine(true);
        repoPathView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        repoRow.addView(repoPathView, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button changeButton = makeOutlineButton("Change");
        changeButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, RepoPickerActivity.class);
            intent.putExtra(RepoPickerActivity.EXTRA_START, resolveRepoPath());
            startActivityForResult(intent, PICK_REPO);
        });
        LinearLayout.LayoutParams changeParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        changeParams.setMarginStart(dp(10));
        repoRow.addView(changeButton, changeParams);
        content.addView(repoRow);

        // Mode switch: Split APK / Standalone.
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams modeRowParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        modeRowParams.topMargin = dp(12);
        content.addView(modeRow, modeRowParams);

        tabSplitButton = makeSegmentButton("Split APK");
        tabSplitButton.setOnClickListener(v -> setMode(BuildService.MODE_SPLIT));
        LinearLayout.LayoutParams tabSplitParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        modeRow.addView(tabSplitButton, tabSplitParams);

        tabStandaloneButton = makeSegmentButton("Standalone");
        tabStandaloneButton.setOnClickListener(v -> setMode(BuildService.MODE_STANDALONE));
        LinearLayout.LayoutParams tabStandaloneParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tabStandaloneParams.setMarginStart(dp(8));
        modeRow.addView(tabStandaloneButton, tabStandaloneParams);

        // Split APK section: Build Base APK, Build Splits with split-picker dropdown.
        splitSection = new LinearLayout(this);
        splitSection.setOrientation(LinearLayout.VERTICAL);

        baseButton = makePrimaryButton("Build Base APK");
        baseButton.setOnClickListener(v -> startBuild(BuildService.MODE_BASE, null));
        splitSection.addView(baseButton, topMarginParams(dp(12)));

        LinearLayout splitsRow = new LinearLayout(this);
        splitsRow.setOrientation(LinearLayout.HORIZONTAL);
        splitsRow.setGravity(Gravity.CENTER_VERTICAL);
        splitSection.addView(splitsRow, topMarginParams(dp(10)));

        buildSplitsButton = makePrimaryButton("Build Splits");
        buildSplitsButton.setOnClickListener(v -> buildSelectedSplits());
        splitsRow.addView(buildSplitsButton, new LinearLayout.LayoutParams(
            0, dp(50), 1f));

        splitMenuButton = makeMenuButton("\u25BC");
        splitMenuButton.setOnClickListener(v -> toggleSplitMenu());
        LinearLayout.LayoutParams splitMenuParams = new LinearLayout.LayoutParams(
            dp(52), dp(50));
        splitMenuParams.setMarginStart(dp(8));
        splitsRow.addView(splitMenuButton, splitMenuParams);

        content.addView(splitSection);

        // Standalone section: Build Standalone.
        standaloneSection = new LinearLayout(this);
        standaloneSection.setOrientation(LinearLayout.VERTICAL);
        standaloneButton = makePrimaryButton("Build Standalone");
        standaloneButton.setOnClickListener(v ->
            startBuild(BuildService.MODE_STANDALONE, null));
        standaloneSection.addView(standaloneButton, topMarginParams(dp(12)));
        content.addView(standaloneSection);

        // Signing key + Create Icon row (key is per mode/tab).
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionRowParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionRowParams.topMargin = dp(12);
        content.addView(actionRow, actionRowParams);

        selectKeyButton = makeKeyButton("\uD83D\uDD11 Select Signing Key");
        selectKeyButton.setOnClickListener(v -> openKeyPicker(activeKeyCategory()));
        actionRow.addView(selectKeyButton, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f));

        Button createIconButton = makeDarkButton("Create Icon");
        createIconButton.setOnClickListener(v -> openAssetTool(AssetStudioActivity.class));
        LinearLayout.LayoutParams createIconParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        createIconParams.setMarginStart(dp(8));
        actionRow.addView(createIconButton, createIconParams);

        keyStatusView = makeKeyStatusView();
        content.addView(keyStatusView);

        // Fixed-size log panel: status/output plus an internally scrolling log.
        LinearLayout logPanel = new LinearLayout(this);
        logPanel.setOrientation(LinearLayout.VERTICAL);
        logPanel.setBackground(rounded(SURFACE, BORDER, 16, 1));
        logPanel.setPadding(dp(12), dp(10), dp(12), dp(8));
        LinearLayout.LayoutParams logPanelParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        logPanelParams.topMargin = dp(8);
        content.addView(logPanel, logPanelParams);

        TextView logTitle = new TextView(this);
        logTitle.setText("Activity log");
        logTitle.setTextColor(MUTED);
        logTitle.setTextSize(11f);
        logTitle.setTypeface(Typeface.DEFAULT_BOLD);
        logPanel.addView(logTitle);

        statusView = new TextView(this);
        statusView.setTextColor(TEXT);
        statusView.setTextSize(14f);
        statusView.setTypeface(Typeface.DEFAULT_BOLD);
        statusView.setPadding(0, dp(4), 0, 0);
        logPanel.addView(statusView);

        outputView = new TextView(this);
        outputView.setTextColor(LINK);
        outputView.setTextSize(11f);
        outputView.setMaxLines(2);
        outputView.setEllipsize(TextUtils.TruncateAt.END);
        outputView.setPadding(0, dp(4), 0, 0);
        logPanel.addView(outputView);

        installStatusView = new TextView(this);
        installStatusView.setTextColor(LINK);
        installStatusView.setTextSize(11f);
        installStatusView.setPadding(0, dp(3), 0, 0);
        logPanel.addView(installStatusView);

        logScroll = new ScrollView(this);
        logScroll.setFillViewport(true);
        logScroll.setVerticalScrollBarEnabled(true);
        LinearLayout.LayoutParams logScrollParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        logScrollParams.topMargin = dp(6);
        logPanel.addView(logScroll, logScrollParams);

        logView = new TextView(this);
        logView.setText("");
        logView.setTextColor(MUTED);
        logView.setTextSize(11f);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setPadding(dp(2), 0, dp(2), dp(2));
        logScroll.addView(logView, new ScrollView.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT));

        installButton = makePrimaryButton("Install");
        installButton.setOnClickListener(v -> installBuiltApk());
        content.addView(installButton, topMarginParams(dp(10)));

        setContentView(page);

        reloadSplits();
        setMode(mode);
        refreshBuildState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        polling = true;
        refreshKeyStatus();
        handler.post(pollRunnable);
    }

    @Override
    protected void onPause() {
        polling = false;
        handler.removeCallbacks(pollRunnable);
        dismissSplitMenu();
        saveRepo();
        super.onPause();
    }

    private String defaultRepoPath() {
        if (new File(DEFAULT_REPO).isDirectory()) return DEFAULT_REPO;
        if (new File(SPLIT_LAB_REPO).isDirectory()) return SPLIT_LAB_REPO;
        return TERMUX_HOME;
    }

    private String resolveRepoPath() {
        String raw = repoPath == null ? "" : repoPath.trim();
        if (raw.equals("~")) return TERMUX_HOME;
        if (raw.startsWith("~/")) return TERMUX_HOME + raw.substring(1);
        if (!raw.startsWith("/")) return TERMUX_HOME + "/" + raw;
        return raw;
    }

    private void setMode(String newMode) {
        mode = BuildService.MODE_STANDALONE.equals(newMode)
            ? BuildService.MODE_STANDALONE : BuildService.MODE_SPLIT;
        boolean split = BuildService.MODE_SPLIT.equals(mode);
        styleSegment(tabSplitButton, split);
        styleSegment(tabStandaloneButton, !split);
        splitSection.setVisibility(split ? View.VISIBLE : View.GONE);
        standaloneSection.setVisibility(split ? View.GONE : View.VISIBLE);
        refreshKeyStatus();
        updateActionState();
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(PREF_MODE, mode).apply();
    }

    private String activeKeyCategory() {
        return BuildService.MODE_STANDALONE.equals(mode)
            ? SigningConfigStore.CATEGORY_STANDALONE
            : SigningConfigStore.CATEGORY_SPLIT;
    }

    private void openAssetTool(Class<?> activityClass) {
        saveRepo();
        Intent intent = new Intent(this, activityClass);
        intent.putExtra(AssetStudioActivity.EXTRA_REPO, resolveRepoPath());
        String module = getSharedPreferences("asset_studio_prefs", Context.MODE_PRIVATE)
            .getString("module_path", "app");
        intent.putExtra(AssetStudioActivity.EXTRA_MODULE, module);
        startActivity(intent);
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

    private void reloadSplits() {
        selectedSplits.clear();
        dismissSplitMenu();
        updateActionState();
    }

    private void toggleSplitMenu() {
        if (!enabledForActions()) return;
        if (splitMenuPopup != null && splitMenuPopup.isShowing()) {
            dismissSplitMenu();
            return;
        }
        List<String> modules = discoverSplitModules();
        if (modules.isEmpty()) {
            Toast.makeText(this,
                "No split modules found in splits/ of the selected repo.",
                Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout popupContent = new LinearLayout(this);
        popupContent.setOrientation(LinearLayout.VERTICAL);
        popupContent.setBackground(rounded(SURFACE, BORDER, 14, 1));
        popupContent.setPadding(dp(10), dp(10), dp(10), dp(10));

        TextView heading = new TextView(this);
        heading.setText("Select splits");
        heading.setTextColor(MUTED);
        heading.setTextSize(12f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(dp(4), dp(2), dp(4), dp(6));
        popupContent.addView(heading);

        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        for (String relativeDir : modules) {
            String name = relativeDir.substring(relativeDir.lastIndexOf('/') + 1);
            CheckBox row = makeSplitMenuItem(name);
            row.setChecked(selectedSplits.contains(relativeDir));
            styleSplitMenuItem(row, row.isChecked());
            row.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) {
                    selectedSplits.add(relativeDir);
                } else {
                    selectedSplits.remove(relativeDir);
                }
                styleSplitMenuItem(row, isChecked);
                updateActionState();
            });
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = dp(4);
            rows.addView(row, rowParams);
        }

        MaxHeightScrollView listScroll = new MaxHeightScrollView(this);
        listScroll.setMaxHeight(dp(320));
        listScroll.setFillViewport(false);
        listScroll.setVerticalScrollBarEnabled(true);
        listScroll.addView(rows, new ScrollView.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT));
        popupContent.addView(listScroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT));

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int popupWidth = Math.min(dp(320), screenWidth - dp(32));
        PopupWindow popup = new PopupWindow(popupContent, popupWidth,
            LinearLayout.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setElevation(dp(8));
        popup.setOnDismissListener(() -> {
            if (splitMenuPopup == popup) splitMenuPopup = null;
        });
        splitMenuPopup = popup;
        popup.showAsDropDown(splitMenuButton,
            splitMenuButton.getWidth() - popupWidth, dp(6));
    }

    private void dismissSplitMenu() {
        if (splitMenuPopup != null) {
            try {
                splitMenuPopup.dismiss();
            } catch (Exception ignored) {
            }
            splitMenuPopup = null;
        }
    }

    private boolean enabledForActions() {
        return !BuildState.isRunning() && !BuildState.isInstalling();
    }

    private boolean hasBuiltOutput() {
        for (String path : BuildState.getOutputPaths()) {
            if (path != null && !path.isEmpty() && new File(path).isFile()) return true;
        }
        return false;
    }

    private void updateActionState() {
        if (baseButton == null || buildSplitsButton == null || standaloneButton == null
            || selectKeyButton == null || installButton == null) {
            return;
        }
        boolean actionsEnabled = enabledForActions();
        baseButton.setEnabled(actionsEnabled);
        baseButton.setAlpha(actionsEnabled ? 1f : 0.5f);

        boolean canBuildSplits = actionsEnabled && !selectedSplits.isEmpty();
        buildSplitsButton.setEnabled(canBuildSplits);
        buildSplitsButton.setAlpha(canBuildSplits ? 1f : 0.5f);
        if (splitMenuButton != null) {
            splitMenuButton.setEnabled(actionsEnabled);
            splitMenuButton.setAlpha(actionsEnabled ? 1f : 0.5f);
        }

        standaloneButton.setEnabled(actionsEnabled);
        standaloneButton.setAlpha(actionsEnabled ? 1f : 0.5f);
        selectKeyButton.setEnabled(actionsEnabled);
        selectKeyButton.setAlpha(actionsEnabled ? 1f : 0.5f);

        boolean installEnabled = actionsEnabled && hasBuiltOutput();
        installButton.setEnabled(installEnabled);
        installButton.setAlpha(installEnabled ? 1f : 0.5f);
    }

    private void buildSelectedSplits() {
        ArrayList<String> chosen = new ArrayList<>();
        for (String module : discoverSplitModules()) {
            if (selectedSplits.contains(module)) chosen.add(module);
        }
        if (chosen.isEmpty()) {
            setStatusMessage("Select at least one split to build.");
            return;
        }
        startBuild(BuildService.MODE_SPLIT, chosen);
    }

    private void setStatusMessage(String message) {
        statusView.setText(message);
        outputView.setText("");
        lastStatusShown = message;
        lastOutputShown = "";
    }

    private void startBuild(String buildMode, ArrayList<String> splitDirs) {
        if (BuildState.isRunning() || BuildState.isInstalling()) {
            Toast.makeText(this, "A build or install is already running.", Toast.LENGTH_SHORT).show();
            return;
        }
        dismissSplitMenu();
        String currentRepoPath = resolveRepoPath();
        File repo = new File(currentRepoPath);
        if (!repo.isDirectory()) {
            setStatusMessage("Repository not found: " + currentRepoPath);
            return;
        }
        if (BuildService.MODE_SPLIT.equals(buildMode)) {
            if (splitDirs == null || splitDirs.isEmpty()) {
                setStatusMessage("Select at least one split to build.");
                return;
            }
            for (String splitDir : splitDirs) {
                if (splitDir == null || splitDir.isEmpty()
                    || !new File(repo, splitDir).isDirectory()) {
                    setStatusMessage("Split module not found: " + splitDir);
                    return;
                }
            }
        } else if (BuildService.MODE_BASE.equals(buildMode)
            || BuildService.MODE_STANDALONE.equals(buildMode)) {
            if (!new File(repo, "app").isDirectory()) {
                setStatusMessage("Selected repository has no app module: " + currentRepoPath);
                return;
            }
        }
        if (!BuildService.MODE_STANDALONE.equals(buildMode)) {
            String keyCategory = SigningConfigStore.CATEGORY_SPLIT;
            String keyLabel = SigningConfigStore.categoryLabel(keyCategory);
            SigningConfigStore.Config signing = SigningConfigStore.get(this, keyCategory);
            if (!signing.isComplete()) {
                setStatusMessage("Select the " + keyLabel + " signing key first.");
                return;
            }
            if (!new File(signing.keyStorePath).isFile()) {
                setStatusMessage(keyLabel + " signing key file not found: "
                    + signing.keyStorePath);
                return;
            }
        }
        saveRepo();

        Intent service = new Intent(this, BuildService.class);
        service.putExtra(BuildService.EXTRA_REPO, currentRepoPath);
        service.putExtra(BuildService.EXTRA_MODE, buildMode);
        if (splitDirs != null) {
            service.putStringArrayListExtra(BuildService.EXTRA_SPLITS, splitDirs);
            if (!splitDirs.isEmpty()) {
                service.putExtra(BuildService.EXTRA_SPLIT, splitDirs.get(0));
            }
        }
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        String starting;
        if (BuildService.MODE_SPLIT.equals(buildMode)) {
            if (splitDirs.size() == 1) {
                String name = new File(splitDirs.get(0)).getName();
                starting = "Starting build of " + name + "...";
            } else {
                starting = "Starting build of " + splitDirs.size() + " splits...";
            }
        } else if (BuildService.MODE_BASE.equals(buildMode)) {
            starting = "Starting base build...";
        } else {
            starting = "Starting standalone app build...";
        }
        setStatusMessage(starting);
        refreshBuildState();
    }

    private void installBuiltApk() {
        if (BuildState.isRunning() || BuildState.isInstalling()) return;
        List<File> apks = new ArrayList<>();
        for (String path : BuildState.getOutputPaths()) {
            File apk = new File(path == null ? "" : path);
            if (apk.isFile()) apks.add(apk);
        }
        if (apks.isEmpty()) {
            BuildState.setInstallStatus("No built APK available to install.");
            refreshBuildState();
            return;
        }
        BuildState.startInstall("Preparing install...");
        refreshBuildState();
        new Thread(() -> {
            try {
                String message = ApkInstaller.install(getApplicationContext(), apks);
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
        boolean hasOutput = hasBuiltOutput();
        boolean actionsEnabled = !running && !installing;
        boolean widgetsChanged = lastRunning == null || lastInstalling == null
            || lastHasOutput == null
            || lastRunning != running || lastInstalling != installing
            || lastHasOutput != hasOutput;
        if (widgetsChanged) {
            updateActionState();
            lastRunning = running;
            lastInstalling = installing;
            lastHasOutput = hasOutput;
        }

        String status = BuildState.getStatus();
        if (!status.equals(lastStatusShown)) {
            lastStatusShown = status;
            statusView.setText(status);
        }

        List<String> outputs = BuildState.getOutputPaths();
        StringBuilder outputBuilder = new StringBuilder();
        if (!outputs.isEmpty()) {
            outputBuilder.append("APK").append(outputs.size() > 1 ? "s" : "").append(": ");
            for (int i = 0; i < outputs.size(); i++) {
                if (i > 0) outputBuilder.append('\n');
                outputBuilder.append(outputs.get(i));
            }
        }
        String outputText = outputBuilder.toString();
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
            if (shown.isEmpty()) {
                logView.setText("");
                logView.setTextColor(MUTED);
            } else {
                logView.setText(shown);
                logView.setTextColor(TEXT);
            }
            logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_REPO && resultCode == RESULT_OK && data != null) {
            String path = data.getStringExtra(RepoPickerActivity.EXTRA_RESULT);
            if (path != null) {
                repoPath = path;
                repoPathView.setText(path);
                saveRepo();
                reloadSplits();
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
        if (keyStatusView == null) return;
        String category = activeKeyCategory();
        String label = SigningConfigStore.categoryLabel(category);
        SigningConfigStore.Config config = SigningConfigStore.get(this, category);
        if (!config.isComplete()) {
            String suffix = SigningConfigStore.CATEGORY_STANDALONE.equals(category)
                ? " (optional)" : "";
            keyStatusView.setText(label + " key: not selected" + suffix);
            keyStatusView.setTextColor(MUTED);
            return;
        }
        File file = new File(config.keyStorePath);
        String missing = file.isFile() ? "" : " (file missing)";
        keyStatusView.setText(label + " key: " + file.getName() + " (alias: "
            + config.keyAlias + ")" + missing);
        keyStatusView.setTextColor(file.isFile() ? LINK : DANGER);
    }

    private TextView makeKeyStatusView() {
        TextView view = new TextView(this);
        view.setTextColor(MUTED);
        view.setTextSize(11f);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setPadding(dp(4), dp(5), dp(4), 0);
        return view;
    }

    private CheckBox makeSplitMenuItem(String label) {
        CheckBox row = new CheckBox(this);
        row.setText(label);
        row.setAllCaps(false);
        row.setTextSize(14f);
        row.setTypeface(Typeface.DEFAULT_BOLD);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.setMinHeight(dp(44));
        row.setMinWidth(0);
        row.setMinimumWidth(0);
        row.setCompoundDrawablePadding(dp(8));
        row.setButtonTintList(ColorStateList.valueOf(GREEN));
        if (Build.VERSION.SDK_INT >= 21) {
            row.setBackgroundTintList(null);
            row.setStateListAnimator(null);
        }
        return row;
    }

    private void styleSplitMenuItem(CheckBox row, boolean checked) {
        row.setBackground(rounded(checked ? GREEN_BG : Color.TRANSPARENT,
            checked ? GREEN_BORDER : Color.TRANSPARENT, 10, checked ? 1 : 0));
        row.setTextColor(TEXT);
        row.setButtonTintList(ColorStateList.valueOf(checked ? GREEN : MUTED));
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
        field.setBackground(rounded(FIELD, BORDER, 10, 1));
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
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(14), dp(12), dp(14), dp(12));
        button.setMinHeight(dp(50));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        if (Build.VERSION.SDK_INT >= 21) {
            button.setBackgroundTintList(null);
            button.setStateListAnimator(null);
        }
        return button;
    }

    private Button makePrimaryButton(String text) {
        Button button = makeButton(text);
        button.setTextColor(Color.WHITE);
        button.setBackground(rounded(PRIMARY, PRIMARY, 16, 0));
        return button;
    }

    private Button makeOutlineButton(String text) {
        Button button = makeButton(text);
        button.setTextSize(14f);
        button.setTextColor(TEXT);
        button.setMinHeight(dp(42));
        button.setPadding(dp(16), dp(9), dp(16), dp(9));
        button.setBackground(rounded(Color.TRANSPARENT, BORDER, 14, 1));
        return button;
    }

    private Button makeDarkButton(String text) {
        Button button = makeButton(text);
        button.setTextSize(14f);
        button.setTextColor(TEXT);
        button.setMinHeight(dp(46));
        button.setPadding(dp(8), dp(11), dp(8), dp(11));
        button.setBackground(rounded(Color.TRANSPARENT, BORDER, 14, 1));
        return button;
    }

    private Button makeKeyButton(String text) {
        Button button = makeButton(text);
        button.setTextSize(14f);
        button.setTextColor(PRIMARY);
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setMinHeight(dp(46));
        button.setPadding(dp(10), dp(11), dp(10), dp(11));
        button.setBackground(rounded(SURFACE, PRIMARY, 14, 1));
        return button;
    }

    private Button makeSegmentButton(String text) {
        Button button = makeButton(text);
        button.setTextSize(15f);
        button.setMinHeight(dp(46));
        button.setPadding(dp(12), dp(11), dp(12), dp(11));
        return button;
    }

    private Button makeMenuButton(String text) {
        Button button = makeButton(text);
        button.setTextSize(14f);
        button.setTextColor(TEXT);
        button.setPadding(0, 0, 0, 0);
        button.setBackground(rounded(SURFACE, BORDER, 16, 1));
        return button;
    }

    private void styleSegment(Button button, boolean active) {
        button.setTextColor(active ? Color.WHITE : MUTED);
        button.setBackground(active
            ? rounded(PRIMARY, PRIMARY, 16, 0)
            : rounded(Color.TRANSPARENT, BORDER, 16, 1));
    }

    private GradientDrawable rounded(int fill, int stroke, int radiusDp, int strokeDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) shape.setStroke(dp(strokeDp), stroke);
        return shape;
    }

    private LinearLayout.LayoutParams topMarginParams(int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = topMargin;
        return params;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** ScrollView that wraps its content up to a maximum height. */
    private static final class MaxHeightScrollView extends ScrollView {
        private int maxHeight;

        MaxHeightScrollView(Context context) {
            super(context);
        }

        void setMaxHeight(int height) {
            maxHeight = height;
            requestLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeight > 0) {
                int mode = MeasureSpec.getMode(heightMeasureSpec);
                int size = MeasureSpec.getSize(heightMeasureSpec);
                int limit = mode == MeasureSpec.UNSPECIFIED
                    ? maxHeight : Math.min(maxHeight, size);
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }
}
