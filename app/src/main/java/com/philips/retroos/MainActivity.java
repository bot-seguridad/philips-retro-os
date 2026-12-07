package com.philips.retroos;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

public class MainActivity extends Activity {
    private static final int INK = Color.rgb(25, 59, 66);
    private static final int DEEP = Color.rgb(13, 49, 65);
    private static final int CREAM = Color.rgb(235, 244, 226);
    private static final int AQUA = Color.rgb(186, 231, 220);
    private static final String PREFS = "philips_retro_prefs";
    private FrameLayout root;
    private LinearLayout menuColumn;
    private FrameLayout contentArea;
    private TextView clock;
    private String currentPage = "INICIO";
    private final Handler handler = new Handler();
    private final List<MenuItemView> menuItems = new ArrayList<>();
    private final String[] menuLabels = {"Inicio", "Aplicaciones", "Flow TV", "YouTube", "Multimedia", "Favoritos", "Ajustes", "Actualizar"};
    private final String[] menuIcons = {"⌂", "▦", "▶", "▷", "♫", "★", "⚙", "↻"};
    private final int[] menuColors = {
            Color.rgb(198, 232, 222), Color.rgb(178, 225, 223),
            Color.rgb(185, 220, 240), Color.rgb(247, 214, 190),
            Color.rgb(220, 210, 238), Color.rgb(244, 226, 160),
            Color.rgb(202, 224, 194), Color.rgb(245, 211, 174)
    };

    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (clock != null) {
                clock.setText(new SimpleDateFormat("EEE d MMM  HH:mm", new Locale("es", "AR")).format(new Date()).toUpperCase(new Locale("es", "AR")));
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
        showPage("INICIO");
        if (!menuItems.isEmpty()) menuItems.get(0).requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        showImmersive();
        handler.removeCallbacks(clockTick);
        handler.post(clockTick);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(clockTick);
        super.onPause();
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
        t.setTextSize(size);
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
        panel.setBackground(shape(0xEAF1F5E8, 0xFF315D62, 2, 3));
        panel.setElevation(dp(5));

        TextView logo = label("PHILIPS  •  RETRO", 16, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF174E61, 0xFF347F89}));
        panel.addView(logo, new LinearLayout.LayoutParams(-1, dp(38)));

        TextView sub = label("MENÚ PRINCIPAL", 10, 0xFF315D62, true);
        sub.setGravity(Gravity.CENTER);
        panel.addView(sub, new LinearLayout.LayoutParams(-1, dp(24)));

        menuColumn = new LinearLayout(this);
        menuColumn.setOrientation(LinearLayout.VERTICAL);
        panel.addView(menuColumn, new LinearLayout.LayoutParams(-1, 0, 1));

        for (int i = 0; i < menuLabels.length; i++) {
            final int index = i;
            MenuItemView item = new MenuItemView(menuIcons[i], menuLabels[i], menuColors[i]);
            item.setFocusable(true);
            item.setClickable(true);
            item.setOnFocusChangeListener((v, focused) -> item.setSelectedLook(focused));
            item.setOnClickListener(v -> activateMenu(index));
            menuColumn.addView(item, new LinearLayout.LayoutParams(-1, 0, 1));
            menuItems.add(item);
        }

        TextView footer = label("OK  SELECCIONAR   •   BACK  VOLVER", 8, 0xFF315D62, true);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(2), dp(3), dp(2), dp(3));
        panel.addView(footer, new LinearLayout.LayoutParams(-1, dp(24)));

        FrameLayout.LayoutParams menuLp = new FrameLayout.LayoutParams(menuW, (int) (screenH * 0.88f), Gravity.LEFT | Gravity.CENTER_VERTICAL);
        menuLp.leftMargin = dp(12);
        root.addView(panel, menuLp);

        clock = label("", 12, Color.WHITE, true);
        clock.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        clock.setShadowLayer(3f, 1f, 1f, Color.BLACK);
        FrameLayout.LayoutParams clockLp = new FrameLayout.LayoutParams(-2, dp(34), Gravity.TOP | Gravity.RIGHT);
        clockLp.rightMargin = dp(14);
        clockLp.topMargin = dp(8);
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
        private final TextView icon;
        private final TextView text;
        private final int baseColor;
        MenuItemView(String glyph, String title, int color) {
            super(MainActivity.this);
            baseColor = color;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(3), dp(2), dp(3), dp(2));
            setFocusable(true);
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            icon = label(glyph, 22, INK, true);
            icon.setGravity(Gravity.CENTER);
            icon.setBackground(shape(color, 0xFF638C86, 1, 1));
            addView(icon, new LinearLayout.LayoutParams(dp(43), -1));
            text = label(title.toUpperCase(new Locale("es", "AR")), 12, INK, true);
            text.setPadding(dp(9), 0, dp(3), 0);
            addView(text, new LinearLayout.LayoutParams(0, -1, 1));
            setSelectedLook(false);
        }
        void setSelectedLook(boolean focused) {
            int fill = focused ? 0xFFFFF3B5 : 0xFFDCECE1;
            int edge = focused ? 0xFFD45B35 : 0xFF6D9C94;
            setBackground(shape(fill, edge, focused ? 3 : 1, 1));
            text.setTextColor(focused ? 0xFF7A321F : INK);
            icon.setBackground(shape(focused ? 0xFFFFD66E : baseColor, edge, 1, 1));
        }
    }

    private void activateMenu(int index) {
        switch (index) {
            case 0: showPage("INICIO"); break;
            case 1: showPage("APLICACIONES"); break;
            case 2: launchByName("flow"); break;
            case 3: launchByName("youtube"); break;
            case 4: showPage("MULTIMEDIA"); break;
            case 5: showPage("FAVORITOS"); break;
            case 6: showPage("AJUSTES"); break;
            case 7: showPage("ACTUALIZAR"); break;
        }
    }

    private void showPage(String page) {
        currentPage = page;
        contentArea.removeAllViews();
        if ("INICIO".equals(page)) {
            TextView welcome = label("BIENVENIDO\n\nTU TELEVISOR,\nCOMO ANTES.", 22, Color.WHITE, true);
            welcome.setGravity(Gravity.CENTER);
            welcome.setShadowLayer(4f, 2f, 2f, Color.BLACK);
            welcome.setBackground(shape(0x65305B64, 0x88EAF4E7, 1, 2));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, dp(150), Gravity.BOTTOM);
            p.bottomMargin = dp(6);
            contentArea.addView(welcome, p);
            return;
        }
        if ("APLICACIONES".equals(page) || "MULTIMEDIA".equals(page) || "FAVORITOS".equals(page)) {
            showApps(page);
        } else if ("AJUSTES".equals(page)) {
            showSettings();
        } else if ("ACTUALIZAR".equals(page)) {
            showUpdateInfo();
        }
    }

    private List<ResolveInfo> installedApps() {
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(intent, 0);
        if (apps == null || apps.isEmpty()) {
            intent.removeCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            apps = pm.queryIntentActivities(intent, 0);
        }
        if (apps == null) return new ArrayList<>();
        final PackageManager manager = pm;
        Collections.sort(apps, (a, b) -> manager.getApplicationLabel(a.activityInfo.applicationInfo).toString()
                .compareToIgnoreCase(manager.getApplicationLabel(b.activityInfo.applicationInfo).toString()));
        return apps;
    }

    private void showApps(String filter) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(10), dp(8), dp(10), dp(8));
        page.setBackground(shape(0xDDE8F0E5, 0xFF39727A, 2, 2));
        TextView title = label(filter.equals("APLICACIONES") ? "MIS APLICACIONES" :
                filter.equals("MULTIMEDIA") ? "VIDEO  •  MÚSICA  •  FOTOS" : "MIS FAVORITOS", 15, INK, true);
        title.setGravity(Gravity.CENTER);
        title.setBackground(shape(0xFFB9DCD4, 0xFF628D87, 1, 1));
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(34)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        List<ResolveInfo> apps = installedApps();
        List<ResolveInfo> shown = new ArrayList<>();
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        Set<String> favorites = prefs.getStringSet("favorites", new TreeSet<>());
        for (ResolveInfo app : apps) {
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
            } else {
                shown.add(app);
            }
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
                ResolveInfo info = shown.get(i);
                addAppCard(row, info);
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
        card.setBackground(shape(0xFFF4F4DF, 0xFF6F9A91, 1, 1));
        ImageView icon = new ImageView(this);
        try { icon.setImageDrawable(info.loadIcon(pm)); } catch (Exception ignored) {}
        card.addView(icon, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView name = label(info.loadLabel(pm).toString(), 10, INK, true);
        name.setPadding(dp(5), 0, dp(2), 0);
        card.addView(name, new LinearLayout.LayoutParams(0, -1, 1));
        card.setOnFocusChangeListener((v, focused) ->
                card.setBackground(shape(focused ? 0xFFFFF0A8 : 0xFFF4F4DF,
                        focused ? 0xFFD45B35 : 0xFF6F9A91, focused ? 3 : 1, 1)));
        card.setOnClickListener(v -> launchResolveInfo(info));
        card.setOnLongClickListener(v -> {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            Set<String> favs = new TreeSet<>(prefs.getStringSet("favorites", new TreeSet<>()));
            if (favs.contains(pkg)) {
                favs.remove(pkg);
                Toast.makeText(this, "Quitada de favoritos", Toast.LENGTH_SHORT).show();
            } else {
                favs.add(pkg);
                Toast.makeText(this, "Agregada a favoritos", Toast.LENGTH_SHORT).show();
            }
            prefs.edit().putStringSet("favorites", favs).apply();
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
            launch.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            launch.setComponent(new ComponentName(info.activityInfo.packageName, info.activityInfo.name));
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } catch (Exception e) {
            Intent fallback = getPackageManager().getLaunchIntentForPackage(info.activityInfo.packageName);
            if (fallback != null) startActivity(fallback);
            else Toast.makeText(this, "No se pudo abrir esta aplicación", Toast.LENGTH_SHORT).show();
        }
    }

    private void launchByName(String search) {
        for (ResolveInfo info : installedApps()) {
            String name = info.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT);
            if (name.contains(search)) {
                launchResolveInfo(info);
                return;
            }
        }
        Toast.makeText(this, "No encontré " + search.toUpperCase(Locale.ROOT) + " entre tus aplicaciones", Toast.LENGTH_LONG).show();
        showPage("APLICACIONES");
    }

    private void showSettings() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(10), dp(8), dp(10), dp(8));
        page.setBackground(shape(0xDDE8F0E5, 0xFF39727A, 2, 2));
        TextView title = label("AJUSTES DEL TELEVISOR", 15, INK, true);
        title.setGravity(Gravity.CENTER);
        title.setBackground(shape(0xFFB9DCD4, 0xFF628D87, 1, 1));
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(34)));
        addSettingRow(page, "ABRIR AJUSTES DE ANDROID", "⚙", () -> {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (Exception e) { Toast.makeText(this, "Ajustes no disponibles", Toast.LENGTH_SHORT).show(); }
        });
        addSettingRow(page, "EFECTO CRT: " + (getPrefs().getBoolean("crt", false) ? "ACTIVADO" : "DESACTIVADO"),
                "▤", () -> {
                    boolean next = !getPrefs().getBoolean("crt", false);
                    getPrefs().edit().putBoolean("crt", next).apply();
                    Toast.makeText(this, "Efecto CRT " + (next ? "activado" : "desactivado") + " (visual en próxima actualización)", Toast.LENGTH_SHORT).show();
                    showSettings();
                });
        addSettingRow(page, "SONIDOS RETRO: " + (getPrefs().getBoolean("sounds", true) ? "ACTIVADOS" : "DESACTIVADOS"),
                "♫", () -> {
                    boolean next = !getPrefs().getBoolean("sounds", true);
                    getPrefs().edit().putBoolean("sounds", next).apply();
                    showSettings();
                });
        addSettingRow(page, "ACERCA DE PHILIPS RETRO OS  v0.2.0", "ⓘ", () ->
                new AlertDialog.Builder(this).setTitle("PHILIPS RETRO OS")
                        .setMessage("Versión 0.2.0\nDiseñado para pantallas CRT 4:3.\n\nProyecto comunitario independiente; no es un producto oficial de Philips.")
                        .setPositiveButton("ACEPTAR", null).show());
        contentArea.addView(page, new FrameLayout.LayoutParams(-1, -1));
    }

    private SharedPreferences getPrefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private void addSettingRow(LinearLayout parent, String title, String glyph, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(5), dp(8), dp(5));
        row.setFocusable(true);
        row.setBackground(shape(0xFFF4F4DF, 0xFF6F9A91, 1, 1));
        TextView icon = label(glyph, 20, INK, true);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(38), -1));
        TextView text = label(title, 11, INK, true);
        row.addView(text, new LinearLayout.LayoutParams(0, -1, 1));
        row.setOnFocusChangeListener((v, f) -> row.setBackground(shape(f ? 0xFFFFF0A8 : 0xFFF4F4DF,
                f ? 0xFFD45B35 : 0xFF6F9A91, f ? 3 : 1, 1)));
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
        lp.setMargins(0, dp(6), 0, dp(2));
        parent.addView(row, lp);
    }

    private void showUpdateInfo() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(14), dp(12), dp(14), dp(12));
        page.setBackground(shape(0xDDE8F0E5, 0xFF39727A, 2, 2));
        TextView title = label("ACTUALIZACIONES", 17, INK, true);
        title.setGravity(Gravity.CENTER);
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(42)));
        TextView body = label("PHILIPS RETRO OS  v0.2.0\n\nEl canal de actualizaciones se está preparando.\n\nCuando publiquemos una versión estable, el televisor podrá avisarte desde este menú.", 13, INK, false);
        body.setGravity(Gravity.CENTER);
        body.setPadding(dp(8), dp(12), dp(8), dp(12));
        page.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        contentArea.addView(page, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override public void onBackPressed() {
        if (!"INICIO".equals(currentPage)) {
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
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
            // Clouds
            p.setColor(0xBFFFFFFF);
            c.drawOval(w*.54f, h*.15f, w*.67f, h*.20f, p);
            c.drawOval(w*.59f, h*.12f, w*.73f, h*.21f, p);
            c.drawOval(w*.68f, h*.16f, w*.78f, h*.20f, p);
            c.drawOval(w*.80f, h*.27f, w*.91f, h*.31f, p);
            c.drawOval(w*.84f, h*.24f, w*.95f, h*.32f, p);

            // Ocean
            p.setShader(new android.graphics.LinearGradient(0, h*.55f, 0, h,
                    new int[]{0xFF258DA3, 0xFF0C6278, 0xFF063C55}, null, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, h*.55f, w, h, p);
            p.setShader(null);
            p.setStrokeWidth(Math.max(1f, w*.002f));
            for (int i=0;i<18;i++) {
                float y=h*(.59f+i*.023f);
                p.setColor(i%2==0?0x997EE0D3:0x7779C6C6);
                p.setStyle(Paint.Style.STROKE);
                Path wave=new Path();
                wave.moveTo(w*.02f,y);
                wave.cubicTo(w*.18f,y-h*.018f,w*.27f,y+h*.012f,w*.42f,y);
                wave.cubicTo(w*.60f,y-h*.012f,w*.77f,y+h*.015f,w*.98f,y-h*.003f);
                c.drawPath(wave,p);
            }
            p.setStyle(Paint.Style.FILL);

            // Distant coast
            p.setColor(0xFF315E58);
            Path coast=new Path();
            coast.moveTo(0,h*.58f); coast.lineTo(w*.18f,h*.53f); coast.lineTo(w*.30f,h*.57f);
            coast.lineTo(w*.43f,h*.55f); coast.lineTo(w*.52f,h*.60f); coast.lineTo(0,h*.64f); coast.close();
            c.drawPath(coast,p);

            // Rocky island
            p.setColor(0xFF626F68);
            Path rock=new Path();
            rock.moveTo(w*.39f,h*.73f); rock.lineTo(w*.48f,h*.66f); rock.lineTo(w*.56f,h*.68f);
            rock.lineTo(w*.64f,h*.61f); rock.lineTo(w*.72f,h*.67f); rock.lineTo(w*.82f,h*.64f);
            rock.lineTo(w*.96f,h*.75f); rock.lineTo(w*.91f,h*.84f); rock.lineTo(w*.48f,h*.84f); rock.close();
            c.drawPath(rock,p);
            p.setColor(0xFF9AA093);
            Path highlight=new Path();
            highlight.moveTo(w*.48f,h*.70f); highlight.lineTo(w*.56f,h*.68f); highlight.lineTo(w*.64f,h*.62f);
            highlight.lineTo(w*.70f,h*.68f); highlight.lineTo(w*.61f,h*.70f); highlight.lineTo(w*.54f,h*.74f); highlight.close();
            c.drawPath(highlight,p);

            // Lighthouse
            p.setColor(0xFFF0EBD6);
            Path tower=new Path();
            tower.moveTo(w*.69f,h*.23f); tower.lineTo(w*.76f,h*.23f); tower.lineTo(w*.79f,h*.66f);
            tower.lineTo(w*.66f,h*.66f); tower.close();
            c.drawPath(tower,p);
            p.setColor(0xFFB8C4B8);
            c.drawRect(w*.69f,h*.29f,w*.76f,h*.33f,p);
            c.drawRect(w*.68f,h*.43f,w*.77f,h*.46f,p);
            p.setColor(0xFF263F4A);
            c.drawRect(w*.675f,h*.205f,w*.775f,h*.24f,p);
            c.drawRect(w*.687f,h*.17f,w*.763f,h*.205f,p);
            p.setColor(0xFF1B3540);
            c.drawRect(w*.70f,h*.14f,w*.75f,h*.17f,p);
            p.setColor(0xFFFFE7A0);
            c.drawRect(w*.704f,h*.176f,w*.746f,h*.20f,p);
            p.setColor(0xFF263F4A);
            c.drawRect(w*.655f,h*.66f,w*.805f,h*.68f,p);
            // Light beam
            p.setColor(0x44FFF4C1);
            Path beam=new Path();
            beam.moveTo(w*.70f,h*.18f); beam.lineTo(w*.42f,h*.10f); beam.lineTo(w*.44f,h*.27f); beam.close();
            c.drawPath(beam,p);

            // Subtle CRT vignette and scanlines
            p.setColor(0x16000000);
            for (int y=0;y<h;y+=4) c.drawRect(0,y,w,y+1,p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(5));
            p.setColor(0x33000000);
            c.drawRect(0,0,w,h,p);
            p.setStyle(Paint.Style.FILL);
        }
    }
}
