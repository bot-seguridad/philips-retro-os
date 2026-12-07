package com.philips.retroos;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    // Philips CRT on-screen-display palette: warm ivory, charcoal and muted brick red.
    private static final int INK = Color.rgb(48, 44, 38);
    private static final int DEEP = Color.rgb(37, 39, 38);
    private static final int PAPER = 0xFFF0EBDD;
    private static final int PANEL = 0xFFE2E5D8;
    private static final int HEADER = 0xFF252529;
    private static final int ACCENT = 0xFFB65343;
    private static final int ACCENT_DARK = 0xFF7F382E;
    private static final int BORDER = 0xFF77766B;
    private static final int PAGE_BG = 0xF0E9E5D8;
    private static final String PREFS = "philips_retro_prefs";
    private static final String UPDATE_MANIFEST_URL = "https://raw.githubusercontent.com/bot-seguridad/philips-retro-os/main/updates/latest.json";
    private static final int DEFAULT_UPDATE_INTERVAL_SECONDS = 2;
    private static final int[] UPDATE_INTERVAL_OPTIONS_SECONDS = {2, 5, 10, 30};
    private static final int HOME_ROLE_REQUEST = 740;
    private final Handler handler = new Handler();
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<MenuItemView> menuItems = new ArrayList<>();
    private final List<String> menuActions = new ArrayList<>();
    private FrameLayout root;
    private FrameLayout contentArea;
    private LinearLayout menuColumn;
    private ScrollView activeScrollView;
    private View lastContentFocus;
    private TextView clock;
    private TextView updateStatusView;
    private String currentPage = "INICIO";
    private String availableVersion;
    private String availableApkUrl;
    private String releaseNotes = "";
    private String updateMessage = "Buscando una versión estable…";
    private AlertDialog mandatoryUpdateDialog;
    private boolean checkingUpdate = false;
    private boolean downloadingUpdate = false;
    // Set only when we return from Android's Home/App details settings.
    private boolean homeVerificationPending = false;

    private static final String PREF_SHORTCUT_FLOW = "shortcut_flow_component";
    private static final String PREF_SHORTCUT_YOUTUBE = "shortcut_youtube_component";
    private static final String PREF_CUSTOM_SHORTCUTS = "custom_shortcuts_json";
    private final int[] menuColors = {
            0xFFD9E1D5, 0xFFE5E0D1, 0xFFD7E0DC, 0xFFE7D9CF,
            0xFFDDD9D0, 0xFFE8E1C9, 0xFFD9E0D2, 0xFFE6D8CE
    };

    private final Runnable updateCheckTick = new Runnable() {
        @Override public void run() {
            if (!isFinishing() && automaticUpdatesEnabled()) {
                long retryDelay = getUpdateRetryDelayMs();
                if (retryDelay > 0L) {
                    handler.postDelayed(this, retryDelay);
                    return;
                }
                checkForUpdates(false);
                handler.postDelayed(this, getUpdateIntervalMs());
            }
        }
    };

    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (clock != null) {
                // Use the TV stick's system date, time zone and 24-hour clock.
                clock.setText(new SimpleDateFormat("EEE d MMM   HH:mm", new Locale("es", "AR"))
                        .format(new Date()).toUpperCase(new Locale("es", "AR")));
            }
            handler.postDelayed(this, 30000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(DEEP);
        getWindow().setNavigationBarColor(DEEP);
        showImmersive();
        buildShell();
        loadCachedUpdateManifest();
        showPage("INICIO");
        if (!menuItems.isEmpty()) menuItems.get(0).requestFocus();
        if (automaticUpdatesEnabled()) {
            long retryDelay = getUpdateRetryDelayMs();
            if (retryDelay > 0L) handler.postDelayed(updateCheckTick, retryDelay);
            else checkForUpdates(false);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        showImmersive();
        handler.removeCallbacks(clockTick);
        handler.post(clockTick);
        handler.removeCallbacks(updateCheckTick);
        if (automaticUpdatesEnabled()) {
            long retryDelay = getUpdateRetryDelayMs();
            if (retryDelay > 0L) {
                handler.postDelayed(updateCheckTick, retryDelay);
            } else {
                long interval = getUpdateIntervalMs();
                long last = getPrefs().getLong("last_update_check", 0L);
                long elapsed = last == 0L ? interval : Math.max(0L, System.currentTimeMillis() - last);
                if (last == 0L || elapsed >= interval) checkForUpdates(false);
                long remaining = last == 0L || elapsed >= interval ? interval : interval - elapsed;
                handler.postDelayed(updateCheckTick, Math.max(1000L, remaining));
            }
        }
        if (availableApkUrl != null && isNewerVersion(availableVersion, BuildConfig.VERSION_NAME)) {
            handler.postDelayed(this::showMandatoryUpdateDialog, 350L);
        }
        if (homeVerificationPending) {
            homeVerificationPending = false;
            handler.postDelayed(() -> {
                if (!isFinishing()) showHomeVerificationResult();
            }, 650L);
        }
    }

    @Override protected void onPause() {
        handler.removeCallbacks(clockTick);
        handler.removeCallbacks(updateCheckTick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        io.shutdownNow();
        super.onDestroy();
    }

    private void showImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int fill, int stroke, int strokeWidth, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        if (strokeWidth > 0) d.setStroke(dp(strokeWidth), stroke);
        return d;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size * 1.20f);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setIncludeFontPadding(true);
        return t;
    }

    private void buildShell() {
        root = new FrameLayout(this);
        root.setBackgroundColor(DEEP);
        root.addView(new RetroSceneView(this), new FrameLayout.LayoutParams(-1, -1));
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int menuW = Math.max(dp(205), (int) (screenW * 0.355f));
        menuW = Math.min(menuW, (int) (screenW * 0.43f));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(5), dp(5), dp(5), dp(5));
        panel.setBackground(shape(PAGE_BG, BORDER, 1, 1));
        panel.setElevation(dp(1));

        TextView logo = label("PHILIPS  •  RETRO", 16, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(shape(HEADER, BORDER, 1, 1));
        panel.addView(logo, new LinearLayout.LayoutParams(-1, dp(38)));

        TextView sub = label("MENÚ PRINCIPAL", 10, INK, true);
        sub.setGravity(Gravity.CENTER);
        sub.setBackground(shape(PANEL, BORDER, 1, 0));
        panel.addView(sub, new LinearLayout.LayoutParams(-1, dp(24)));

        ScrollView menuScroll = new ScrollView(this);
        menuScroll.setSmoothScrollingEnabled(true);
        menuScroll.setVerticalScrollBarEnabled(false);
        menuColumn = new LinearLayout(this);
        menuColumn.setOrientation(LinearLayout.VERTICAL);
        menuScroll.addView(menuColumn, new ScrollView.LayoutParams(-1, -2));
        panel.addView(menuScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        populateMenuItems();

        TextView footer = label("OK  SELECCIONAR   •   BACK  VOLVER", 8, INK, true);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(2), dp(3), dp(2), dp(3));
        panel.addView(footer, new LinearLayout.LayoutParams(-1, dp(24)));
        FrameLayout.LayoutParams menuLp = new FrameLayout.LayoutParams(menuW, (int) (screenH * 0.88f), Gravity.LEFT | Gravity.CENTER_VERTICAL);
        menuLp.leftMargin = dp(12);
        root.addView(panel, menuLp);

        clock = label("", 17, Color.WHITE, true);
        clock.setGravity(Gravity.CENTER);
        clock.setMinWidth(dp(168));
        clock.setPadding(dp(9), dp(2), dp(9), dp(2));
        clock.setShadowLayer(3f, 1f, 1f, Color.BLACK);
        clock.setBackground(shape(0xCC252529, BORDER, 1, 1));
        FrameLayout.LayoutParams clockLp = new FrameLayout.LayoutParams(-2, dp(42), Gravity.TOP | Gravity.RIGHT);
        clockLp.rightMargin = dp(14);
        clockLp.topMargin = dp(10);
        root.addView(clock, clockLp);

        contentArea = new FrameLayout(this);
        FrameLayout.LayoutParams contentLp = new FrameLayout.LayoutParams(
                Math.max(dp(130), screenW - menuW - dp(38)),
                (int) (screenH * 0.78f), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        contentLp.rightMargin = dp(12);
        root.addView(contentArea, contentLp);
        setContentView(root);
    }

    private class MenuItemView extends LinearLayout {
        private final FrameLayout iconBox;
        private final TextView glyphView;
        private final TextView text;
        private final int baseColor;
        private final String baseTitle;

        MenuItemView(String glyph, String title, int color, Drawable appIcon) {
            super(MainActivity.this);
            baseColor = color;
            baseTitle = title;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(3), dp(2), dp(3), dp(2));
            setFocusable(true);
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);

            iconBox = new FrameLayout(MainActivity.this);
            iconBox.setBackground(shape(color, BORDER, 1, 1));
            glyphView = label(glyph, 22, INK, true);
            glyphView.setGravity(Gravity.CENTER);
            iconBox.addView(glyphView, new FrameLayout.LayoutParams(-1, -1));
            if (appIcon != null) {
                ImageView image = new ImageView(MainActivity.this);
                image.setImageDrawable(appIcon);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                image.setPadding(dp(5), dp(5), dp(5), dp(5));
                iconBox.addView(image, new FrameLayout.LayoutParams(-1, -1));
                glyphView.setVisibility(View.GONE);
            }
            addView(iconBox, new LinearLayout.LayoutParams(dp(43), -1));

            text = label(title.toUpperCase(new Locale("es", "AR")), 12, INK, true);
            text.setSingleLine(true);
            text.setPadding(dp(9), 0, dp(3), 0);
            addView(text, new LinearLayout.LayoutParams(0, -1, 1));
            setSelectedLook(false);
        }

        void setSelectedLook(boolean focused) {
            int fill = focused ? ACCENT : PANEL;
            int edge = focused ? ACCENT_DARK : BORDER;
            setBackground(shape(fill, edge, focused ? 2 : 1, 0));
            text.setTextColor(focused ? PAPER : INK);
            iconBox.setBackground(shape(focused ? ACCENT_DARK : baseColor, edge, 1, 0));
        }

        void setHasUpdate(boolean hasUpdate) {
            text.setText((baseTitle + (hasUpdate ? "  • NUEVO" : "")).toUpperCase(new Locale("es", "AR")));
            text.setTextColor(hasUpdate ? ACCENT_DARK : INK);
        }
    }

    private void addMenuItem(String action, String title, String glyph, int color, Drawable appIcon) {
        final int index = menuItems.size();
        MenuItemView item = new MenuItemView(glyph, title, color, appIcon);
        item.setOnFocusChangeListener((v, focused) -> item.setSelectedLook(focused));
        item.setOnClickListener(v -> activateMenu(index));
        menuColumn.addView(item, new LinearLayout.LayoutParams(-1, dp(50)));
        menuItems.add(item);
        menuActions.add(action);
    }

    private void populateMenuItems() {
        if (menuColumn == null) return;
        menuColumn.removeAllViews();
        menuItems.clear();
        menuActions.clear();

        addMenuItem("HOME", "Inicio", "⌂", menuColors[0], null);
        addMenuItem("APPS", "Aplicaciones", "▦", menuColors[1], null);

        ResolveInfo flow = getBuiltinShortcutTarget("flow");
        ResolveInfo youtube = getBuiltinShortcutTarget("youtube");
        addMenuItem("FLOW", getBuiltinShortcutTitle("flow", "Flow TV"), "▶", menuColors[2], loadAppIcon(flow));
        addMenuItem("YOUTUBE", getBuiltinShortcutTitle("youtube", "YouTube"), "▷", menuColors[3], loadAppIcon(youtube));

        for (String component : getCustomShortcutComponents()) {
            ResolveInfo info = findResolveInfoByComponent(component);
            if (info != null) {
                addMenuItem("CUSTOM|" + component, info.loadLabel(getPackageManager()).toString(),
                        "◈", menuColors[3], loadAppIcon(info));
            }
        }

        addMenuItem("MULTIMEDIA", "Multimedia", "♫", menuColors[4], null);
        addMenuItem("FAVORITES", "Favoritos", "★", menuColors[5], null);
        addMenuItem("SETTINGS", "Ajustes", "⚙", menuColors[6], null);
        addMenuItem("UPDATE", "Actualizar", "↻", menuColors[7], null);
    }

    private int findMenuActionIndex(String action) {
        return menuActions.indexOf(action);
    }

    private void rebuildMenuItems() {
        populateMenuItems();
    }

    private interface AppSelectionListener {
        void onSelected(ResolveInfo info);
    }

    private ResolveInfo findResolveInfoByComponent(String flattened) {
        if (flattened == null || flattened.trim().isEmpty()) return null;
        ComponentName component = ComponentName.unflattenFromString(flattened);
        if (component == null) return null;
        for (ResolveInfo info : installedApps()) {
            if (component.getPackageName().equals(info.activityInfo.packageName)
                    && component.getClassName().equals(info.activityInfo.name)) return info;
        }
        return null;
    }

    private String componentFor(ResolveInfo info) {
        if (info == null || info.activityInfo == null) return "";
        return new ComponentName(info.activityInfo.packageName, info.activityInfo.name).flattenToString();
    }

    private ResolveInfo findAppByName(String search) {
        String needle = search.toLowerCase(Locale.ROOT);
        ResolveInfo fallback = null;
        for (ResolveInfo info : installedApps()) {
            String name = info.loadLabel(getPackageManager()).toString().trim().toLowerCase(Locale.ROOT);
            if (name.equals(needle)) return info;
            if ("flow".equals(needle) && "flow tv".equals(name)) return info;
            if ("flow".equals(needle) && (name.contains("protection") || name.contains("check"))) continue;
            if (fallback == null && name.contains(needle)) fallback = info;
        }
        return fallback;
    }

    private ResolveInfo getBuiltinShortcutTarget(String key) {
        String preference = "flow".equals(key) ? PREF_SHORTCUT_FLOW : PREF_SHORTCUT_YOUTUBE;
        String saved = getPrefs().getString(preference, "");
        ResolveInfo selected = findResolveInfoByComponent(saved);
        if (selected != null) return selected;
        return findAppByName("flow".equals(key) ? "flow" : "youtube");
    }

    private String getBuiltinShortcutTitle(String key, String defaultTitle) {
        String preference = "flow".equals(key) ? PREF_SHORTCUT_FLOW : PREF_SHORTCUT_YOUTUBE;
        String saved = getPrefs().getString(preference, "");
        if (saved.isEmpty()) return defaultTitle;
        ResolveInfo selected = findResolveInfoByComponent(saved);
        return selected == null ? defaultTitle : selected.loadLabel(getPackageManager()).toString();
    }

    private Drawable loadAppIcon(ResolveInfo info) {
        if (info == null) return null;
        try { return info.loadIcon(getPackageManager()); }
        catch (Exception ignored) { return null; }
    }

    private List<String> getCustomShortcutComponents() {
        List<String> result = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(getPrefs().getString(PREF_CUSTOM_SHORTCUTS, "[]"));
            for (int i = 0; i < saved.length(); i++) {
                String value = saved.optString(i, "");
                if (!value.isEmpty() && !result.contains(value)) result.add(value);
            }
        } catch (Exception ignored) {}
        return result;
    }

    private void saveCustomShortcutComponents(List<String> components) {
        JSONArray saved = new JSONArray();
        for (String component : components) saved.put(component);
        getPrefs().edit().putString(PREF_CUSTOM_SHORTCUTS, saved.toString()).apply();
    }

    private void activateMenu(int index) {
        if (index < 0 || index >= menuActions.size()) return;
        String action = menuActions.get(index);
        switch (action) {
            case "HOME": showPage("INICIO"); break;
            case "APPS": showPage("APLICACIONES"); break;
            case "FLOW": launchBuiltinShortcut("flow"); break;
            case "YOUTUBE": launchBuiltinShortcut("youtube"); break;
            case "MULTIMEDIA": showPage("MULTIMEDIA"); break;
            case "FAVORITES": showPage("FAVORITOS"); break;
            case "SETTINGS": showPage("AJUSTES"); break;
            case "UPDATE": showPage("ACTUALIZAR"); break;
            default:
                if (action.startsWith("CUSTOM|")) launchShortcutComponent(action.substring("CUSTOM|".length()));
                break;
        }
    }

    private void launchBuiltinShortcut(String key) {
        ResolveInfo info = getBuiltinShortcutTarget(key);
        if (info != null) {
            launchResolveInfo(info);
        } else {
            launchByName("flow".equals(key) ? "flow" : "youtube");
        }
    }

    private void launchShortcutComponent(String component) {
        ResolveInfo info = findResolveInfoByComponent(component);
        if (info != null) launchResolveInfo(info);
        else Toast.makeText(this, "La aplicación de este acceso ya no está instalada.", Toast.LENGTH_LONG).show();
    }

    private void launchByName(String search) {
        ResolveInfo info = findAppByName(search);
        if (info != null) {
            launchResolveInfo(info);
            return;
        }
        Toast.makeText(this, "No encontré " + search.toUpperCase(Locale.ROOT) + " entre tus aplicaciones", Toast.LENGTH_LONG).show();
        showPage("APLICACIONES");
    }

    private void showShortcutSettings(int focusIndex) {
        currentPage = "PERSONALIZAR_ACCESOS";
        contentArea.removeAllViews();
        lastContentFocus = null;

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(10), dp(8), dp(10), dp(8));
        page.setBackground(shape(PAGE_BG, BORDER, 1, 1));

        TextView title = label("PERSONALIZAR ACCESOS", 15, PAPER, true);
        title.setGravity(Gravity.CENTER);
        title.setBackground(shape(HEADER, BORDER, 1, 1));
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(34)));

        ScrollView scroll = new ScrollView(this);
        scroll.setSmoothScrollingEnabled(true);
        scroll.setVerticalScrollBarEnabled(true);
        activeScrollView = scroll;
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        List<View> rows = new ArrayList<>();

        rows.add(addShortcutSettingRow(list, "FLOW TV", getBuiltinShortcutTarget("flow"),
                () -> showBuiltinShortcutActions("flow")));
        rows.add(addShortcutSettingRow(list, "YOUTUBE", getBuiltinShortcutTarget("youtube"),
                () -> showBuiltinShortcutActions("youtube")));

        for (String component : getCustomShortcutComponents()) {
            ResolveInfo info = findResolveInfoByComponent(component);
            if (info != null) {
                String name = info.loadLabel(getPackageManager()).toString();
                rows.add(addShortcutSettingRow(list, name.toUpperCase(new Locale("es", "AR")), info,
                        () -> showCustomShortcutActions(component)));
            }
        }

        rows.add(addSettingRow(list, "AÑADIR APLICACIÓN AL MENÚ", "+", this::chooseAppToAdd));
        rows.add(addSettingRow(list, "VOLVER A AJUSTES AVANZADOS", "↩", () -> showAdvancedSettings(5)));

        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        contentArea.addView(page, new FrameLayout.LayoutParams(-1, -1));
        if (focusIndex >= 0 && focusIndex < rows.size()) focusContentView(rows.get(focusIndex));
    }

    private View addShortcutSettingRow(LinearLayout parent, String slot, ResolveInfo target, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(5), dp(8), dp(5));
        row.setFocusable(true);
        row.setBackground(shape(PAPER, BORDER, 1, 0));

        ImageView icon = new ImageView(this);
        Drawable drawable = loadAppIcon(target);
        icon.setImageDrawable(drawable != null ? drawable :
                getDrawable(android.R.drawable.sym_def_app_icon));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setPadding(dp(3), dp(3), dp(3), dp(3));
        icon.setBackground(shape(PANEL, BORDER, 1, 2));
        row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        labels.setPadding(dp(9), 0, 0, 0);
        TextView heading = label(slot, 11, INK, true);
        TextView detail = label(target == null ? "APLICACIÓN NO ENCONTRADA" :
                "ABRE: " + target.loadLabel(getPackageManager()).toString(), 10, BORDER, false);
        detail.setSingleLine(true);
        labels.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        labels.addView(detail, new LinearLayout.LayoutParams(-1, -2));
        row.addView(labels, new LinearLayout.LayoutParams(0, -1, 1));

        row.setOnFocusChangeListener((v, focused) -> {
            row.setBackground(shape(focused ? ACCENT : PAPER,
                    focused ? ACCENT_DARK : BORDER, focused ? 2 : 1, 0));
            heading.setTextColor(focused ? PAPER : INK);
            detail.setTextColor(focused ? PAPER : BORDER);
        });
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(58));
        lp.setMargins(0, dp(5), 0, dp(2));
        parent.addView(row, lp);
        return row;
    }

    private void showBuiltinShortcutActions(String key) {
        String title = "flow".equals(key) ? "FLOW TV" : "YOUTUBE";
        new AlertDialog.Builder(this)
                .setTitle("PERSONALIZAR " + title)
                .setItems(new String[]{"CAMBIAR APLICACIÓN", "RESTABLECER ORIGINAL"}, (dialog, which) -> {
                    if (which == 0) chooseAppForBuiltinShortcut(key);
                    else {
                        String preference = "flow".equals(key) ? PREF_SHORTCUT_FLOW : PREF_SHORTCUT_YOUTUBE;
                        getPrefs().edit().remove(preference).apply();
                        rebuildMenuItems();
                        showShortcutSettings("flow".equals(key) ? 0 : 1);
                    }
                })
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    private void showCustomShortcutActions(String component) {
        new AlertDialog.Builder(this)
                .setTitle("PERSONALIZAR ACCESO")
                .setItems(new String[]{"CAMBIAR APLICACIÓN", "ELIMINAR ACCESO"}, (dialog, which) -> {
                    if (which == 0) chooseAppForCustomShortcut(component);
                    else {
                        List<String> saved = getCustomShortcutComponents();
                        saved.remove(component);
                        saveCustomShortcutComponents(saved);
                        rebuildMenuItems();
                        showShortcutSettings(2);
                    }
                })
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    private void chooseAppForBuiltinShortcut(String key) {
        showInstalledAppPicker("ELEGIR APLICACIÓN", info -> {
            String preference = "flow".equals(key) ? PREF_SHORTCUT_FLOW : PREF_SHORTCUT_YOUTUBE;
            getPrefs().edit().putString(preference, componentFor(info)).apply();
            rebuildMenuItems();
            showShortcutSettings("flow".equals(key) ? 0 : 1);
        });
    }

    private void chooseAppForCustomShortcut(String oldComponent) {
        showInstalledAppPicker("CAMBIAR APLICACIÓN", info -> {
            List<String> saved = getCustomShortcutComponents();
            int index = saved.indexOf(oldComponent);
            String selected = componentFor(info);
            if (index >= 0) saved.set(index, selected);
            saveCustomShortcutComponents(saved);
            rebuildMenuItems();
            showShortcutSettings(2);
        });
    }

    private void chooseAppToAdd() {
        showInstalledAppPicker("AÑADIR APLICACIÓN", info -> {
            String selected = componentFor(info);
            List<String> saved = getCustomShortcutComponents();
            if (saved.contains(selected)
                    || selected.equals(getBuiltinComponent("flow"))
                    || selected.equals(getBuiltinComponent("youtube"))) {
                Toast.makeText(this, "Esa aplicación ya tiene un acceso en el menú.", Toast.LENGTH_SHORT).show();
                return;
            }
            saved.add(selected);
            saveCustomShortcutComponents(saved);
            rebuildMenuItems();
            showShortcutSettings(1 + saved.size());
        });
    }

    private String getBuiltinComponent(String key) {
        ResolveInfo info = getBuiltinShortcutTarget(key);
        return componentFor(info);
    }

    private void showInstalledAppPicker(String title, AppSelectionListener callback) {
        List<ResolveInfo> apps = new ArrayList<>();
        for (ResolveInfo info : installedApps()) {
            if (getPackageName().equals(info.activityInfo.packageName)
                    || getPackageName().concat(".debug").equals(info.activityInfo.packageName)) continue;
            apps.add(info);
        }
        if (apps.isEmpty()) {
            Toast.makeText(this, "No encontré aplicaciones disponibles.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i).loadLabel(getPackageManager()).toString();
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels, (dialog, which) -> callback.onSelected(apps.get(which)))
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    private void setUpdateBadge(boolean available) {
        int index = findMenuActionIndex("UPDATE");
        if (index >= 0 && index < menuItems.size()) menuItems.get(index).setHasUpdate(available);
    }

    private void showPage(String page) {
        if (!page.equals(currentPage)) lastContentFocus = null;
        currentPage = page;
        activeScrollView = null;
        contentArea.removeAllViews();
        if ("INICIO".equals(page)) {
            String userName = getPrefs().getString("user_name", "").trim();
            String greeting = userName.isEmpty() ? "BIENVENIDO" :
                    "BIENVENIDO, " + userName.toUpperCase(new Locale("es", "AR"));
            LinearLayout welcomePanel = new LinearLayout(this);
            welcomePanel.setOrientation(LinearLayout.VERTICAL);
            welcomePanel.setGravity(Gravity.CENTER);
            welcomePanel.setPadding(dp(8), dp(7), dp(8), dp(7));
            welcomePanel.setBackground(shape(0xEDEBE4D6, BORDER, 1, 1));
            TextView welcome = label(greeting, 25, INK, true);
            welcome.setGravity(Gravity.CENTER);
            welcome.setMaxLines(2);
            welcomePanel.addView(welcome, new LinearLayout.LayoutParams(-1, 0, 1));
            TextView tagline = label("TU TELEVISOR, COMO ANTES.", 18, INK, true);
            tagline.setGravity(Gravity.CENTER);
            welcomePanel.addView(tagline, new LinearLayout.LayoutParams(-1, 0, 1));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, dp(146), Gravity.BOTTOM);
            p.bottomMargin = dp(6);
            contentArea.addView(welcomePanel, p);
        } else if ("APLICACIONES".equals(page) || "MULTIMEDIA".equals(page) || "FAVORITOS".equals(page)) {
            showApps(page);
        } else if ("AJUSTES".equals(page)) {
            showSettings(-1);
        } else if ("AJUSTES_AVANZADOS".equals(page)) {
            showAdvancedSettings(0);
        } else if ("PERSONALIZAR_ACCESOS".equals(page)) {
            showShortcutSettings(0);
        } else if ("ACTUALIZAR".equals(page)) {
            showUpdateInfo();
        }
    }

    private boolean isMenuItemFocused(View focused) {
        for (MenuItemView item : menuItems) if (focused == item) return true;
        return false;
    }

    private boolean isContentFocus(View focused) {
        return focused != null && contentArea != null &&
                contentArea.getFocusables(View.FOCUS_FORWARD).contains(focused);
    }

    private View firstFocusableContent() {
        if (contentArea == null) return null;
        for (View candidate : contentArea.getFocusables(View.FOCUS_FORWARD)) {
            if (candidate.isShown() && candidate.isEnabled() && candidate.isFocusable()) return candidate;
        }
        return null;
    }

    private int menuIndexForCurrentPage() {
        if ("APLICACIONES".equals(currentPage)) return findMenuActionIndex("APPS");
        if ("MULTIMEDIA".equals(currentPage)) return findMenuActionIndex("MULTIMEDIA");
        if ("FAVORITOS".equals(currentPage)) return findMenuActionIndex("FAVORITES");
        if ("AJUSTES".equals(currentPage) || "AJUSTES_AVANZADOS".equals(currentPage)
                || "PERSONALIZAR_ACCESOS".equals(currentPage)) return findMenuActionIndex("SETTINGS");
        if ("ACTUALIZAR".equals(currentPage)) return findMenuActionIndex("UPDATE");
        return findMenuActionIndex("HOME");
    }

    private void focusContentView(View target) {
        if (target == null) return;
        contentArea.post(() -> {
            if (target.getParent() != null && target.isShown() && target.isFocusable()) {
                lastContentFocus = target;
                target.requestFocus();
            }
        });
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            View focused = getCurrentFocus();
            if (focused != null && !(focused instanceof EditText)) {
                if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT && isMenuItemFocused(focused)) {
                    View target = isContentFocus(lastContentFocus) ? lastContentFocus : firstFocusableContent();
                    if (target != null) {
                        target.requestFocus();
                        lastContentFocus = target;
                        return true;
                    }
                } else if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT && isContentFocus(focused)) {
                    lastContentFocus = focused;
                    int menuIndex = menuIndexForCurrentPage();
                    if (menuIndex >= 0 && menuIndex < menuItems.size()) {
                        menuItems.get(menuIndex).requestFocus();
                        return true;
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    /**
     * Translate mouse-wheel and touchpad scroll events into vertical scrolling
     * for the active app list. Android sends these as ACTION_SCROLL pointer events.
     */
    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        int source = event.getSource();
        boolean pointerInput =
                (source & InputDevice.SOURCE_CLASS_POINTER) == InputDevice.SOURCE_CLASS_POINTER
                || (source & InputDevice.SOURCE_CLASS_POSITION) == InputDevice.SOURCE_CLASS_POSITION;
        if (event.getAction() == MotionEvent.ACTION_SCROLL
                && pointerInput
                && activeScrollView != null
                && activeScrollView.isShown()) {
            float vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (vertical != 0f) {
                View child = activeScrollView.getChildAt(0);
                int range = child == null ? 0 : Math.max(0, child.getHeight() - activeScrollView.getHeight());
                int delta = Math.round(-vertical * dp(66));
                int target = Math.max(0, Math.min(range, activeScrollView.getScrollY() + delta));
                activeScrollView.smoothScrollTo(0, target);
                return true;
            }
        }
        return super.dispatchGenericMotionEvent(event);
    }

    private List<ResolveInfo> installedApps() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = new ArrayList<>();
        Set<String> seenPackages = new TreeSet<>();

        Intent leanback = new Intent(Intent.ACTION_MAIN);
        leanback.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> tvApps = pm.queryIntentActivities(leanback, 0);
        if (tvApps != null) {
            for (ResolveInfo info : tvApps) {
                if (info.activityInfo != null && seenPackages.add(info.activityInfo.packageName)) apps.add(info);
            }
        }

        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> phoneApps = pm.queryIntentActivities(launcher, 0);
        if (phoneApps != null) {
            for (ResolveInfo info : phoneApps) {
                if (info.activityInfo != null && seenPackages.add(info.activityInfo.packageName)) apps.add(info);
            }
        }

        Collections.sort(apps, (a, b) -> a.loadLabel(pm).toString()
                .compareToIgnoreCase(b.loadLabel(pm).toString()));
        return apps;
    }

    private void showApps(String filter) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(10), dp(8), dp(10), dp(8));
        page.setBackground(shape(PAGE_BG, BORDER, 1, 1));
        TextView title = label(filter.equals("APLICACIONES") ? "MIS APLICACIONES" :
                filter.equals("MULTIMEDIA") ? "VIDEO  •  MÚSICA  •  FOTOS" : "MIS FAVORITOS", 15, PAPER, true);
        title.setGravity(Gravity.CENTER);
        title.setBackground(shape(HEADER, BORDER, 1, 1));
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(34)));
        ScrollView scroll = new ScrollView(this);
        scroll.setSmoothScrollingEnabled(true);
        scroll.setVerticalScrollBarEnabled(true);
        activeScrollView = scroll;
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        List<ResolveInfo> shown = new ArrayList<>();
        Set<String> favorites = getPrefs().getStringSet("favorites", new TreeSet<>());
        for (ResolveInfo app : installedApps()) {
            String pkg = app.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || pkg.equals(getPackageName().replace(".debug", ""))) continue;
            String name = app.loadLabel(getPackageManager()).toString();
            String low = name.toLowerCase(Locale.ROOT);
            if (filter.equals("FAVORITOS")) {
                if (favorites.contains(pkg)) shown.add(app);
            } else if (filter.equals("MULTIMEDIA")) {
                if (low.contains("video") || low.contains("music") || low.contains("photo") ||
                    low.contains("media") || low.contains("gallery") || low.contains("player") ||
                    low.contains("netflix") || low.contains("youtube") || low.contains("plex")) shown.add(app);
            } else shown.add(app);
        }
        if (shown.isEmpty()) {
            TextView empty = label(filter.equals("FAVORITOS") ? "Mantené OK sobre una aplicación\npara agregarla a Favoritos." :
                    "No se encontraron aplicaciones en esta sección.", 13, INK, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(8), dp(18), dp(8), dp(18));
            list.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        } else {
            LinearLayout row = null;
            for (int i = 0; i < shown.size(); i++) {
                if (i % 2 == 0) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    list.addView(row, new LinearLayout.LayoutParams(-1, dp(66)));
                }
                addAppCard(row, shown.get(i));
            }
        }
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        contentArea.addView(page, new FrameLayout.LayoutParams(-1, -1));
    }

    private void addAppCard(LinearLayout row, ResolveInfo info) {
        PackageManager pm = getPackageManager();
        String pkg = info.activityInfo.packageName;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(6), dp(4), dp(4), dp(4));
        card.setFocusable(true);
        card.setBackground(shape(PAPER, BORDER, 1, 0));
        ImageView icon = new ImageView(this);
        try { icon.setImageDrawable(info.loadIcon(pm)); } catch (Exception ignored) {}
        card.addView(icon, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView name = label(info.loadLabel(pm).toString(), 10, INK, true);
        name.setPadding(dp(5), 0, dp(2), 0);
        card.addView(name, new LinearLayout.LayoutParams(0, -1, 1));
        card.setOnFocusChangeListener((v, focused) -> {
            card.setBackground(shape(focused ? ACCENT : PAPER,
                    focused ? ACCENT_DARK : BORDER, focused ? 2 : 1, 0));
            name.setTextColor(focused ? PAPER : INK);
        });
        card.setOnClickListener(v -> launchResolveInfo(info));
        card.setOnLongClickListener(v -> {
            Set<String> favs = new TreeSet<>(getPrefs().getStringSet("favorites", new TreeSet<>()));
            if (favs.contains(pkg)) {
                favs.remove(pkg);
                Toast.makeText(this, "Quitada de favoritos", Toast.LENGTH_SHORT).show();
            } else {
                favs.add(pkg);
                Toast.makeText(this, "Agregada a favoritos", Toast.LENGTH_SHORT).show();
            }
            getPrefs().edit().putStringSet("favorites", favs).apply();
            if ("FAVORITOS".equals(currentPage)) showApps("FAVORITOS");
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(card, lp);
    }

    private void launchResolveInfo(ResolveInfo info) {
        try {
            Intent launch = new Intent(Intent.ACTION_MAIN);
            launch.setComponent(new ComponentName(info.activityInfo.packageName, info.activityInfo.name));
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } catch (Exception e) {
            Intent fallback = getPackageManager().getLaunchIntentForPackage(info.activityInfo.packageName);
            if (fallback != null) startActivity(fallback);
            else Toast.makeText(this, "No se pudo abrir esta aplicación", Toast.LENGTH_SHORT).show();
        }
    }

    private void showSettings(int focusIndex) {
        currentPage = "AJUSTES";
        activeScrollView = null;
        contentArea.removeAllViews();
        lastContentFocus = null;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(10), dp(8), dp(10), dp(8));
        page.setBackground(shape(PAGE_BG, BORDER, 1, 1));

        TextView title = label("AJUSTES DEL TELEVISOR", 15, PAPER, true);
        title.setGravity(Gravity.CENTER);
        title.setBackground(shape(HEADER, BORDER, 1, 1));
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(34)));

        View[] rows = new View[4];
        rows[0] = addSettingRow(page,
                isDefaultHomeApp() ? "PHILIPS RETRO: INICIO PREDETERMINADO" : "USAR PHILIPS RETRO COMO INICIO (HOME)",
                "⌂", this::requestHomeLauncher);
        rows[1] = addSettingRow(page, "ABRIR AJUSTES DE ANDROID", "⚙", () -> {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (Exception e) { Toast.makeText(this, "Ajustes no disponibles", Toast.LENGTH_SHORT).show(); }
        });
        rows[2] = addSettingRow(page, "AJUSTES AVANZADOS", "▤", () -> showAdvancedSettings(0));
        rows[3] = addSettingRow(page, "ACERCA DE PHILIPS RETRO OS  " + BuildConfig.VERSION_NAME, "ⓘ", () ->
                new AlertDialog.Builder(this).setTitle("PHILIPS RETRO OS")
                        .setMessage("Versión " + BuildConfig.VERSION_NAME + "\nDiseñado para pantallas CRT 4:3.\n\nProyecto comunitario independiente; no es un producto oficial de Philips.")
                        .setPositiveButton("ACEPTAR", null).show());
        contentArea.addView(page, new FrameLayout.LayoutParams(-1, -1));
        if (focusIndex >= 0 && focusIndex < rows.length) focusContentView(rows[focusIndex]);
    }

    private int getUpdateIntervalSeconds() {
        int saved = getPrefs().getInt("update_interval_seconds", DEFAULT_UPDATE_INTERVAL_SECONDS);
        for (int option : UPDATE_INTERVAL_OPTIONS_SECONDS) if (option == saved) return saved;
        return DEFAULT_UPDATE_INTERVAL_SECONDS;
    }

    private long getUpdateIntervalMs() {
        return getUpdateIntervalSeconds() * 1000L;
    }

    private long getUpdateRetryDelayMs() {
        long retryUntil = getPrefs().getLong("update_retry_until", 0L);
        return Math.max(0L, retryUntil - System.currentTimeMillis());
    }

    private void recordUpdateFailure(String message) {
        long previous = getPrefs().getLong("update_retry_delay_ms", 0L);
        long delay;
        if (message.contains("HTTP 403") || message.contains("HTTP 429")) {
            delay = 60_000L;
        } else {
            delay = previous <= 0L ? 15_000L : Math.min(previous * 2L, 300_000L);
        }
        long now = System.currentTimeMillis();
        getPrefs().edit().putLong("update_retry_delay_ms", delay)
                .putLong("update_retry_until", now + delay).apply();
    }

    private void clearUpdateRetry() {
        getPrefs().edit().remove("update_retry_delay_ms").remove("update_retry_until").apply();
    }

    private void loadCachedUpdateManifest() {
        SharedPreferences prefs = getPrefs();
        availableVersion = prefs.getString("available_version", null);
        availableApkUrl = prefs.getString("available_apk_url", null);
        releaseNotes = prefs.getString("available_release_notes", "");
        setUpdateBadge(isNewerVersion(availableVersion, BuildConfig.VERSION_NAME));
    }

    private boolean automaticUpdatesEnabled() {
        return getPrefs().getBoolean("auto_updates_enabled", true);
    }

    private void toggleAutomaticUpdates() {
        boolean enabled = !automaticUpdatesEnabled();
        getPrefs().edit().putBoolean("auto_updates_enabled", enabled).apply();
        handler.removeCallbacks(updateCheckTick);
        if (enabled) {
            checkForUpdates(false);
            handler.postDelayed(updateCheckTick, getUpdateIntervalMs());
        }
        showAdvancedSettings(1);
    }

    private void cycleUpdateInterval() {
        int current = getUpdateIntervalSeconds();
        int next = DEFAULT_UPDATE_INTERVAL_SECONDS;
        for (int i = 0; i < UPDATE_INTERVAL_OPTIONS_SECONDS.length; i++) {
            if (UPDATE_INTERVAL_OPTIONS_SECONDS[i] == current) {
                next = UPDATE_INTERVAL_OPTIONS_SECONDS[(i + 1) % UPDATE_INTERVAL_OPTIONS_SECONDS.length];
                break;
            }
        }
        getPrefs().edit().putInt("update_interval_seconds", next).apply();
        handler.removeCallbacks(updateCheckTick);
        if (automaticUpdatesEnabled()) handler.postDelayed(updateCheckTick, getUpdateIntervalMs());
        Toast.makeText(this, "Búsqueda automática cada " + next + " segundos", Toast.LENGTH_SHORT).show();
        showAdvancedSettings(2);
    }

    private void showAdvancedSettings(int focusIndex) {
        currentPage = "AJUSTES_AVANZADOS";
        activeScrollView = null;
        contentArea.removeAllViews();
        lastContentFocus = null;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(10), dp(8), dp(10), dp(8));
        page.setBackground(shape(PAGE_BG, BORDER, 1, 1));

        TextView title = label("AJUSTES AVANZADOS", 15, PAPER, true);
        title.setGravity(Gravity.CENTER);
        title.setBackground(shape(HEADER, BORDER, 1, 1));
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(34)));

        ScrollView scroll = new ScrollView(this);
        scroll.setSmoothScrollingEnabled(true);
        scroll.setVerticalScrollBarEnabled(true);
        activeScrollView = scroll;
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        String userName = getPrefs().getString("user_name", "").trim();
        String userLabel = userName.isEmpty() ? "NO CONFIGURADO" : userName.toUpperCase(new Locale("es", "AR"));
        View[] rows = new View[7];
        rows[0] = addSettingRow(list, "NOMBRE DE USUARIO: " + userLabel, "ID", this::editUserName);
        rows[1] = addSettingRow(list, "ACTUALIZACIONES AUTOMÁTICAS: " +
                (automaticUpdatesEnabled() ? "ACTIVADAS" : "DESACTIVADAS"), "↻", this::toggleAutomaticUpdates);
        rows[2] = addSettingRow(list, "FRECUENCIA: CADA " + getUpdateIntervalSeconds() + " SEGUNDOS", "2", this::cycleUpdateInterval);

        rows[3] = addSettingRow(list, "EFECTO CRT: " + (getPrefs().getBoolean("crt", false) ? "ACTIVADO" : "DESACTIVADO"),
                "▤", () -> {
                    boolean next = !getPrefs().getBoolean("crt", false);
                    getPrefs().edit().putBoolean("crt", next).apply();
                    Toast.makeText(this, "Efecto CRT " + (next ? "activado" : "desactivado"), Toast.LENGTH_SHORT).show();
                    showAdvancedSettings(3);
                });
        rows[4] = addSettingRow(list, "SONIDOS RETRO: " + (getPrefs().getBoolean("sounds", true) ? "ACTIVADOS" : "DESACTIVADOS"),
                "♫", () -> {
                    boolean next = !getPrefs().getBoolean("sounds", true);
                    getPrefs().edit().putBoolean("sounds", next).apply();
                    showAdvancedSettings(4);
                });
        rows[5] = addSettingRow(list, "PERSONALIZAR ACCESOS", "▦", () -> showShortcutSettings(0));
        rows[6] = addSettingRow(list, "VOLVER A AJUSTES", "↩", () -> showSettings(2));

        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        contentArea.addView(page, new FrameLayout.LayoutParams(-1, -1));
        if (focusIndex >= 0 && focusIndex < rows.length) focusContentView(rows[focusIndex]);
    }

    private void editUserName() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextSize(18);
        input.setTextColor(INK);
        input.setHintTextColor(BORDER);
        input.setHint("Escribí tu nombre");
        input.setText(getPrefs().getString("user_name", ""));
        input.setSelection(input.length());
        input.setPadding(dp(10), dp(8), dp(10), dp(8));

        new AlertDialog.Builder(this)
                .setTitle("NOMBRE DE USUARIO")
                .setMessage("Este nombre aparecerá en la pantalla de inicio.")
                .setView(input)
                .setPositiveButton("GUARDAR", (dialog, which) -> {
                    String value = input.getText().toString().trim().replaceAll("\\s+", " ");
                    if (value.length() > 24) value = value.substring(0, 24).trim();
                    getPrefs().edit().putString("user_name", value).apply();
                    Toast.makeText(this, value.isEmpty() ? "Nombre eliminado" : "Nombre guardado", Toast.LENGTH_SHORT).show();
                    showAdvancedSettings(0);
                })
                .setNeutralButton("BORRAR NOMBRE", (dialog, which) -> {
                    getPrefs().edit().remove("user_name").apply();
                    Toast.makeText(this, "Nombre eliminado", Toast.LENGTH_SHORT).show();
                    showAdvancedSettings(0);
                })
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    private boolean isDefaultHomeApp() {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager roleManager = (RoleManager) getSystemService(ROLE_SERVICE);
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME))
                return roleManager.isRoleHeld(RoleManager.ROLE_HOME);
        }
        // Older TV firmware may not expose RoleManager; verify the resolved HOME target instead.
        return getPackageName().equals(getDefaultHomePackage());
    }

    private String getDefaultHomePackage() {
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.addCategory(Intent.CATEGORY_DEFAULT);
        ResolveInfo resolved = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return resolved == null || resolved.activityInfo == null ? "" : resolved.activityInfo.packageName;
    }

    private String getApplicationLabelForPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) return "No identificado";
        try {
            ApplicationInfo info = getPackageManager().getApplicationInfo(packageName, 0);
            return getPackageManager().getApplicationLabel(info).toString();
        } catch (Exception e) {
            return packageName;
        }
    }

    private List<ApplicationInfo> findFlowApplications() {
        PackageManager pm = getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 24 ? PackageManager.MATCH_DISABLED_COMPONENTS : 0;
        List<ApplicationInfo> installed = pm.getInstalledApplications(flags);
        List<ApplicationInfo> matches = new ArrayList<>();
        for (ApplicationInfo app : installed) {
            if (getPackageName().equals(app.packageName)) continue;
            String label;
            try { label = pm.getApplicationLabel(app).toString(); }
            catch (Exception e) { label = ""; }
            String searchable = (label + " " + app.packageName).toLowerCase(Locale.ROOT);
            if (searchable.contains("flow")) matches.add(app);
        }
        Collections.sort(matches, (a, b) -> pm.getApplicationLabel(a).toString()
                .compareToIgnoreCase(pm.getApplicationLabel(b).toString()));
        return matches;
    }

    private void openHomeSettings() {
        Intent homeSettings = new Intent("android.settings.HOME_SETTINGS");
        try {
            homeVerificationPending = true;
            if (homeSettings.resolveActivity(getPackageManager()) != null) {
                startActivity(homeSettings);
            } else {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        } catch (Exception e) {
            homeVerificationPending = false;
            Toast.makeText(this, "No se pudieron abrir los ajustes de inicio.", Toast.LENGTH_LONG).show();
        }
    }

    private void openApplicationDetails(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            Toast.makeText(this, "No se pudo identificar el paquete de la aplicación.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + packageName));
            homeVerificationPending = true;
            startActivity(details);
        } catch (Exception e) {
            homeVerificationPending = false;
            Toast.makeText(this, "Android no permitió abrir la información de esa aplicación.", Toast.LENGTH_LONG).show();
        }
    }

    private void showFlowAppSettings() {
        List<ApplicationInfo> matches = findFlowApplications();
        PackageManager pm = getPackageManager();
        if (matches.size() == 1) {
            openApplicationDetails(matches.get(0).packageName);
            return;
        }
        if (matches.size() > 1) {
            String[] labels = new String[matches.size()];
            for (int i = 0; i < matches.size(); i++) {
                ApplicationInfo app = matches.get(i);
                labels[i] = pm.getApplicationLabel(app).toString() + "  (" + app.packageName + ")";
            }
            new AlertDialog.Builder(this)
                    .setTitle("APLICACIONES FLOW ENCONTRADAS")
                    .setItems(labels, (dialog, which) -> openApplicationDetails(matches.get(which).packageName))
                    .setNegativeButton("CANCELAR", null)
                    .show();
            return;
        }

        String currentHome = getDefaultHomePackage();
        if (!currentHome.isEmpty() && !getPackageName().equals(currentHome)) {
            String label = getApplicationLabelForPackage(currentHome);
            new AlertDialog.Builder(this)
                    .setTitle("NO SE ENCONTRÓ FLOW POR NOMBRE")
                    .setMessage("No apareció ninguna aplicación cuyo nombre o paquete contenga FLOW.\n\nEl launcher que Android reconoce actualmente es:\n"
                            + label + "\n" + currentHome
                            + "\n\n¿Querés abrir la información de esa aplicación para revisar sus opciones?")
                    .setPositiveButton("ABRIR INFORMACIÓN", (dialog, which) -> openApplicationDetails(currentHome))
                    .setNegativeButton("CERRAR", null)
                    .show();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("FLOW NO ENCONTRADO")
                    .setMessage("No se encontró una aplicación instalada cuyo nombre o paquete contenga FLOW. Puede que el fabricante use otro nombre interno. Revisá el launcher predeterminado en el diagnóstico.")
                    .setPositiveButton("ACEPTAR", null)
                    .show();
        }
    }

    private void showHomeDiagnostics() {
        String homePackage = getDefaultHomePackage();
        String homeLabel = getApplicationLabelForPackage(homePackage);
        boolean ours = isDefaultHomeApp();
        List<ApplicationInfo> flowApps = findFlowApplications();
        StringBuilder report = new StringBuilder();
        report.append("INICIO PREDETERMINADO DE ANDROID\n")
                .append(homeLabel).append("\n")
                .append(homePackage.isEmpty() ? "(paquete no identificado)" : homePackage)
                .append("\n\nPHILIPS RETRO ES EL INICIO: ")
                .append(ours ? "SÍ" : "NO")
                .append("\n\nAPLICACIONES RELACIONADAS CON FLOW: ")
                .append(flowApps.size());
        for (int i = 0; i < Math.min(flowApps.size(), 4); i++) {
            ApplicationInfo app = flowApps.get(i);
            boolean systemApp = (app.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            report.append("\n• ").append(getPackageManager().getApplicationLabel(app))
                    .append("\n  ").append(app.packageName)
                    .append(systemApp ? "  [SISTEMA]" : "  [USUARIO]")
                    .append(app.enabled ? "  [ACTIVA]" : "  [DESHABILITADA]");
        }
        report.append("\n\nSi Android ya reconoce PHILIPS RETRO pero el botón físico HOME sigue abriendo Flow, puede ser una orden interceptada por el firmware del TV Stick. Una app normal no puede capturar ni anular la tecla HOME protegida.")
                .append("\n\nDesde la información de Flow, deshabilitala solamente si Android muestra expresamente esa opción. Si no aparece, el fabricante la protege. Forzar detención no equivale a deshabilitar.");
        String[] actions = {
                ours ? "REVISAR INICIO PREDETERMINADO" : "SOLICITAR PHILIPS COMO INICIO",
                "ABRIR INFORMACIÓN DE FLOW",
                "ABRIR AJUSTES DE INICIO",
                "PROBAR ORDEN HOME DE ANDROID"
        };
        new AlertDialog.Builder(this)
                .setTitle("DIAGNÓSTICO Y REPARACIÓN HOME")
                .setMessage(report.toString())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        if (isDefaultHomeApp()) openHomeSettings();
                        else requestHomeLauncher();
                    } else if (which == 1) {
                        showFlowAppSettings();
                    } else if (which == 2) {
                        openHomeSettings();
                    } else {
                        testAndroidHomeIntent();
                    }
                })
                .setNegativeButton("CERRAR", null)
                .show();
    }

    private void showHomeVerificationResult() {
        String packageName = getDefaultHomePackage();
        String label = getApplicationLabelForPackage(packageName);
        boolean ours = isDefaultHomeApp();
        String message = ours
                ? "Android confirma que PHILIPS RETRO OS es el inicio predeterminado.\n\nAhora probá el botón HOME físico del mando. Si abre Flow de todas formas, el firmware probablemente intercepta esa tecla antes de enviarla a Android."
                : "Android todavía no confirma PHILIPS RETRO OS como inicio.\n\nInicio detectado: " + label + "\n" + packageName
                    + "\n\nVolvé a solicitar PHILIPS RETRO OS o revisá si Flow puede deshabilitarse desde su información de aplicación.";
        new AlertDialog.Builder(this)
                .setTitle(ours ? "PHILIPS RETRO ESTÁ SELECCIONADO" : "EL CAMBIO NO SE APLICÓ")
                .setMessage(message)
                .setPositiveButton("ABRIR DIAGNÓSTICO", (dialog, which) -> showHomeDiagnostics())
                .setNegativeButton("CERRAR", null)
                .show();
    }

    private void testAndroidHomeIntent() {
        String target = getDefaultHomePackage();
        String label = getApplicationLabelForPackage(target);
        Toast.makeText(this,
                "Android reconoce como inicio: " + label + " (" + target + ")",
                Toast.LENGTH_LONG).show();
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.addCategory(Intent.CATEGORY_DEFAULT);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(home); }
        catch (Exception e) {
            Toast.makeText(this, "No se pudo probar el inicio de Android.", Toast.LENGTH_LONG).show();
        }
    }

    private void requestHomeLauncher() {
        try {
            if (isDefaultHomeApp()) {
                showHomeDiagnostics();
                return;
            }
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager roleManager = (RoleManager) getSystemService(ROLE_SERVICE);
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME), HOME_ROLE_REQUEST);
                    return;
                }
            }
            openHomeSettings();
            Toast.makeText(this, "Elegí PHILIPS RETRO OS como aplicación de inicio.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Flow puede bloquear el cambio de launcher. Revisá Aplicaciones predeterminadas en Ajustes.", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == HOME_ROLE_REQUEST) {
            if (isDefaultHomeApp()) {
                Toast.makeText(this, "PHILIPS RETRO OS quedó como inicio predeterminado.", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "No se cambió el launcher predeterminado.", Toast.LENGTH_LONG).show();
                handler.postDelayed(this::showHomeDiagnostics, 350L);
            }
            if ("AJUSTES".equals(currentPage)) showSettings(0);
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_HOME)) {
            showPage("INICIO");
            if (!menuItems.isEmpty()) menuItems.get(0).requestFocus();
        }
    }

    private void showUpdateInfo() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(12), dp(10), dp(12), dp(10));
        page.setBackground(shape(0xDDE8F0E5, 0xFF39727A, 2, 2));

        TextView title = label("ACTUALIZACIONES", 17, PAPER, true);
        title.setGravity(Gravity.CENTER);
        title.setBackground(shape(0xFFB9DCD4, 0xFF628D87, 1, 1));
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(36)));

        TextView current = label("VERSIÓN INSTALADA: " + BuildConfig.VERSION_NAME, 11, INK, true);
        current.setGravity(Gravity.CENTER);
        page.addView(current, new LinearLayout.LayoutParams(-1, dp(32)));

        updateStatusView = label(updateMessage, 12, INK, false);
        updateStatusView.setGravity(Gravity.CENTER);
        updateStatusView.setPadding(dp(8), dp(8), dp(8), dp(8));
        page.addView(updateStatusView, new LinearLayout.LayoutParams(-1, 0, 1));

        addSettingRow(page, checkingUpdate ? "BUSCANDO…" : "BUSCAR ACTUALIZACIONES", "↻",
                () -> checkForUpdates(true));

        if (availableApkUrl != null && isNewerVersion(availableVersion, BuildConfig.VERSION_NAME)) {
            addSettingRow(page, downloadingUpdate ? "DESCARGANDO…" : "INSTALAR " + availableVersion, "⬇",
                    this::downloadAndInstallUpdate);
        }
        contentArea.addView(page, new FrameLayout.LayoutParams(-1, -1));
    }

    private void checkForUpdates(boolean userInitiated) {
        if (checkingUpdate) return;
        // Preview builds use a different applicationId and temporary CI signature.
        // Keep OTA disabled until the first permanently signed stable installation.
        if (getPackageName().endsWith(".debug")) {
            updateMessage = "ESTA ES UNA VERSIÓN DE PRUEBA.\n\nPara activar las actualizaciones automáticas primero instalaremos la versión estable firmada. Después, las nuevas versiones aparecerán aquí y podrás instalarlas desde este menú.";
            if ("ACTUALIZAR".equals(currentPage)) showUpdateInfo();
            return;
        }
        checkingUpdate = true;
        if (userInitiated) {
            updateMessage = "Conectando con el servidor de actualizaciones…";
            if ("ACTUALIZAR".equals(currentPage)) showUpdateInfo();
        }
        io.execute(() -> {
            HttpURLConnection connection = null;
            try {
                // Read a tiny public JSON file instead of GitHub's REST API.
                // This avoids the unauthenticated API rate limit that can return HTTP 403.
                URL url = new URL(UPDATE_MANIFEST_URL);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(12000);
                connection.setUseCaches(false);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("Cache-Control", "no-cache");
                connection.setRequestProperty("User-Agent", "PHILIPS-RETRO-OS");
                String savedEtag = getPrefs().getString("update_manifest_etag", "");
                String savedLastModified = getPrefs().getString("update_manifest_last_modified", "");
                if (!savedEtag.isEmpty()) connection.setRequestProperty("If-None-Match", savedEtag);
                if (!savedLastModified.isEmpty()) connection.setRequestProperty("If-Modified-Since", savedLastModified);
                int code = connection.getResponseCode();
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    getPrefs().edit().putLong("last_update_check", System.currentTimeMillis()).apply();
                    clearUpdateRetry();
                    runOnUiThread(() -> {
                        checkingUpdate = false;
                        boolean newer = isNewerVersion(availableVersion, BuildConfig.VERSION_NAME);
                        setUpdateBadge(newer);
                        if (newer) showMandatoryUpdateDialog();
                        if (userInitiated) Toast.makeText(this,
                                newer ? "Hay una actualización disponible." : "No hay actualizaciones nuevas.",
                                Toast.LENGTH_LONG).show();
                    });
                    return;
                }
                if (code == 404) {
                    getPrefs().edit().putLong("last_update_check", System.currentTimeMillis())
                            .remove("available_version").remove("available_apk_url").remove("available_release_notes")
                            .remove("update_manifest_etag").remove("update_manifest_last_modified").apply();
                    clearUpdateRetry();
                    runOnUiThread(() -> {
                        checkingUpdate = false;
                        availableVersion = null;
                        availableApkUrl = null;
                        setUpdateBadge(false);
                        updateMessage = "Todavía no hay una versión estable publicada.\n\nCuando publiquemos una versión, aparecerá aquí para instalarla.";
                        if ("ACTUALIZAR".equals(currentPage)) showUpdateInfo();
                    });
                    return;
                }
                if (code < 200 || code >= 300) {
                    String detail = "";
                    InputStream errorStream = connection.getErrorStream();
                    if (errorStream != null) {
                        StringBuilder errorText = new StringBuilder();
                        try (InputStream in = errorStream) {
                            byte[] buffer = new byte[1024];
                            int count;
                            while ((count = in.read(buffer)) != -1) errorText.append(new String(buffer, 0, count, "UTF-8"));
                        }
                        detail = errorText.toString().trim();
                        if (detail.length() > 160) detail = detail.substring(0, 160) + "…";
                    }
                    throw new Exception("Servidor de actualizaciones respondió HTTP " + code +
                            (detail.isEmpty() ? "" : ": " + detail));
                }
                StringBuilder jsonText = new StringBuilder();
                try (InputStream in = connection.getInputStream()) {
                    byte[] buffer = new byte[4096];
                    int count;
                    while ((count = in.read(buffer)) != -1) jsonText.append(new String(buffer, 0, count, "UTF-8"));
                }
                JSONObject manifest = new JSONObject(jsonText.toString());
                String tag = manifest.optString("version", "").trim();
                String notes = manifest.optString("release_notes", "");
                String apkUrl = manifest.optString("apk_url", null);
                if (tag.isEmpty()) throw new Exception("El manifiesto no contiene el número de versión.");
                if (apkUrl == null || !apkUrl.startsWith("https://github.com/bot-seguridad/philips-retro-os/releases/download/"))
                    throw new Exception("El manifiesto no contiene un enlace APK válido.");
                final String finalTag = tag.replaceFirst("^[vV]", "");
                final String finalUrl = apkUrl;
                final String finalNotes = notes;
                SharedPreferences.Editor manifestCache = getPrefs().edit()
                        .putLong("last_update_check", System.currentTimeMillis())
                        .putString("available_version", finalTag)
                        .putString("available_apk_url", finalUrl)
                        .putString("available_release_notes", finalNotes);
                String responseEtag = connection.getHeaderField("ETag");
                String responseLastModified = connection.getHeaderField("Last-Modified");
                if (responseEtag != null && !responseEtag.isEmpty()) manifestCache.putString("update_manifest_etag", responseEtag);
                if (responseLastModified != null && !responseLastModified.isEmpty()) manifestCache.putString("update_manifest_last_modified", responseLastModified);
                manifestCache.apply();
                clearUpdateRetry();
                runOnUiThread(() -> {
                    checkingUpdate = false;
                    availableVersion = finalTag;
                    availableApkUrl = finalUrl;
                    releaseNotes = finalNotes;
                    boolean newer = isNewerVersion(finalTag, BuildConfig.VERSION_NAME);
                    setUpdateBadge(newer);
                    if (newer) updateMessage = "¡HAY UNA NUEVA VERSIÓN!\n\nPHILIPS RETRO OS " + finalTag +
                            "\n\n" + (finalNotes.isEmpty() ? "Mejoras y novedades disponibles." : trimNotes(finalNotes)) +
                            "\n\nSeleccioná INSTALAR para descargarla.";
                    else updateMessage = "Tu PHILIPS RETRO OS está actualizado.\n\nÚltima versión estable: " + finalTag;
                    if ("ACTUALIZAR".equals(currentPage)) showUpdateInfo();
                    if (newer) showMandatoryUpdateDialog();
                    if (userInitiated) Toast.makeText(this, newer ? "Hay una actualización disponible." : "No hay actualizaciones nuevas.", Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                final String message = e.getMessage() == null ? "Error de conexión" : e.getMessage();
                // Avoid retrying on every Activity resume after a temporary server error.
                getPrefs().edit().putLong("last_update_check", System.currentTimeMillis()).apply();
                recordUpdateFailure(message);
                runOnUiThread(() -> {
                    checkingUpdate = false;
                    updateMessage = "No se pudo comprobar la actualización.\n\n" + message +
                            "\n\nEsto no significa que no haya una versión nueva.";
                    if ("ACTUALIZAR".equals(currentPage)) showUpdateInfo();
                    if (userInitiated) Toast.makeText(this, "No se pudo conectar con el servidor de actualizaciones.", Toast.LENGTH_LONG).show();
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private void showMandatoryUpdateDialog() {
        if (isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed())) return;
        if (availableApkUrl == null || !isNewerVersion(availableVersion, BuildConfig.VERSION_NAME)) return;
        if (downloadingUpdate) return;
        if (mandatoryUpdateDialog != null && mandatoryUpdateDialog.isShowing()) return;

        String notes = releaseNotes == null || releaseNotes.trim().isEmpty()
                ? "Mejoras y correcciones del sistema." : trimNotes(releaseNotes);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("ACTUALIZACIÓN DISPONIBLE")
                .setMessage("PHILIPS RETRO OS " + availableVersion + "\n\n" + notes +
                        "\n\nDebés instalar esta versión para continuar.")
                .setPositiveButton("INSTALAR AHORA", (d, which) -> downloadAndInstallUpdate())
                .create();
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> mandatoryUpdateDialog = null);
        mandatoryUpdateDialog = dialog;
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(shape(PAPER, BORDER, 2, 1));
            int titleId = getResources().getIdentifier("alertTitle", "id", "android");
            TextView title = titleId == 0 ? null : dialog.findViewById(titleId);
            if (title != null) {
                title.setTextColor(INK);
                title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            }
            TextView message = dialog.findViewById(android.R.id.message);
            if (message != null) {
                message.setTextColor(INK);
                message.setTypeface(Typeface.MONOSPACE);
            }
            android.widget.Button install = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (install != null) {
                install.setTextColor(ACCENT_DARK);
                install.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            }
        }
    }

    private String trimNotes(String notes) {
        String clean = notes.replaceAll("(?m)^#+\\s*", "").trim();
        return clean.length() > 240 ? clean.substring(0, 237) + "…" : clean;
    }

    private boolean isNewerVersion(String remote, String local) {
        if (remote == null || remote.trim().isEmpty()) return false;
        int[] a = versionParts(remote);
        int[] b = versionParts(local);
        for (int i = 0; i < 3; i++) {
            if (a[i] > b[i]) return true;
            if (a[i] < b[i]) return false;
        }
        return false;
    }

    private int[] versionParts(String value) {
        int[] result = {0, 0, 0};
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d+)").matcher(value);
        int i = 0;
        while (matcher.find() && i < 3) result[i++] = Integer.parseInt(matcher.group(1));
        return result;
    }

    private void downloadAndInstallUpdate() {
        if (availableApkUrl == null || downloadingUpdate) return;
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle("Permitir instalación")
                    .setMessage("Android necesita permiso para que PHILIPS RETRO OS instale sus actualizaciones. En la siguiente pantalla habilitá «Permitir desde esta fuente» y volvé aquí.")
                    .setPositiveButton("ABRIR AJUSTES", (d, w) -> {
                        Intent permission = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(permission);
                    })
                    .setNegativeButton("CANCELAR", null).show();
            return;
        }
        downloadingUpdate = true;
        updateMessage = "Descargando PHILIPS RETRO OS " + availableVersion + "…";
        if ("ACTUALIZAR".equals(currentPage)) showUpdateInfo();
        final String url = availableApkUrl;
        io.execute(() -> {
            HttpURLConnection connection = null;
            File apk = null;
            try {
                connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("User-Agent", "PHILIPS-RETRO-OS");
                connection.setInstanceFollowRedirects(true);
                if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300)
                    throw new Exception("No se pudo descargar el APK.");
                File directory = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (directory == null) directory = getFilesDir();
                apk = new File(directory, "philips-retro-update.apk");
                try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.getFD().sync();
                }
                PackageInfo archive = getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
                if (archive == null || !getPackageName().equals(archive.packageName))
                    throw new Exception("El APK no corresponde a esta variante de PHILIPS RETRO OS. Instalá la versión estable inicial desde Releases.");
                final File readyApk = apk;
                runOnUiThread(() -> {
                    downloadingUpdate = false;
                    updateMessage = "Descarga completa. Android abrirá el instalador para confirmar la actualización.";
                    if ("ACTUALIZAR".equals(currentPage)) showUpdateInfo();
                    installApk(readyApk);
                });
            } catch (Exception e) {
                if (apk != null) apk.delete();
                final String message = e.getMessage() == null ? "Error al descargar" : e.getMessage();
                runOnUiThread(() -> {
                    downloadingUpdate = false;
                    updateMessage = "No se pudo descargar o validar el APK.\n" + message;
                    if ("ACTUALIZAR".equals(currentPage)) showUpdateInfo();
                    Toast.makeText(this, "Falló la descarga. Se puede volver a intentar.", Toast.LENGTH_LONG).show();
                    if (availableApkUrl != null && isNewerVersion(availableVersion, BuildConfig.VERSION_NAME)) {
                        handler.postDelayed(this::showMandatoryUpdateDialog, 900L);
                    }
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private void installApk(File apk) {
        try {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            int sessionId = installer.createSession(params);

            // Android requires every stream written to the session to be closed
            // before commit(). Otherwise commit() fails with "Files still open".
            try (PackageInstaller.Session session = installer.openSession(sessionId)) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("philips-retro-update", 0, apk.length())) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    session.fsync(out);
                }

                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
                PendingIntent status = PendingIntent.getBroadcast(this, sessionId,
                        new Intent(this, InstallStatusReceiver.class), flags);
                // The APK output stream is now closed; it is safe to commit.
                session.commit(status.getIntentSender());
            }
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo iniciar el instalador: " + e.getMessage(), Toast.LENGTH_LONG).show();
            if (availableApkUrl != null && isNewerVersion(availableVersion, BuildConfig.VERSION_NAME)) {
                handler.postDelayed(this::showMandatoryUpdateDialog, 900L);
            }
        }
    }

    private SharedPreferences getPrefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private View addSettingRow(LinearLayout parent, String title, String glyph, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(5), dp(8), dp(5));
        row.setFocusable(true);
        row.setBackground(shape(PAPER, BORDER, 1, 0));
        TextView icon = label(glyph, 20, INK, true);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(38), -1));
        TextView text = label(title, 11, INK, true);
        row.addView(text, new LinearLayout.LayoutParams(0, -1, 1));
        row.setOnFocusChangeListener((v, f) -> {
            row.setBackground(shape(f ? ACCENT : PAPER,
                    f ? ACCENT_DARK : BORDER, f ? 2 : 1, 0));
            text.setTextColor(f ? PAPER : INK);
            icon.setTextColor(f ? PAPER : INK);
        });
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
        lp.setMargins(0, dp(6), 0, dp(2));
        parent.addView(row, lp);
        return row;
    }

    @Override public void onBackPressed() {
        if ("PERSONALIZAR_ACCESOS".equals(currentPage)) {
            showAdvancedSettings(5);
        } else if ("AJUSTES_AVANZADOS".equals(currentPage)) {
            showSettings(2);
        } else if (!"INICIO".equals(currentPage)) {
            showPage("INICIO");
            if (!menuItems.isEmpty()) menuItems.get(0).requestFocus();
        } else {
            super.onBackPressed();
        }
    }

    private class RetroSceneView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RetroSceneView(Activity context) { super(context); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth(), h = getHeight();
            p.setShader(new android.graphics.LinearGradient(0, 0, 0, h * .64f,
                    new int[]{0xFF2C9FC1, 0xFFB4DCCF, 0xFFDAE6C9}, null, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p); p.setShader(null);
            p.setColor(0xBFFFFFFF);
            c.drawOval(w*.54f,h*.15f,w*.67f,h*.20f,p); c.drawOval(w*.59f,h*.12f,w*.73f,h*.21f,p);
            c.drawOval(w*.68f,h*.16f,w*.78f,h*.20f,p); c.drawOval(w*.80f,h*.27f,w*.91f,h*.31f,p);
            c.drawOval(w*.84f,h*.24f,w*.95f,h*.32f,p);
            p.setShader(new android.graphics.LinearGradient(0,h*.55f,0,h,
                    new int[]{0xFF258DA3,0xFF0C6278,0xFF063C55},null,android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0,h*.55f,w,h,p); p.setShader(null);
            p.setStrokeWidth(Math.max(1f,w*.002f));
            for(int i=0;i<18;i++){float y=h*(.59f+i*.023f);p.setColor(i%2==0?0x997EE0D3:0x7779C6C6);p.setStyle(Paint.Style.STROKE);Path wave=new Path();wave.moveTo(w*.02f,y);wave.cubicTo(w*.18f,y-h*.018f,w*.27f,y+h*.012f,w*.42f,y);wave.cubicTo(w*.60f,y-h*.012f,w*.77f,y+h*.015f,w*.98f,y-h*.003f);c.drawPath(wave,p);}p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF315E58);Path coast=new Path();coast.moveTo(0,h*.58f);coast.lineTo(w*.18f,h*.53f);coast.lineTo(w*.30f,h*.57f);coast.lineTo(w*.43f,h*.55f);coast.lineTo(w*.52f,h*.60f);coast.lineTo(0,h*.64f);coast.close();c.drawPath(coast,p);
            p.setColor(0xFF626F68);Path rock=new Path();rock.moveTo(w*.39f,h*.73f);rock.lineTo(w*.48f,h*.66f);rock.lineTo(w*.56f,h*.68f);rock.lineTo(w*.64f,h*.61f);rock.lineTo(w*.72f,h*.67f);rock.lineTo(w*.82f,h*.64f);rock.lineTo(w*.96f,h*.75f);rock.lineTo(w*.91f,h*.84f);rock.lineTo(w*.48f,h*.84f);rock.close();c.drawPath(rock,p);
            p.setColor(0xFF9AA093);Path highlight=new Path();highlight.moveTo(w*.48f,h*.70f);highlight.lineTo(w*.56f,h*.68f);highlight.lineTo(w*.64f,h*.62f);highlight.lineTo(w*.70f,h*.68f);highlight.lineTo(w*.61f,h*.70f);highlight.lineTo(w*.54f,h*.74f);highlight.close();c.drawPath(highlight,p);
            p.setColor(0xFFF0EBD6);Path tower=new Path();tower.moveTo(w*.69f,h*.23f);tower.lineTo(w*.76f,h*.23f);tower.lineTo(w*.79f,h*.66f);tower.lineTo(w*.66f,h*.66f);tower.close();c.drawPath(tower,p);
            p.setColor(0xFFB8C4B8);c.drawRect(w*.69f,h*.29f,w*.76f,h*.33f,p);c.drawRect(w*.68f,h*.43f,w*.77f,h*.46f,p);
            p.setColor(0xFF263F4A);c.drawRect(w*.675f,h*.205f,w*.775f,h*.24f,p);c.drawRect(w*.687f,h*.17f,w*.763f,h*.205f,p);
            p.setColor(0xFF1B3540);c.drawRect(w*.70f,h*.14f,w*.75f,h*.17f,p);
            p.setColor(0xFFFFE7A0);c.drawRect(w*.704f,h*.176f,w*.746f,h*.20f,p);
            p.setColor(0xFF263F4A);c.drawRect(w*.655f,h*.66f,w*.805f,h*.68f,p);
            p.setColor(0x44FFF4C1);Path beam=new Path();beam.moveTo(w*.70f,h*.18f);beam.lineTo(w*.42f,h*.10f);beam.lineTo(w*.44f,h*.27f);beam.close();c.drawPath(beam,p);
            p.setColor(0x16000000);for(int y=0;y<h;y+=4)c.drawRect(0,y,w,y+1,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(5));p.setColor(0x33000000);c.drawRect(0,0,w,h,p);p.setStyle(Paint.Style.FILL);
        }
    }
}
