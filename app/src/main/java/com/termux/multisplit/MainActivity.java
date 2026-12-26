package com.termux.multisplit;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {

    private static final int PICK_FEATURE_APKS = 1001;
    private static final int PICK_PACKAGE_SET = 1002;
    private static final int PICK_SPLIT_TO_REMOVE = 1003;
    private static final int REQUEST_RUNTIME_PERMISSION = 1004;
    private static final Pattern VALID_SPLIT_NAME = Pattern.compile("[A-Za-z0-9_.]+");

    private static final int TAB_HOME = 0;
    private static final int TAB_SPLITS = 1;
    private static final int TAB_TOOLS = 2;
    private static final int TAB_SETTINGS = 3;
    private static final String[] TAB_LABELS = {"Home", "Splits", "Tools", "Settings"};
    private static final int[] TAB_ICONS = {
        R.drawable.ic_nav_home,
        R.drawable.ic_nav_splits,
        R.drawable.ic_nav_tools,
        R.drawable.ic_nav_settings
    };
    private static final String STATE_SELECTED_TAB = "selected_tab";

    private FrameLayout root;
    private LinearLayout sidebar;
    private View scrim;
    private TextView statusText;
    private boolean sidebarOpen;
    private int selectedTab = TAB_HOME;
    private boolean rebuildingBase;
    private AlertDialog rebuildDialog;

    private boolean packageChangeReceiverRegistered;
    private final BroadcastReceiver packageChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_PACKAGE_REPLACED.equals(intent.getAction())) {
                Uri data = intent.getData();
                if (data != null && getPackageName().equals(data.getSchemeSpecificPart())) {
                    rebuildUI();
                }
            } else if (InstallResultReceiver.ACTION_INSTALL_FINISHED.equals(intent.getAction())) {
                // PackageManager may deliver ACTION_PACKAGE_REPLACED slightly later, which
                // updates the cached ApplicationInfo and split class loader.
                root.postDelayed(() -> rebuildUI(), 500);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) {
            selectedTab = savedInstanceState.getInt(STATE_SELECTED_TAB, TAB_HOME);
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        rebuildUI();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SELECTED_TAB, selectedTab);
    }

    private void rebuildUI() {
        root.removeAllViews();
        sidebar = null;
        scrim = null;
        statusText = null;

        int background = Color.BLACK;
        int surface = Color.parseColor("#0B0B0B");
        int buttonBg = Color.parseColor("#1A1A1A");
        int textColor = Color.parseColor("#F5F5F5");
        int mutedColor = Color.parseColor("#9CA3AF");
        int borderColor = Color.parseColor("#262626");

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setBackgroundColor(background);
        main.setLayoutParams(new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        topBar.setBackgroundColor(background);

        topBar.addView(makeIconButton(
            R.drawable.ic_menu, "Open menu", textColor, v -> toggleSidebar()));

        TextView title = new TextView(this);
        title.setText("MultiSplit");
        title.setTextColor(textColor);
        title.setTextSize(23f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.01f);
        LinearLayout.LayoutParams titleParams =
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(title, titleParams);

        topBar.addView(makeIconButton(
            R.drawable.ic_terminal, "Open Termux", textColor, v -> launchTermux()));

        main.addView(topBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View divider = new View(this);
        divider.setBackgroundColor(borderColor);
        main.addView(divider, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        FrameLayout contentHost = new FrameLayout(this);
        contentHost.setBackgroundColor(background);
        buildTabContent(contentHost, textColor, mutedColor);
        main.addView(contentHost, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        View bottomDivider = new View(this);
        bottomDivider.setBackgroundColor(borderColor);
        main.addView(bottomDivider, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        main.addView(buildBottomNav(background),
            new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        root.addView(main);

        scrim = new View(this);
        scrim.setBackgroundColor(Color.BLACK);
        scrim.setAlpha(0f);
        scrim.setVisibility(View.GONE);
        scrim.setOnClickListener(v -> closeSidebar());
        root.addView(scrim, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        sidebar = new LinearLayout(this);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        sidebar.setBackgroundColor(surface);
        sidebar.setPadding(dp(20), dp(20), dp(20), dp(20));
        sidebar.setElevation(dp(8));
        sidebar.setClickable(true);

        LinearLayout sideHeader = new LinearLayout(this);
        sideHeader.setOrientation(LinearLayout.HORIZONTAL);
        sideHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView sideTitle = new TextView(this);
        sideTitle.setText("Split management");
        sideTitle.setTextColor(textColor);
        sideTitle.setTextSize(18f);
        sideTitle.setTypeface(Typeface.DEFAULT_BOLD);
        sideHeader.addView(sideTitle, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        sideHeader.addView(makeIconButton(
            R.drawable.ic_close, "Close menu", textColor, v -> closeSidebar()));
        sidebar.addView(sideHeader, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View sideSpacer = new View(this);
        sidebar.addView(sideSpacer, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(16)));

        sidebar.addView(makeRoundedButton(
            "Update Base Apk", buttonBg, textColor, borderColor, buttonParams(),
            v -> {
                closeSidebar();
                pickApks(PICK_PACKAGE_SET);
            }));
        sidebar.addView(makeRoundedButton(
            "Install/Update Splits", buttonBg, textColor, borderColor, buttonParams(),
            v -> {
                closeSidebar();
                pickApks(PICK_FEATURE_APKS);
            }));
        sidebar.addView(makeRoundedButton(
            "Remove Split", buttonBg, textColor, borderColor, buttonParams(),
            v -> {
                closeSidebar();
                showRemovePicker();
            }));
        sidebar.addView(makeRoundedButton(
            "Splits Info", buttonBg, textColor, borderColor, buttonParams(),
            v -> {
                closeSidebar();
                startActivity(new Intent(this, SplitInfoActivity.class));
            }));

        View bottomSpacer = new View(this);
        sidebar.addView(bottomSpacer, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        statusText = new TextView(this);
        statusText.setTextSize(12f);
        statusText.setTextColor(mutedColor);
        refreshStatus();
        sidebar.addView(statusText, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams sidebarParams = new FrameLayout.LayoutParams(
            dp(300), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START);
        root.addView(sidebar, sidebarParams);

        if (sidebarOpen) {
            sidebar.setVisibility(View.VISIBLE);
            scrim.setVisibility(View.VISIBLE);
            scrim.setAlpha(0.4f);
        } else {
            sidebar.setVisibility(View.GONE);
        }
    }

    private void buildTabContent(FrameLayout host, int textColor, int mutedColor) {
        host.removeAllViews();
        if (selectedTab == TAB_TOOLS) {
            buildPermissionDashboard(host, textColor, mutedColor);
            return;
        }
        if (selectedTab != TAB_HOME) {
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setGravity(Gravity.CENTER);
            page.setBackgroundColor(Color.BLACK);

            TextView heading = new TextView(this);
            heading.setText(TAB_LABELS[selectedTab]);
            heading.setTextColor(textColor);
            heading.setTextSize(22f);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            heading.setGravity(Gravity.CENTER);
            page.addView(heading, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            TextView placeholder = new TextView(this);
            placeholder.setText("Content coming soon");
            placeholder.setTextColor(mutedColor);
            placeholder.setTextSize(14f);
            placeholder.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams placeholderParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            placeholderParams.topMargin = dp(8);
            page.addView(placeholder, placeholderParams);

            host.addView(page, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            return;
        }

        List<SplitMetadata> installed = loadInstalledSplitMetadata();

        if (installed.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No feature splits installed");
            empty.setTextColor(mutedColor);
            empty.setTextSize(14f);
            empty.setGravity(Gravity.CENTER);
            host.addView(empty, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
            return;
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.BLACK);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        grid.setUseDefaultMargins(false);
        int outer = dp(6);
        int halfGap = dp(4);
        grid.setPadding(outer, dp(6), outer, dp(12));

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int tileSize = (screenWidth - 2 * outer - 8 * halfGap) / 4;
        for (int i = 0; i < installed.size(); i++) {
            View tile = makeSplitTile(installed.get(i));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = tileSize;
            params.height = tileSize;
            params.rowSpec = GridLayout.spec(i / 4);
            params.columnSpec = GridLayout.spec(i % 4);
            params.setMargins(halfGap, halfGap, halfGap, halfGap);
            grid.addView(tile, params);
        }

        page.addView(grid, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        scroll.addView(page, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        host.addView(scroll, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private List<SplitMetadata> loadInstalledSplitMetadata() {
        List<SplitMetadata> result = new ArrayList<>();
        ApplicationInfo app = getApplicationInfo();
        String[] names = app.splitNames;
        String[] dirs = app.splitSourceDirs;
        if (names != null && dirs != null) {
            int count = Math.min(names.length, dirs.length);
            for (int i = 0; i < count; i++) {
                result.add(SplitMetadata.read(names[i], new File(dirs[i])));
            }
        }
        Collections.sort(result, (a, b) -> a.title.compareToIgnoreCase(b.title));
        return result;
    }

    private View makeSplitTile(SplitMetadata split) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(4), dp(4), dp(4), dp(4));
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setContentDescription("Open " + split.title);

        GradientDrawable background = new GradientDrawable();
        background.setColor(split.color);
        background.setCornerRadius(dp(18));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(18));
        tile.setBackground(new RippleDrawable(
            ColorStateList.valueOf(0x33FFFFFF), background, mask));

        ImageView icon = new ImageView(this);
        if (split.icon != null) {
            icon.setImageBitmap(split.icon);
        } else {
            icon.setImageResource(R.drawable.ic_tile_split);
        }
        icon.setColorFilter(0x99FFFFFF);
        tile.addView(icon, new LinearLayout.LayoutParams(dp(32), dp(32)));

        TextView label = new TextView(this);
        label.setText(split.title);
        label.setTextColor(Color.WHITE);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setLineSpacing(0f, 0.95f);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(6);
        tile.addView(label, labelParams);

        tile.setOnClickListener(v -> launchSplit(split));
        return tile;
    }

    private void buildPermissionDashboard(FrameLayout host, int textColor, int mutedColor) {
        PackageInfo packageInfo = null;
        try {
            packageInfo = getPackageManager().getPackageInfo(
                getPackageName(), PackageManager.GET_PERMISSIONS);
        } catch (Exception ignored) {
            // The dashboard still renders declared permissions without grant state.
        }

        List<String> declared = getBaseDeclaredPermissions();
        int grantedCount = 0;
        int requestedCount = 0;
        for (String permission : declared) {
            int index = findRequestedPermissionIndex(packageInfo, permission);
            if (index >= 0) {
                requestedCount++;
                if (isPermissionGranted(permission, packageInfo, index)) {
                    grantedCount++;
                }
            }
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(14), dp(16), dp(24));
        page.setBackgroundColor(Color.BLACK);

        TextView heading = new TextView(this);
        heading.setText("Permission dashboard");
        heading.setTextColor(textColor);
        heading.setTextSize(21f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        page.addView(heading);

        TextView subtitle = new TextView(this);
        subtitle.setText("Base-declared permissions and Android grant status. "
            + "Use the action on an ungranted permission to open the system grant screen "
            + "or copy its pm grant command.");
        subtitle.setTextColor(mutedColor);
        subtitle.setTextSize(13f);
        subtitle.setLineSpacing(0f, 1.12f);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = dp(6);
        page.addView(subtitle, subtitleParams);

        TextView summary = new TextView(this);
        summary.setText(declared.size() + " declared  |  " + requestedCount
            + " requested by Android  |  " + grantedCount + " granted");
        summary.setTextColor(Color.parseColor("#D1D5DB"));
        summary.setTextSize(12f);
        summary.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        summaryParams.topMargin = dp(12);
        page.addView(summary, summaryParams);

        if (declared.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No base permissions found in the installed APK manifest.");
            empty.setTextColor(mutedColor);
            empty.setTextSize(14f);
            empty.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams emptyParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            emptyParams.topMargin = dp(24);
            page.addView(empty, emptyParams);
        } else {
            for (String permission : declared) {
                int index = findRequestedPermissionIndex(packageInfo, permission);
                boolean requested = index >= 0;
                boolean granted = requested
                    && isPermissionGranted(permission, packageInfo, index);
                page.addView(makePermissionCard(permission, requested, granted, textColor, mutedColor));
            }
        }

        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        refreshParams.topMargin = dp(8);
        page.addView(makeRoundedButton(
            "Refresh permission status",
            Color.parseColor("#1A1A1A"), textColor, Color.parseColor("#262626"), refreshParams,
            v -> rebuildUI()));

        scroll.addView(page, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        host.addView(scroll, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private List<String> getBaseDeclaredPermissions() {
        LinkedHashSet<String> declared = new LinkedHashSet<>();
        try {
            ApkManifest.Info base = ApkManifest.read(new File(getApplicationInfo().sourceDir));
            declared.addAll(base.permissions);
        } catch (Exception ignored) {
            // Fall through to PackageManager's requested permissions.
        }
        if (declared.isEmpty()) {
            try {
                PackageInfo info = getPackageManager().getPackageInfo(
                    getPackageName(), PackageManager.GET_PERMISSIONS);
                if (info.requestedPermissions != null) {
                    Collections.addAll(declared, info.requestedPermissions);
                }
            } catch (Exception ignored) {
                // No permissions can be listed.
            }
        }
        return new ArrayList<>(declared);
    }

    private static int findRequestedPermissionIndex(PackageInfo packageInfo, String permission) {
        if (packageInfo == null || packageInfo.requestedPermissions == null) {
            return -1;
        }
        for (int i = 0; i < packageInfo.requestedPermissions.length; i++) {
            if (permission.equals(packageInfo.requestedPermissions[i])) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isPermissionFlagGranted(PackageInfo packageInfo, int index) {
        if (packageInfo == null || packageInfo.requestedPermissionsFlags == null
            || index < 0 || index >= packageInfo.requestedPermissionsFlags.length) {
            return false;
        }
        return (packageInfo.requestedPermissionsFlags[index]
            & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
    }

    /**
     * App-op permissions (overlay, all-files access, unknown-source installs) are not reflected
     * reliably in requestedPermissionsFlags, so ask their authoritative system APIs instead.
     * Notifications are also checked against the runtime permission on API 33+.
     */
    private boolean isPermissionGranted(String permission, PackageInfo packageInfo, int index) {
        if (Manifest.permission.SYSTEM_ALERT_WINDOW.equals(permission)) {
            return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        }
        if (Manifest.permission.MANAGE_EXTERNAL_STORAGE.equals(permission)
            && Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        if (Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(permission)
            && Build.VERSION.SDK_INT >= 26) {
            return getPackageManager().canRequestPackageInstalls();
        }
        if (Manifest.permission.POST_NOTIFICATIONS.equals(permission)) {
            if (Build.VERSION.SDK_INT >= 33) {
                return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
            }
            NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            return manager == null || manager.areNotificationsEnabled();
        }
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            return true;
        }
        return index >= 0 && isPermissionFlagGranted(packageInfo, index);
    }

    private View makePermissionCard(String permission, boolean requested, boolean granted,
                                    int textColor, int mutedColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(12), dp(12), dp(12));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.parseColor("#141414"));
        shape.setCornerRadius(dp(12));
        shape.setStroke(dp(1), Color.parseColor("#262626"));
        card.setBackground(shape);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = dp(10);

        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        textColumn.setLayoutParams(new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(this);
        name.setText(permission);
        name.setTextColor(textColor);
        name.setTextSize(12f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setLineSpacing(0f, 1.05f);
        textColumn.addView(name);

        TextView status = new TextView(this);
        if (!requested) {
            status.setText("Not requested on this Android");
            status.setTextColor(mutedColor);
        } else if (granted) {
            status.setText("Granted");
            status.setTextColor(Color.parseColor("#4ADE80"));
        } else {
            status.setText("Not granted");
            status.setTextColor(Color.parseColor("#FBBF24"));
        }
        status.setTextSize(12f);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(3);
        textColumn.addView(status, statusParams);
        card.addView(textColumn);

        if (requested && !granted) {
            String label = hasPermissionSettingsShortcut(permission)
                ? "Settings"
                : (isRuntimeGrantable(permission) ? "Allow" : "Copy cmd");
            card.addView(makeSmallActionButton(
                label, textColor,
                v -> handlePermissionAction(permission)));
        }
        card.setLayoutParams(cardParams);
        return card;
    }

    private Button makeSmallActionButton(String text, int textColor,
                                         View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(12f);
        button.setTextColor(textColor);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setSingleLine(true);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.parseColor("#252525"));
        shape.setCornerRadius(dp(10));
        shape.setStroke(dp(1), Color.parseColor("#3A3A3A"));
        button.setBackground(shape);
        if (Build.VERSION.SDK_INT >= 21) {
            button.setStateListAnimator(null);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
        params.setMarginStart(dp(10));
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private boolean hasPermissionSettingsShortcut(String permission) {
        return Manifest.permission.SYSTEM_ALERT_WINDOW.equals(permission)
            || Manifest.permission.MANAGE_EXTERNAL_STORAGE.equals(permission)
            || Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(permission);
    }

    private boolean isRuntimeGrantable(String permission) {
        if ("moe.shizuku.manager.permission.API_V23".equals(permission)) {
            return false;
        }
        if (Manifest.permission.POST_NOTIFICATIONS.equals(permission)
            || Manifest.permission.READ_MEDIA_IMAGES.equals(permission)
            || Manifest.permission.READ_EXTERNAL_STORAGE.equals(permission)
            || Manifest.permission.WRITE_EXTERNAL_STORAGE.equals(permission)) {
            return true;
        }
        try {
            PermissionInfo info = getPackageManager().getPermissionInfo(permission, 0);
            int base = info.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE;
            return base == PermissionInfo.PROTECTION_DANGEROUS;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void handlePermissionAction(String permission) {
        if (openPermissionSettings(permission)) {
            return;
        }
        if (isRuntimeGrantable(permission)) {
            requestPermissions(new String[]{permission}, REQUEST_RUNTIME_PERMISSION);
            return;
        }
        copyGrantCommand(permission);
    }

    private boolean openPermissionSettings(String permission) {
        Intent intent = null;
        Uri packageUri = Uri.parse("package:" + getPackageName());
        if (Manifest.permission.SYSTEM_ALERT_WINDOW.equals(permission)) {
            intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri);
        } else if (Manifest.permission.MANAGE_EXTERNAL_STORAGE.equals(permission)
            && Build.VERSION.SDK_INT >= 30) {
            intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri);
        } else if (Manifest.permission.REQUEST_INSTALL_PACKAGES.equals(permission)
            && Build.VERSION.SDK_INT >= 26) {
            intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri);
        }
        if (intent == null) {
            return false;
        }
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException exception) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri));
                return true;
            } catch (ActivityNotFoundException | SecurityException ignored) {
                Toast.makeText(this, "Unable to open settings for this permission.",
                    Toast.LENGTH_LONG).show();
                return true;
            }
        }
    }

    private void copyGrantCommand(String permission) {
        String command = "pm grant " + getPackageName() + " " + permission;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("pm grant command", command));
        }
        Toast.makeText(this, "Copied: " + command, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RUNTIME_PERMISSION) {
            rebuildUI();
        }
    }

    private View buildBottomNav(int background) {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(background);
        nav.setPadding(0, dp(6), 0, dp(6));

        for (int i = 0; i < TAB_LABELS.length; i++) {
            final int index = i;
            boolean selected = index == selectedTab;

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(TAB_LABELS[index]);
            item.setPadding(dp(4), dp(2), dp(4), dp(2));
            int ripple = selectableBackground();
            if (ripple != 0) {
                item.setBackgroundResource(ripple);
            }

            FrameLayout pill = new FrameLayout(this);
            GradientDrawable pillBackground = new GradientDrawable();
            pillBackground.setColor(selected ? Color.parseColor("#2A2A2A") : Color.TRANSPARENT);
            pillBackground.setCornerRadius(dp(16));
            pill.setBackground(pillBackground);

            ImageView icon = new ImageView(this);
            icon.setImageResource(TAB_ICONS[index]);
            icon.setColorFilter(selected ? Color.WHITE : Color.parseColor("#8B8F98"));
            pill.addView(icon, new FrameLayout.LayoutParams(
                dp(22), dp(22), Gravity.CENTER));
            item.addView(pill, new LinearLayout.LayoutParams(dp(58), dp(32)));

            TextView label = new TextView(this);
            label.setText(TAB_LABELS[index]);
            label.setTextColor(selected ? Color.WHITE : Color.parseColor("#8B8F98"));
            label.setTextSize(11f);
            label.setGravity(Gravity.CENTER);
            label.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            labelParams.topMargin = dp(3);
            item.addView(label, labelParams);

            item.setOnClickListener(v -> {
                if (selectedTab != index) {
                    selectedTab = index;
                    rebuildUI();
                }
            });
            nav.addView(item, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        return nav;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private int selectableBackground() {
        TypedValue value = new TypedValue();
        if (getTheme().resolveAttribute(
            android.R.attr.selectableItemBackgroundBorderless, value, true)) {
            return value.resourceId;
        }
        return 0;
    }

    private ImageButton makeIconButton(int iconRes, String description, int tint,
                                       View.OnClickListener listener) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(iconRes);
        button.setContentDescription(description);
        button.setColorFilter(tint);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setPadding(dp(10), dp(10), dp(10), dp(10));
        int background = selectableBackground();
        if (background != 0) {
            button.setBackgroundResource(background);
        } else {
            button.setBackgroundColor(Color.TRANSPARENT);
        }
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        button.setOnClickListener(listener);
        return button;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(12);
        return params;
    }

    private Button makeRoundedButton(String text, int background, int textColor,
                                     int strokeColor, LinearLayout.LayoutParams params,
                                     View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(15f);
        button.setTextColor(textColor);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setPadding(dp(18), dp(12), dp(18), dp(12));
        button.setMinHeight(dp(48));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(12));
        shape.setStroke(dp(1), strokeColor);
        button.setBackground(shape);
        if (Build.VERSION.SDK_INT >= 21) {
            button.setStateListAnimator(null);
        }
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private void toggleSidebar() {
        if (sidebarOpen) {
            closeSidebar();
        } else {
            openSidebar();
        }
    }

    private void openSidebar() {
        if (sidebar == null || scrim == null || sidebarOpen) {
            return;
        }
        sidebarOpen = true;
        int width = sidebar.getWidth() > 0 ? sidebar.getWidth() : dp(300);
        sidebar.setVisibility(View.VISIBLE);
        sidebar.setTranslationX(-width);
        scrim.setVisibility(View.VISIBLE);
        scrim.setAlpha(0f);
        sidebar.animate().translationX(0f).setDuration(180).start();
        scrim.animate().alpha(0.4f).setDuration(180).start();
    }

    private void closeSidebar() {
        if (sidebar == null || scrim == null || !sidebarOpen) {
            return;
        }
        sidebarOpen = false;
        final LinearLayout closingSidebar = sidebar;
        final View closingScrim = scrim;
        closingSidebar.animate()
            .translationX(-closingSidebar.getWidth())
            .setDuration(160)
            .withEndAction(() -> {
                if (!sidebarOpen) closingSidebar.setVisibility(View.GONE);
            })
            .start();
        closingScrim.animate()
            .alpha(0f)
            .setDuration(160)
            .withEndAction(() -> {
                if (!sidebarOpen) closingScrim.setVisibility(View.GONE);
            })
            .start();
    }

    @Override
    public void onBackPressed() {
        if (sidebarOpen) {
            closeSidebar();
            return;
        }
        super.onBackPressed();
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

    private void refreshStatus() {
        if (statusText == null) return;
        String[] splits = getApplicationInfo().splitNames;
        StringBuilder status = new StringBuilder("Installed splits: ");
        if (splits == null || splits.length == 0) {
            status.append("none (base only)");
        } else {
            for (int i = 0; i < splits.length; i++) {
                if (i > 0) status.append(", ");
                status.append(splits[i]);
            }
        }
        statusText.setText(status.toString());
    }

    private void launchTermux() {
        Intent launchIntent = getPackageManager().getLaunchIntentForPackage("com.termux");
        if (launchIntent == null) {
            Toast.makeText(this, "Termux is not installed.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            startActivity(launchIntent);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, "Unable to open Termux.", Toast.LENGTH_LONG).show();
        }
    }

    private void launchSplit(SplitMetadata split) {
        if (split == null) {
            return;
        }
        String splitName = split.splitName;
        String label = split.title;
        if (!isSplitInstalled(splitName)) {
            Toast.makeText(this, label + " split not installed.", Toast.LENGTH_LONG).show();
            return;
        }
        File splitApk = findInstalledSplitFile(splitName);
        if (splitApk != null) {
            List<String> missing = BaseRebuilder.missingPermissions(
                this, Collections.singletonList(splitApk));
            if (!missing.isEmpty()) {
                showMissingPermissionsDialog(
                    Collections.singletonList(ApkFile.installed(splitApk, splitName)),
                    missing, false);
                return;
            }
        }
        if (split.activityName == null || split.activityName.trim().isEmpty()) {
            Toast.makeText(this, label + " split has no activity metadata.",
                Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent intent = new Intent();
            intent.setClassName(getPackageName(), split.activityName.trim());
            if (intent.resolveActivity(getPackageManager()) == null) {
                Toast.makeText(this, label + " split not installed.", Toast.LENGTH_LONG).show();
                return;
            }
            startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, label + " split not installed.", Toast.LENGTH_LONG).show();
        }
    }

    private void pickApks(int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/vnd.android.package-archive");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(intent, requestCode);
    }

    private void showRemovePicker() {
        String[] splits = getApplicationInfo().splitNames;
        if (splits == null || splits.length == 0) {
            Toast.makeText(this, "No splits installed.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(this, SplitPickerActivity.class);
        intent.putExtra("splits", splits);
        startActivityForResult(intent, PICK_SPLIT_TO_REMOVE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_SPLIT_TO_REMOVE && resultCode == RESULT_OK && data != null) {
            String splitName = data.getStringExtra("selected_split");
            if (splitName != null) removeSplit(splitName);
            return;
        }
        if ((requestCode != PICK_FEATURE_APKS && requestCode != PICK_PACKAGE_SET)
            || resultCode != RESULT_OK || data == null) {
            return;
        }

        List<Uri> selected = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                selected.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            selected.add(data.getData());
        }
        if (selected.isEmpty()) {
            Toast.makeText(this, "No APKs selected.", Toast.LENGTH_LONG).show();
        } else if (requestCode == PICK_PACKAGE_SET) {
            replacePackageSet(selected);
        } else {
            installFeatureSplits(selected);
        }
    }

    private void replacePackageSet(List<Uri> uris) {
        try {
            List<ApkFile> apks = readApks(uris);
            ApkFile base = null;
            Set<String> splitNames = new HashSet<>();
            for (ApkFile apk : apks) {
                if (!getPackageName().equals(apk.manifest.packageName)) {
                    throw new IllegalArgumentException("Every APK must belong to " + getPackageName() + ".");
                }
                String splitName = apk.splitName;
                if (splitName == null) {
                    if (base != null) throw new IllegalArgumentException("Select exactly one base APK.");
                    base = apk;
                } else {
                    validateSplitName(splitName);
                    if (!splitNames.add(splitName)) {
                        throw new IllegalArgumentException("Duplicate split: " + splitName);
                    }
                }
            }
            if (base == null) throw new IllegalArgumentException("Select a base APK and any feature APKs.");
            long versionCode = base.manifest.versionCode;
            for (ApkFile apk : apks) {
                if (apk.manifest.versionCode != versionCode) {
                    throw new IllegalArgumentException("All APKs must have matching version codes.");
                }
            }
            List<ApkFile> selectedSplits = new ArrayList<>();
            for (ApkFile apk : apks) {
                if (apk != base) selectedSplits.add(apk);
            }
            List<String> missing = BaseRebuilder.missingPermissions(
                apkFiles(selectedSplits), new HashSet<>(base.manifest.permissions));
            if (!missing.isEmpty()) {
                showMissingPermissionsDialog(selectedSplits, missing, true);
                return;
            }
            long installedVersion = getVersionCode(getPackageManager().getPackageInfo(getPackageName(), 0));
            if (versionCode < installedVersion) {
                shareDowngradePackageSet(uris);
                return;
            }

            List<ApkFile> ordered = new ArrayList<>();
            ordered.add(base);
            for (ApkFile apk : apks) {
                if (apk != base) ordered.add(apk);
            }
            commitApkSet(ordered, "Replacing package set...");
        } catch (Exception exception) {
            showError("Package set rejected: ", exception);
        }
    }

    private void shareDowngradePackageSet(List<Uri> uris) {
        Intent share = new Intent(Intent.ACTION_SEND_MULTIPLE);
        share.setType("application/vnd.android.package-archive");
        share.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris));
        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        ClipData clipData = new ClipData(
            "APK package set",
            new String[]{"application/vnd.android.package-archive"},
            new ClipData.Item(uris.get(0)));
        for (int i = 1; i < uris.size(); i++) {
            clipData.addItem(new ClipData.Item(uris.get(i)));
        }
        share.setClipData(clipData);

        Intent chooser = Intent.createChooser(share, "Install downgraded package set");
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(chooser);
    }

    private void installFeatureSplits(List<Uri> uris) {
        try {
            List<ApkFile> selected = readApks(uris);
            long installedVersion = getVersionCode(getPackageManager().getPackageInfo(getPackageName(), 0));
            Set<String> splitNames = new HashSet<>();
            for (ApkFile apk : selected) {
                if (!getPackageName().equals(apk.manifest.packageName)) {
                    throw new IllegalArgumentException("Every APK must belong to " + getPackageName() + ".");
                }
                String splitName = apk.splitName;
                if (splitName == null) {
                    throw new IllegalArgumentException("Select feature split APKs, not a base APK.");
                }
                validateSplitName(splitName);
                if (!splitNames.add(splitName)) {
                    throw new IllegalArgumentException("Duplicate split: " + splitName);
                }
                if (apk.manifest.versionCode != installedVersion) {
                    throw new IllegalArgumentException("Feature APK version codes must match the installed base.");
                }
            }
            List<String> missing = BaseRebuilder.missingPermissions(this, apkFiles(selected));
            if (!missing.isEmpty()) {
                showMissingPermissionsDialog(selected, missing, false);
                return;
            }

            List<ApkFile> packageSet = getInstalledPackageSet(splitNames);
            packageSet.addAll(selected);
            commitApkSet(packageSet, "Installing/updating feature splits...");
        } catch (Exception exception) {
            showError("Feature install rejected: ", exception);
        }
    }

    private List<ApkFile> readApks(List<Uri> uris) throws Exception {
        List<ApkFile> apks = new ArrayList<>();
        for (int i = 0; i < uris.size(); i++) {
            File file = new File(getCacheDir(), "selected_apk_" + i + ".apk");
            try (InputStream input = getContentResolver().openInputStream(uris.get(i));
                 OutputStream output = new FileOutputStream(file)) {
                if (input == null) throw new IllegalArgumentException("Unable to read a selected APK.");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            ApkManifest.Info manifest;
            try {
                manifest = ApkManifest.read(file);
            } catch (Exception exception) {
                throw new IllegalArgumentException("A selected file is not a readable APK.");
            }
            apks.add(ApkFile.selected(file, manifest));
        }
        return apks;
    }

    private long getVersionCode(PackageInfo packageInfo) {
        return Build.VERSION.SDK_INT >= 28 ? packageInfo.getLongVersionCode() : packageInfo.versionCode;
    }

    private void validateSplitName(String splitName) {
        if (splitName.isEmpty() || !VALID_SPLIT_NAME.matcher(splitName).matches()) {
            throw new IllegalArgumentException("Invalid feature split name: " + splitName);
        }
    }

    private List<ApkFile> getInstalledPackageSet(Set<String> replacedSplits) throws Exception {
        ApplicationInfo app = getApplicationInfo();
        List<ApkFile> packageSet = new ArrayList<>();
        packageSet.add(ApkFile.installed(new File(app.sourceDir), null));
        packageSet.addAll(getInstalledSplitFiles(replacedSplits));
        return packageSet;
    }

    private List<ApkFile> getInstalledSplitFiles(Set<String> excludedSplits) throws Exception {
        ApplicationInfo app = getApplicationInfo();
        List<ApkFile> packageSet = new ArrayList<>();
        String[] names = app.splitNames;
        String[] paths = app.splitSourceDirs;
        if (names != null && paths != null) {
            if (names.length != paths.length) {
                throw new IllegalStateException("Installed split metadata is inconsistent.");
            }
            for (int i = 0; i < names.length; i++) {
                if (!excludedSplits.contains(names[i])) {
                    packageSet.add(ApkFile.installed(new File(paths[i]), names[i]));
                }
            }
        }
        return packageSet;
    }

    private File findInstalledSplitFile(String splitName) {
        ApplicationInfo app = getApplicationInfo();
        String[] names = app.splitNames;
        String[] paths = app.splitSourceDirs;
        if (names == null || paths == null || names.length != paths.length) {
            return null;
        }
        for (int i = 0; i < names.length; i++) {
            if (splitName.equals(names[i])) {
                return new File(paths[i]);
            }
        }
        return null;
    }

    private static List<File> apkFiles(List<ApkFile> apks) {
        List<File> files = new ArrayList<>();
        for (ApkFile apk : apks) {
            files.add(apk.file);
        }
        return files;
    }

    private void showMissingPermissionsDialog(final List<ApkFile> selectedSplits,
                                              final List<String> missing,
                                              final boolean replaceExistingSet) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < missing.size(); i++) {
            if (i > 0) list.append('\n');
            list.append("\u2022 ").append(missing.get(i));
        }
        String subject = selectedSplits != null && selectedSplits.size() > 1
            ? "These splits require" : "This split requires";
        String message = subject + " the base to be rebuilt with new permissions:\n\n"
            + list + "\n\nRebuild the base now?";
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("New base permissions required")
            .setMessage(message)
            .setPositiveButton("Yes", (dialog, which) -> startBaseRebuild(
                selectedSplits, missing, replaceExistingSet))
            .setNegativeButton("No", null)
            .show();
    }

    private void startBaseRebuild(final List<ApkFile> selectedSplits,
                                  final List<String> missing,
                                  final boolean replaceExistingSet) {
        if (rebuildingBase) {
            Toast.makeText(this, "A base rebuild is already running.", Toast.LENGTH_LONG).show();
            return;
        }
        rebuildingBase = true;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AlertDialog progress = new AlertDialog.Builder(
            this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Rebuilding base")
            .setMessage("Preparing...")
            .setCancelable(false)
            .create();
        rebuildDialog = progress;
        progress.show();

        new Thread(() -> {
            try {
                BaseRebuilder.Outcome outcome = BaseRebuilder.rebuildBaseWithPermissions(
                    getApplicationContext(), missing, message -> mainHandler.post(() -> {
                        if (rebuildDialog != null && rebuildDialog.isShowing()) {
                            rebuildDialog.setMessage(message);
                        }
                    }));
                mainHandler.post(() -> {
                    rebuildingBase = false;
                    dismissRebuildDialog(progress);
                    try {
                        installRebuiltBase(outcome, selectedSplits, replaceExistingSet);
                    } catch (Exception exception) {
                        showRebuildError("Rebuilt base install failed", exception);
                    }
                });
            } catch (Exception exception) {
                mainHandler.post(() -> {
                    rebuildingBase = false;
                    dismissRebuildDialog(progress);
                    showRebuildError("Base rebuild failed", exception);
                });
            }
        }, "base-permission-rebuild").start();
    }

    private void dismissRebuildDialog(AlertDialog progress) {
        try {
            if (progress.isShowing()) {
                progress.dismiss();
            }
        } catch (Exception ignored) {
        }
        if (rebuildDialog == progress) {
            rebuildDialog = null;
        }
    }

    private void installRebuiltBase(BaseRebuilder.Outcome outcome,
                                    List<ApkFile> selectedSplits,
                                    boolean replaceExistingSet) throws Exception {
        List<ApkFile> splits = new ArrayList<>();
        if (replaceExistingSet) {
            if (selectedSplits != null) {
                splits.addAll(selectedSplits);
            }
        } else if (selectedSplits != null) {
            Set<String> replaced = new HashSet<>();
            for (ApkFile split : selectedSplits) {
                if (split.splitName != null) replaced.add(split.splitName);
            }
            splits.addAll(getInstalledSplitFiles(replaced));
            splits.addAll(selectedSplits);
        } else {
            splits.addAll(getInstalledSplitFiles(Collections.emptySet()));
        }
        installRebuiltBaseWithSplits(
            outcome, splits, "Installing rebuilt base and splits...");
    }

    private void installRebuiltBaseWithSplits(BaseRebuilder.Outcome outcome,
                                              List<ApkFile> splits,
                                              String message) throws Exception {
        List<ApkFile> packageSet = new ArrayList<>();
        packageSet.add(ApkFile.selected(outcome.apkFile, outcome.manifest));
        packageSet.addAll(splits);
        for (ApkFile apk : packageSet) {
            if (apk.splitName == null) {
                continue;
            }
            ApkManifest.Info manifest = apk.manifest != null
                ? apk.manifest : ApkManifest.read(apk.file);
            if (manifest.versionCode != outcome.manifest.versionCode) {
                throw new IllegalArgumentException("Split " + apk.splitName
                    + " versionCode does not match the rebuilt base.");
            }
        }
        commitApkSet(packageSet, message);
    }

    private void showRebuildError(String title, Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isEmpty()) {
            message = exception.getClass().getSimpleName();
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show();
    }

    private void removeSplit(final String splitName) {
        try {
            ApplicationInfo app = getApplicationInfo();
            String[] names = app.splitNames;
            String[] paths = app.splitSourceDirs;
            if (names == null || paths == null || names.length != paths.length) {
                throw new IllegalStateException("Installed split metadata is unavailable.");
            }
            File removedApk = null;
            List<ApkFile> remainingSplits = new ArrayList<>();
            List<File> remainingFiles = new ArrayList<>();
            for (int i = 0; i < names.length; i++) {
                File splitFile = new File(paths[i]);
                if (names[i].equals(splitName)) {
                    removedApk = splitFile;
                } else {
                    remainingSplits.add(ApkFile.installed(splitFile, names[i]));
                    remainingFiles.add(splitFile);
                }
            }
            if (removedApk == null) {
                throw new IllegalArgumentException("That split is no longer installed.");
            }

            Set<String> basePermissions = new HashSet<>();
            try {
                basePermissions.addAll(ApkManifest.read(new File(app.sourceDir)).permissions);
            } catch (Exception ignored) {
                // Without the base manifest, keep the normal removal flow.
            }
            List<String> unused = BaseRebuilder.unusedPermissions(
                removedApk, remainingFiles, basePermissions);
            if (unused.isEmpty()) {
                commitRemoval(remainingSplits, splitName);
                return;
            }
            String label = SplitMetadata.read(splitName, removedApk).title;
            showUnusedPermissionsDialog(
                splitName, label, unused, remainingSplits);
        } catch (Exception exception) {
            showError("Remove failed: ", exception);
        }
    }

    private void showUnusedPermissionsDialog(final String splitName,
                                             final String label,
                                             final List<String> unusedPermissions,
                                             final List<ApkFile> remainingSplits) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < unusedPermissions.size(); i++) {
            if (i > 0) list.append('\n');
            list.append("\u2022 ").append(unusedPermissions.get(i));
        }
        String message = "Removing " + label
            + " leaves these base permissions unused by any remaining split:\n\n"
            + list + "\n\nRebuild the base without them, or remove the split and keep the "
            + "permissions?";
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Unused base permissions")
            .setMessage(message)
            .setPositiveButton("Rebuild without", (dialog, which) ->
                startPermissionRemovalRebuild(splitName, unusedPermissions, remainingSplits))
            .setNegativeButton("Keep permissions", (dialog, which) ->
                commitRemoval(remainingSplits, splitName))
            .setNeutralButton("Cancel", null)
            .show();
    }

    private void commitRemoval(List<ApkFile> remainingSplits, String splitName) {
        try {
            ApplicationInfo app = getApplicationInfo();
            List<ApkFile> packageSet = new ArrayList<>();
            packageSet.add(ApkFile.installed(new File(app.sourceDir), null));
            packageSet.addAll(remainingSplits);
            commitApkSet(packageSet, "Removing " + splitName + "...");
        } catch (Exception exception) {
            showError("Remove failed: ", exception);
        }
    }

    private void startPermissionRemovalRebuild(final String splitName,
                                               final List<String> permissions,
                                               final List<ApkFile> remainingSplits) {
        if (rebuildingBase) {
            Toast.makeText(this, "A base rebuild is already running.", Toast.LENGTH_LONG).show();
            return;
        }
        rebuildingBase = true;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AlertDialog progress = new AlertDialog.Builder(
            this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Rebuilding base without permissions")
            .setMessage("Preparing...")
            .setCancelable(false)
            .create();
        rebuildDialog = progress;
        progress.show();

        new Thread(() -> {
            try {
                BaseRebuilder.Outcome outcome = BaseRebuilder.rebuildBaseWithoutPermissions(
                    getApplicationContext(), permissions, message -> mainHandler.post(() -> {
                        if (rebuildDialog != null && rebuildDialog.isShowing()) {
                            rebuildDialog.setMessage(message);
                        }
                    }));
                mainHandler.post(() -> {
                    rebuildingBase = false;
                    dismissRebuildDialog(progress);
                    try {
                        installRebuiltBaseWithSplits(outcome, remainingSplits,
                            "Removing " + splitName + " and installing rebuilt base...");
                    } catch (Exception exception) {
                        showRebuildError("Rebuilt base install failed", exception);
                    }
                });
            } catch (Exception exception) {
                mainHandler.post(() -> {
                    rebuildingBase = false;
                    dismissRebuildDialog(progress);
                    showRebuildError("Base rebuild failed", exception);
                });
            }
        }, "base-permission-removal-rebuild").start();
    }

    private void commitApkSet(List<ApkFile> packageSet, String message) throws Exception {
        PackageInstaller installer = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
            new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(getPackageName());
        params.setDontKillApp(true);
        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = null;
        try {
            session = installer.openSession(sessionId);
            Set<String> writtenSplits = new HashSet<>();
            boolean wroteBase = false;
            for (ApkFile apk : packageSet) {
                String splitName = apk.splitName;
                String entryName;
                if (splitName == null) {
                    if (wroteBase) throw new IllegalArgumentException("Package set contains multiple base APKs.");
                    wroteBase = true;
                    entryName = "base.apk";
                } else {
                    validateSplitName(splitName);
                    if (!writtenSplits.add(splitName)) {
                        throw new IllegalArgumentException("Package set contains duplicate split: " + splitName);
                    }
                    entryName = "split_" + splitName + ".apk";
                }
                addFileToSession(session, apk.file, entryName);
            }
            if (!wroteBase) throw new IllegalArgumentException("Package set does not contain a base APK.");

            Intent callback = new Intent(this, InstallResultReceiver.class);
            PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this, sessionId, callback, PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(pendingIntent.getIntentSender());
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        } catch (Exception exception) {
            installer.abandonSession(sessionId);
            throw exception;
        } finally {
            if (session != null) session.close();
        }
    }

    private void addFileToSession(PackageInstaller.Session session, File file, String name) throws Exception {
        try (InputStream input = new FileInputStream(file);
             OutputStream output = session.openWrite(name, 0, file.length())) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            session.fsync(output);
        }
    }

    private void showError(String prefix, Exception exception) {
        String message = exception.getMessage();
        Toast.makeText(this, prefix + (message == null ? exception.getClass().getSimpleName() : message),
            Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!packageChangeReceiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(InstallResultReceiver.ACTION_INSTALL_FINISHED);
            filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(packageChangeReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(packageChangeReceiver, filter);
            }
            packageChangeReceiverRegistered = true;
        }
    }

    @Override
    protected void onStop() {
        if (packageChangeReceiverRegistered) {
            unregisterReceiver(packageChangeReceiver);
            packageChangeReceiverRegistered = false;
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuildUI();
    }

    private static final class ApkFile {
        final File file;
        final ApkManifest.Info manifest;
        final String splitName;

        private ApkFile(File file, ApkManifest.Info manifest, String splitName) {
            this.file = file;
            this.manifest = manifest;
            this.splitName = splitName;
        }

        static ApkFile selected(File file, ApkManifest.Info manifest) {
            return new ApkFile(file, manifest, manifest.splitName);
        }

        static ApkFile installed(File file, String splitName) {
            return new ApkFile(file, null, splitName);
        }
    }
}
