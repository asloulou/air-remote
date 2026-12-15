package com.elytraed.airremote;

import android.accessibilityservice.AccessibilityService;
import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.app.Presentation;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** App picker plus a full-screen phone trackpad for the RayNeo glasses display. */
public final class MainActivity extends Activity implements DisplayManager.DisplayListener {
    private static final String[][] DEFAULT_FAVORITES = {
            {"Stremio", "com.stremio.one"},
            {"YouTube", "com.google.android.youtube"},
            {"Instagram", "com.instagram.android"},
            {"Brave", "com.brave.browser"},
            {"Netflix", "com.netflix.mediaclient"},
            {"Chrome", "com.android.chrome"},
            {"Spotify", "com.spotify.music"},
            {"Plex", "com.plexapp.android"},
            {"VLC", "org.videolan.vlc"}
    };
    private static final String[][] APPS = {
            {"Stremio", "com.stremio.one"},
            {"YouTube", "com.google.android.youtube"},
            {"Instagram", "com.instagram.android"},
            {"Brave", "com.brave.browser"}
    };
    private static final String[] PC_STREAM = {"PC Stream", "__pc"};
    private static final String[] ALL_APPS = {"All apps", "__all"};
    private static final String[] CONTROL = {"Control Center", "__cc"};
    private static final String[] SPATIAL = {"Spatial", "__spatial"};
    private static final int SPATIAL_NORMAL = 0;
    private static final int SPATIAL_FIXED = 1;
    private static final int SPATIAL_FOLLOW = 2;
    private static final String[] ALL_PREV = {"", "__prev"};
    private static final String[] ALL_BACK = {"", "__back"};
    private static final String[] ALL_NEXT = {"", "__next"};
    private static final int ALL_APPS_PAGE_SIZE = 15;
    private static final int BLUE = 0xFF4DA3FF;
    private static final int PURPLE = 0xFFB06CFF;

    private FrameLayout root;
    private DisplayManager displays;
    private Display glasses;
    private int sessionDisplayId = -1;
    private AirScreenPresentation airScreen;
    private TrackpadView pad;
    private View phoneControls;
    private View glassesPicker;
    private View allAppsPicker;
    private boolean ccReturnToPicker;
    private int allAppsPage;
    private List<AppEntry> allApps;
    private boolean appLaunched;
    private boolean resumed;
    private String lastLaunchedPackage;
    private EditText keyboardInput;
    private boolean keyboardVisible, keyboardDismissed, sendingText;
    private boolean switchingXr;
    private long lastXrSwitch;
    private String targetPackage;
    private boolean streamTarget;
    private int spatialMode = SPATIAL_NORMAL;
    private boolean mirrorOnExit = true;
    private boolean headStarted;
    private boolean backdropAmbient = true;
    private boolean panelOff;
    private boolean touchLocked;
    private boolean panel120;
    private boolean panelHdr;
    private int currentWindow = 2;
    private long launchAt;
    private int headRetries;
    private final float[] curQuat = new float[4];
    private final float[] prevQuat = new float[4];
    private final float[] predQuat = new float[4];
    private boolean prevQuatValid;
    private long prevFrameNs;
    private float angVelX, angVelY, angVelZ;
    private final float[] curRot9 = new float[9];
    private final float[] anchorRot9 = new float[9];
    private final float[] followRot9 = new float[9];
    private boolean anchorValid;
    private boolean followValid;
    private boolean spatialLoopRunning;
    private final android.view.Choreographer.FrameCallback spatialFrame = new android.view.Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) {
            if (!spatialLoopRunning) return;
            updateSpatialFrame(frameTimeNanos);
            android.view.Choreographer.getInstance().postFrameCallback(this);
        }
    };
    private long statusHudToken;
    private View controlCenterView;
    private WindowManager controlCenterWm;
    private final List<View> ccRows = new ArrayList<>();
    private final List<Runnable> ccActions = new ArrayList<>();
    private final List<Integer> ccRowTops = new ArrayList<>();
    private final List<Integer> ccRowBottoms = new ArrayList<>();
    private final List<int[]> ccBounds = new ArrayList<>();
    private final Rect ccPanelRect = new Rect();
    private int ccSelected = -1;
    private boolean hotspotHot;
    private final List<SeekBar> ccSliders = new ArrayList<>();
    private final List<int[]> ccSliderBounds = new ArrayList<>();
    private final List<Integer> ccSliderMax = new ArrayList<>();
    private final List<CcSliderAction> ccSliderActions = new ArrayList<>();
    private int activeSlider = -1;
    private Runnable previewTick;
    private int pendingSlider = -1;
    private Runnable sliderHold;
    private boolean colorMenu;
    private int ccRetry;
    private boolean rebindPending;
    private long lastRebindAt;
    private int volumeBeforeMute = -1;
    private TextView ccTimeView;
    private final Runnable ccTimeTick = new Runnable() {
        @Override public void run() {
            if (ccTimeView == null) return;
            ccTimeView.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            ui.postDelayed(this, 20_000);
        }
    };
    private Presentation ccPresentation;
    private CursorView ccCursorView;
    private final Runnable hideCcCursor = () -> {
        if (ccCursorView != null) ccCursorView.animate().alpha(0f).setDuration(240).start();
    };
    private int colorRgb = 0xFFFFFFFF;
    private int colorIntensity = 20;
    private int colorTemp = 50;

    private interface CcSliderAction { void onChanged(int value); }
    private float overlayDim;
    private int colorPreset;
    private Vibrator vibrator;
    private ToneGenerator tone;
    private static final class AppEntry {
        final String label;
        final String pkg;
        final boolean system;
        AppEntry(String label, String pkg, boolean system) {
            this.label = label; this.pkg = pkg; this.system = system;
        }
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable keepAlive = new Runnable() {
        @Override public void run() {
            if (pad == null) return;
            AccessibilityHelper.ensure(MainActivity.this);
            attachEditableListener();
            ui.postDelayed(this, 4000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        // Tablets use their natural orientation; phones retain the portrait remote.
        if (getResources().getConfiguration().smallestScreenWidthDp >= 600) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        }
        AccessibilityHelper.ensure(this);
        TvFonts.init(this);
        HardwareController.init(this);
        AirDisplayManager.init(this);
        requestNotificationRebind();
        NotificationCenter.setListener(new NotificationCenter.Listener() {
            @Override public void onPosted(NotificationCenter.Item item) {
                ui.post(() -> showGlassNotification(item));
            }
            @Override public void onRemoved(String key) {
                ui.post(() -> {
                    if (airScreen != null) airScreen.removeNotification(key);
                });
            }
        });
        CrashHandler.install(this);
        new Thread(() -> {
            try {
                List<AppEntry> loaded = loadLaunchableApps();
                ui.post(() -> { if (allApps == null || allApps.isEmpty()) allApps = loaded; });
            } catch (Throwable ignored) { }
        }, "app-preload").start();
        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        try { tone = new ToneGenerator(AudioManager.STREAM_SYSTEM, 22); } catch (Exception ignored) { }
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 7);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setDecorFitsSystemWindows(true);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        displays = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        displays.registerDisplayListener(this, ui);
        AudioRouteHelper.prefer(this);
        lastLaunchedPackage = getSharedPreferences("air", 0).getString("lastPackage", null);
        spatialMode = getSharedPreferences("air", 0).getInt("spatialMode", SPATIAL_NORMAL);
        mirrorOnExit = getSharedPreferences("air", 0).getBoolean("mirrorOnExit", true);
        backdropAmbient = getSharedPreferences("air", 0).getBoolean("backdropAmbient", true);
        touchLocked = getSharedPreferences("air", 0).getBoolean("touchLocked", false);
        findDisplay();
        if (getIntent() != null && getIntent().getBooleanExtra("recover", false)) {
            showSelector();
        } else {
            showInitial();
        }
        ui.postDelayed(() -> handleSpecialIntent(getIntent()), 350);
    }

    private void handleSpecialIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (action == null) return;
        if ("com.elytraed.airremote.HW".equals(action)) {
            int b = intent.getIntExtra("brightness", -1);
            int c = intent.getIntExtra("color", -1);
            if (b >= 0) HardwareController.setBrightness(b);
            if (c >= 0) HardwareController.setColorTemperature(c);
        } else if ("com.elytraed.airremote.CC".equals(action)) {
            showControlCenter();
        } else if ("com.elytraed.airremote.COLOR".equals(action)) {
            showColorMenu();
        } else if ("com.elytraed.airremote.HOVER".equals(action)) {
            debugPoint(intent.getIntExtra("x", 960), intent.getIntExtra("y", 540), 0);
        } else if ("com.elytraed.airremote.TAP".equals(action)) {
            debugPoint(intent.getIntExtra("x", 960), intent.getIntExtra("y", 540), 1);
        } else if ("com.elytraed.airremote.SLIDER".equals(action)) {
            debugPoint(intent.getIntExtra("x", 960), intent.getIntExtra("y", 540), 2);
        } else if ("com.elytraed.airremote.DRAG".equals(action)) {
            debugPoint(intent.getIntExtra("x", 960), intent.getIntExtra("y", 540), 3);
        } else if ("com.elytraed.airremote.UP".equals(action)) {
            ccSliderUp();
        } else if ("com.elytraed.airremote.LAUNCH".equals(action)) {
            String pkg = intent.getStringExtra("pkg");
            if (pkg != null) launchApp(pkg, pkg);
        } else if ("com.elytraed.airremote.REBIND".equals(action)) {
            AccessibilityHelper.rebind(this, null);
        } else if ("com.elytraed.airremote.MODE".equals(action)) {
            if (pad != null) pad.applyMode(intent.getBooleanExtra("touch", false));
        } else if ("com.elytraed.airremote.GESTURE".equals(action)) {
            debugGesture(intent.getStringExtra("kind"),
                    intent.getIntExtra("x", 600), intent.getIntExtra("y", 1400),
                    intent.getIntExtra("dx", 0), intent.getIntExtra("dy", 0));
        } else if ("com.elytraed.airremote.SHOT".equals(action)) {
            renderTvShot();
        } else if ("com.elytraed.airremote.VEIL".equals(action)) {
            RemoteAccessibility veil = RemoteAccessibility.instance;
            if (veil != null) veil.fadeVeil(intent.getIntExtra("v", 0) / 100f, 0);
        }
    }

    private void debugGesture(String kind, float x, float y, float dx, float dy) {
        if (pad == null || kind == null) return;
        if ("TOUCH".equals(kind)) { pad.applyMode(true); return; }
        if ("CURSOR".equals(kind)) { pad.applyMode(false); return; }
        if ("SCROLL".equals(kind)) { debugScroll(x, y, dy); return; }
        final long down = SystemClock.uptimeMillis();
        debugMotion(MotionEvent.ACTION_DOWN, x, y, down);
        if ("TAP".equals(kind)) {
            ui.postDelayed(() -> debugMotion(MotionEvent.ACTION_UP, x, y, down), 90);
            return;
        }
        int steps = 12;
        long hold = "LONG".equals(kind) ? 700 : 0;
        for (int i = 1; i <= steps; i++) {
            final int k = i;
            ui.postDelayed(() -> {
                float t = k / (float) steps;
                debugMotion(MotionEvent.ACTION_MOVE, x + dx * t, y + dy * t, down);
            }, hold + i * 32L);
        }
        ui.postDelayed(() -> debugMotion(MotionEvent.ACTION_UP, x + dx, y + dy, down),
                hold + steps * 32L + 90);
    }

    private void debugMotion(int action, float x, float y, long down) {
        if (pad == null) return;
        MotionEvent ev = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        pad.onTouchEvent(ev);
        ev.recycle();
    }

    private void debugScroll(float x, float y, float dy) {
        if (pad == null) return;
        final long down = SystemClock.uptimeMillis();
        debugTwo(down, MotionEvent.ACTION_DOWN, x, y, x, y + 90);
        ui.postDelayed(() -> debugTwo(down,
                MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                x, y, x, y + 90), 40);
        for (int i = 1; i <= 10; i++) {
            final int k = i;
            ui.postDelayed(() -> {
                float t = k / 10f;
                debugTwo(down, MotionEvent.ACTION_MOVE, x, y + dy * t, x, y + 90 + dy * t);
            }, 80 + i * 32L);
        }
        ui.postDelayed(() -> debugTwo(down,
                MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                x, y + dy, x, y + 90 + dy), 80 + 10 * 32L + 50);
        ui.postDelayed(() -> debugTwo(down, MotionEvent.ACTION_UP,
                x, y + dy, x, y + dy), 80 + 10 * 32L + 100);
    }

    private void debugTwo(long down, int action, float x0, float y0, float x1, float y1) {
        if (pad == null) return;
        int count = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP ? 1 : 2;
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
            pp.id = i;
            pp.toolType = MotionEvent.TOOL_TYPE_FINGER;
            props[i] = pp;
            MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
            pc.x = i == 0 ? x0 : x1;
            pc.y = i == 0 ? y0 : y1;
            pc.pressure = 1f;
            pc.size = 1f;
            coords[i] = pc;
        }
        MotionEvent ev = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                count, props, coords, 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        pad.onTouchEvent(ev);
        ev.recycle();
    }

    private void debugPoint(int x, int y, int mode) {
        if (pad == null) return;
        pad.cursorX = x;
        pad.cursorY = y;
        pad.applyPointer();
        if (controlCenterView == null) return;
        refreshControlCenterBounds();
        if (mode == 2) {
            ccSliderDownAtPointer();
        } else if (mode == 3) {
            ccSliderMove();
        } else {
            updateControlCenterHover();
            if (mode == 1) handleControlCenterTap();
        }
    }

    private void showInitial() {
        findDisplay();
        if (glasses == null) {
            showSelector();
            return;
        }
        showTrackpad();
        if (glassesSize().x >= 3000) {
            switchFromXr();
        } else {
            appLaunched = false;
            showGlassesPicker();
        }
    }

    private void ensureAirScreen() {
        if (glasses == null || glassesSize().x >= 3000) return;
        View restoreUi = null;
        if (airScreen != null) {
            Display current = airScreen.getDisplay();
            if (airScreen.isShowing() && current.isValid()
                    && current.getDisplayId() == glasses.getDisplayId()) return;
            if (current.getDisplayId() == glasses.getDisplayId()) restoreUi = airScreen.getUi();
            dismissAirScreen();
        }
        try {
            airScreen = new AirScreenPresentation(this, glasses);
            airScreen.show();
            if (restoreUi != null) airScreen.showUi(restoreUi);
            applyColor();
            android.util.Log.i("AirRemote", "air screen shown on " + glasses.getDisplayId());
        } catch (Exception e) {
            airScreen = null;
            android.util.Log.e("AirRemote", "air screen failed", e);
        }
    }

    private void dismissAirScreen() {
        if (airScreen != null) {
            try { airScreen.setTint(0); } catch (Exception ignored) { }
            try { airScreen.dismiss(); } catch (Exception ignored) { }
            airScreen = null;
        }
    }

    private void showGlassesPicker() {
        if (glasses == null || glassesSize().x >= 3000) return;
        stopTargetApp();
        ensureAirScreen();
        if (airScreen == null) {
            toast("Could not show the glasses picker");
            return;
        }
        appLaunched = false;
        dismissControlCenter();
        streamTarget = false;
        if (pad != null) pad.applyMode(false);
        dismissAllAppsPicker();
        try {
            View view = buildGlassesPicker(airScreen.getContext());
            android.util.Log.i("AirRemote", "showing picker on " + glasses.getDisplayId());
            airScreen.showUi(view);
            glassesPicker = view;
            ui.postDelayed(() -> { if (pad != null) pad.applyPointer(); }, 300);
        } catch (Exception e) {
            glassesPicker = null;
            android.util.Log.e("AirRemote", "picker failed", e);
            toast("Could not show the glasses picker");
        }
    }

    private void dismissGlassesPicker() {
        if (glassesPicker != null) {
            glassesPicker = null;
            if (airScreen != null && allAppsPicker == null && controlCenterView == null) {
                airScreen.hideUiAnimated();
            }
        }
    }

    private String[][] homeApps() {
        String saved = getSharedPreferences("air", 0).getString("homeApps", null);
        List<String[]> list = new ArrayList<>();
        PackageManager pm = getPackageManager();
        if (saved != null && !saved.trim().isEmpty()) {
            for (String pkg : saved.split(",")) {
                pkg = pkg.trim();
                if (pkg.isEmpty()) continue;
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    CharSequence cs = pm.getApplicationLabel(ai);
                    String label = cs == null ? pkg : cs.toString();
                    list.add(new String[]{label, pkg});
                } catch (Throwable ignored) { }
                if (list.size() >= 5) break;
            }
        }
        if (list.isEmpty()) {
            for (String[] def : DEFAULT_FAVORITES) {
                try {
                    if (pm.getLaunchIntentForPackage(def[1]) != null) {
                        list.add(def);
                        if (list.size() >= 4) break;
                    }
                } catch (Throwable ignored) { }
            }
        }
        if (list.isEmpty()) return APPS;
        return list.toArray(new String[0][]);
    }

    private void showHomeAppPicker() {
        List<AppEntry> installed = loadLaunchableApps();
        if (installed.isEmpty()) {
            toast("No launchable apps found");
            return;
        }
        String[][] current = homeApps();
        java.util.HashSet<String> selected = new java.util.HashSet<>();
        for (String[] a : current) selected.add(a[1]);
        String[] names = new String[installed.size()];
        boolean[] checked = new boolean[installed.size()];
        for (int i = 0; i < installed.size(); i++) {
            names[i] = installed.get(i).label;
            checked[i] = selected.contains(installed.get(i).pkg);
        }
        new AlertDialog.Builder(this)
                .setTitle("Home screen apps (up to 5)")
                .setMultiChoiceItems(names, checked, (d, which, isChecked) -> {
                    int count = 0;
                    for (boolean b : checked) if (b) count++;
                    if (isChecked && count > 5) {
                        checked[which] = false;
                        ((AlertDialog) d).getListView().setItemChecked(which, false);
                        toast("Maximum 5 home apps");
                    }
                })
                .setPositiveButton("Save", (d, w) -> {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < installed.size(); i++) {
                        if (checked[i]) {
                            if (sb.length() > 0) sb.append(',');
                            sb.append(installed.get(i).pkg);
                        }
                    }
                    getSharedPreferences("air", 0).edit().putString("homeApps", sb.toString()).apply();
                    toast("Home apps saved");
                    if (pad == null) showSelector();
                    else if (glassesPicker != null) { dismissGlassesPicker(); showGlassesPicker(); }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private View buildGlassesPicker(Context c) {
        return new TvHomeView(c, homeApps(), backdropAmbient,
                spatialModeLabel(), spatialMode != SPATIAL_NORMAL, this::handleTvAction);
    }

    private void handleTvAction(String label, String action) {
        if ("__pc".equals(action)) launchPcStream();
        else if ("__all".equals(action)) showAllApps();
        else if ("__cc".equals(action)) showControlCenter();
        else if ("__spatial".equals(action)) cycleSpatialMode();
        else if ("__prev".equals(action)) { if (allAppsPage > 0) { allAppsPage--; showAllAppsPage(); } }
        else if ("__next".equals(action)) {
            int pages = Math.max(1, (allApps.size() + ALL_APPS_PAGE_SIZE - 1) / ALL_APPS_PAGE_SIZE);
            if (allAppsPage < pages - 1) { allAppsPage++; showAllAppsPage(); }
        } else if ("__back".equals(action)) {
            dismissAllAppsPicker();
            showGlassesPicker();
        } else if (!"__home".equals(action)) launchApp(label, action);
    }

    private View buildGlassesPickerLegacy(Context c) {
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(0xFF070A10);
        LinearLayout column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(dp(c, 64), dp(c, 54), dp(c, 64), dp(c, 44));

        TextView eyebrow = text(c, "AIR REMOTE", 15, 0xFF9DE5E4);
        eyebrow.setLetterSpacing(.2f);
        column.addView(eyebrow);
        TextView title = text(c, "Choose an app", 42, 0xFFF2F7FB);
        title.setPadding(0, dp(c, 9), 0, 0);
        column.addView(title);
        TextView sub = text(c, "Move the pointer and tap a card", 17, 0xFF9FB3C4);
        sub.setPadding(0, dp(c, 7), 0, dp(c, 24));
        column.addView(sub);

        LinearLayout rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        column.addView(rows, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            rows.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            for (int colIndex = 0; colIndex < 2; colIndex++) {
                int appIndex = rowIndex * 2 + colIndex;
                if (appIndex >= APPS.length) break;
                String[] app = APPS[appIndex];
                View card = glassesCard(c, app[0], app[1]);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
                row.addView(card, lp);
            }
        }
        LinearLayout bottom = new LinearLayout(c);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        View pc = bottomCard(c, R.drawable.ic_pc_stream, "PC Stream", "Moonlight / Steam Link", this::launchPcStream);
        View all = bottomCard(c, R.drawable.ic_all_apps, "All apps", "Every installed app", this::showAllApps);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, dp(c, 96), 1f);
        b1.setMargins(0, dp(c, 8), dp(c, 5), 0);
        bottom.addView(pc, b1);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, dp(c, 96), 1f);
        b2.setMargins(dp(c, 5), dp(c, 8), 0, 0);
        bottom.addView(all, b2);
        column.addView(bottom, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String route = AudioRouteHelper.describe(c);
        if (route != null && (route.contains("ext-disp") || route.toLowerCase(Locale.ENGLISH).contains("hdmi"))) route = "Glasses · HDMI";
        else if (route == null || route.isEmpty()) route = "Phone speaker";
        TextView hint = text(c, "Audio: " + route
                + "   ·   Double-tap: cursor / touch   ·   Hold: picker", 13, 0xFF8FA6B8);
        hint.setPadding(0, dp(c, 18), 0, 0);
        column.addView(hint);

        root.addView(column, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return root;
    }

    private View bottomCard(Context c, int iconRes, String titleText, String subText, Runnable action) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(c, 18), dp(c, 10), dp(c, 14), dp(c, 10));
        card.setBackground(glass(c, 0x18FFFFFF, 0x0AFFFFFF, 22, 0x2EFFFFFF));
        card.setElevation(dp(c, 6));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("Open " + titleText);

        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(c, 54), dp(c, 54));
        iconLp.setMargins(0, 0, dp(c, 12), 0);
        card.addView(icon, iconLp);

        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(c, titleText, 20, 0xFFF2F7FB);
        words.addView(title);
        TextView sub = text(c, subText, 12, 0xFF93A9BC);
        sub.setPadding(0, dp(c, 3), 0, 0);
        sub.setMaxLines(1);
        words.addView(sub);
        card.addView(words, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.setOnClickListener(v -> action.run());
        return card;
    }

    private List<AppEntry> loadLaunchableApps() {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = getPackageManager().queryIntentActivities(main, 0);
        Map<String, AppEntry> unique = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo ri : resolved) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || pkg.equals(getPackageName())) continue;
            CharSequence label = ri.loadLabel(getPackageManager());
            String name = label == null ? pkg : label.toString();
            boolean system = (ri.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (!unique.containsKey(name)) unique.put(name, new AppEntry(name, pkg, system));
        }
        List<AppEntry> result = new ArrayList<>(unique.values());
        result.sort((a, b) -> {
            if (a.system != b.system) return a.system ? 1 : -1;
            return a.label.compareToIgnoreCase(b.label);
        });
        return result;
    }

    private void showAllApps() {
        if (glasses == null || glassesSize().x >= 3000) return;
        stopTargetApp();
        allApps = loadLaunchableApps();
        allAppsPage = 0;
        dismissGlassesPicker();
        showAllAppsPage();
    }

    private void showAllAppsPage() {
        ensureAirScreen();
        appLaunched = false;
        dismissControlCenter();
        streamTarget = false;
        if (pad != null) pad.applyMode(false);
        dismissAllAppsPicker();
        if (glasses == null || allApps == null || allApps.isEmpty()) {
            toast("No launchable apps found");
            showGlassesPicker();
            return;
        }
        int pages = Math.max(1, (allApps.size() + ALL_APPS_PAGE_SIZE - 1) / ALL_APPS_PAGE_SIZE);
        allAppsPage = Math.max(0, Math.min(pages - 1, allAppsPage));
        if (airScreen == null) {
            toast("Could not show All apps");
            return;
        }
        try {
            View view = buildAllAppsPage(airScreen.getContext(), pages);
            airScreen.showUi(view);
            allAppsPicker = view;
            if (pad != null) {
                Point s = glassesSize();
                pad.cursorX = s.x * .2f;
                pad.cursorY = s.y * .33f;
                pad.applyPointer();
            }
        } catch (Exception e) {
            allAppsPicker = null;
            toast("Could not show All apps");
        }
    }

    private void dismissAllAppsPicker() {
        if (allAppsPicker != null) {
            allAppsPicker = null;
            if (airScreen != null && glassesPicker == null && controlCenterView == null) {
                airScreen.hideUiAnimated();
            }
        }
    }

    private View buildAllAppsPage(Context c, int pages) {
        int start = allAppsPage * ALL_APPS_PAGE_SIZE;
        int count = Math.min(ALL_APPS_PAGE_SIZE, allApps.size() - start);
        String[][] items = new String[count][2];
        for (int i = 0; i < count; i++) {
            AppEntry entry = allApps.get(start + i);
            items[i][0] = entry.label;
            items[i][1] = entry.pkg;
        }
        return new TvAppsView(c, items, allAppsPage, pages, allApps.size(), backdropAmbient, this::handleTvAction);
    }

    private View buildAllAppsPageLegacy(Context c, int pages) {
        FrameLayout root = new FrameLayout(c);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF16303E, 0xFF0D1521, 0xFF151326}));
        LinearLayout column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(dp(c, 64), dp(c, 48), dp(c, 64), dp(c, 34));

        TextView eyebrow = text(c, "AIR REMOTE", 15, 0xFF9DE5E4);
        eyebrow.setLetterSpacing(.2f);
        column.addView(eyebrow);
        TextView title = text(c, "All apps", 42, 0xFFF2F7FB);
        title.setPadding(0, dp(c, 8), 0, 0);
        column.addView(title);
        TextView sub = text(c, "Page " + (allAppsPage + 1) + " / " + pages + " · " + allApps.size() + " apps", 16, 0xFF9FB3C4);
        sub.setPadding(0, dp(c, 6), 0, dp(c, 18));
        column.addView(sub);

        LinearLayout rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        column.addView(rows, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        int start = allAppsPage * ALL_APPS_PAGE_SIZE;
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            rows.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            for (int colIndex = 0; colIndex < 3; colIndex++) {
                int index = start + rowIndex * 3 + colIndex;
                View cell;
                if (index < allApps.size()) {
                    AppEntry entry = allApps.get(index);
                    cell = allAppCard(c, entry.label, entry.pkg);
                } else {
                    cell = new View(c);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(dp(c, 8), dp(c, 8), dp(c, 8), dp(c, 8));
                row.addView(cell, lp);
            }
        }

        LinearLayout footer = new LinearLayout(c);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(c, 14), 0, 0);
        TextView prev = pageButton(c, "❮  Prev", () -> {
            if (allAppsPage > 0) { allAppsPage--; showAllAppsPage(); }
        });
        TextView picker = pageButton(c, "App picker", () -> {
            dismissAllAppsPicker();
            showGlassesPicker();
        });
        TextView next = pageButton(c, "Next  ❯", () -> {
            if (allAppsPage < pages - 1) { allAppsPage++; showAllAppsPage(); }
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, dp(c, 58), 1f);
        p1.setMargins(0, 0, dp(c, 7), 0);
        footer.addView(prev, p1);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, dp(c, 58), 1f);
        p2.setMargins(dp(c, 7), 0, dp(c, 7), 0);
        footer.addView(picker, p2);
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(0, dp(c, 58), 1f);
        p3.setMargins(dp(c, 7), 0, 0, 0);
        footer.addView(next, p3);
        column.addView(footer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        root.addView(column, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return root;
    }

    private View allAppCard(Context c, String label, String pkg) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 8));
        card.setBackground(round(c, 0x661A2C3B, 20, 0x40FFFFFF));
        card.setElevation(dp(c, 4));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("Open " + label);
        ImageView icon = new ImageView(c);
        try {
            ApplicationInfo info = c.getPackageManager().getApplicationInfo(pkg, 0);
            Drawable d = c.getPackageManager().getResourcesForApplication(info)
                    .getDrawable(info.icon, c.getTheme());
            icon.setImageDrawable(d);
        } catch (Exception ignored) { }
        card.addView(icon, new LinearLayout.LayoutParams(dp(c, 62), dp(c, 62)));
        TextView name = text(c, label, 17, 0xFFF2F7FB);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0, dp(c, 7), 0, 0);
        card.addView(name);
        card.setOnClickListener(v -> launchApp(label, pkg));
        return card;
    }

    private TextView pageButton(Context c, String label, Runnable action) {
        TextView b = text(c, label, 18, 0xFFF2F7FB);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(c, 0x661A2C3B, 18, 0x40FFFFFF));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void launchPcStream() {
        for (String pkg : new String[]{"com.limelight", "com.valvesoftware.steamlink"}) {
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent != null) {
                launchApp(pkg.equals("com.limelight") ? "Moonlight" : "Steam Link", pkg);
                return;
            }
        }
        toast("Install Moonlight or Steam Link on the phone");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=com.limelight"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
    }


    private void haptic(int ms) {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        try { vibrator.vibrate(VibrationEffect.createOneShot(ms, 65)); } catch (Exception ignored) { }
    }

    private void sfx(int id) {
        if (tone == null) return;
        try { tone.startTone(id, 22); } catch (Exception ignored) { }
    }

    private void tapFeedback() { haptic(10); sfx(ToneGenerator.TONE_PROP_BEEP2); }
    private void hoverFeedback() { haptic(4); }

    private void dismissControlCenter() {
        android.util.Log.i("AirRemote", "dismissControlCenter");
        RemoteAccessibility svc = RemoteAccessibility.instance;
        View view = controlCenterView;
        boolean returnToPicker = ccReturnToPicker;
        ccReturnToPicker = false;
        ccPresentation = null;
        controlCenterView = null;
        controlCenterWm = null;
        ccCursorView = null;
        ui.removeCallbacks(hideCcCursor);
        ccTimeView = null;
        ui.removeCallbacks(ccTimeTick);
        ccRows.clear();
        ccActions.clear();
        ccRowTops.clear();
        ccRowBottoms.clear();
        ccSelected = -1;
        activeSlider = -1;
        pendingSlider = -1;
        stopPreview();
        if (sliderHold != null) { ui.removeCallbacks(sliderHold); sliderHold = null; }
        if (svc != null) svc.setChromeVisible(true);
        if (view == null) return;
        View panel = view.findViewWithTag("cc-panel");
        if (panel == null) {
            restoreAfterControlCenter(view, returnToPicker);
            return;
        }
        panel.animate().alpha(0f).translationX(24f).scaleX(.985f).scaleY(.985f)
                .setDuration(170)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(() -> restoreAfterControlCenter(view, returnToPicker)).start();
    }

    private void restoreAfterControlCenter(View dismissed, boolean returnToPicker) {
        if (airScreen == null || airScreen.getUi() != dismissed) return;
        if (returnToPicker && glassesPicker != null) {
            airScreen.showUi(glassesPicker);
        } else if (glassesPicker == null && allAppsPicker == null) {
            airScreen.hideUi();
        }
        if (pad != null) pad.applyPointer();
    }

    private void showControlCenter() {
        if (glasses == null || glassesSize().x >= 3000) return;
        RemoteAccessibility svc = RemoteAccessibility.instance;
        if (svc == null) {
            if (ccRetry < 6) {
                ccRetry++;
                ui.postDelayed(this::showControlCenter, 400);
            } else if (ccRetry == 6 && AccessibilityHelper.canWrite(this)) {
                ccRetry++;
                toast("Reconnecting remote…");
                AccessibilityHelper.rebind(this, () -> {
                    if (RemoteAccessibility.instance != null) showControlCenter();
                    else {
                        ccRetry = 0;
                        toast("Enable Air Remote in Accessibility Settings");
                    }
                });
            } else {
                ccRetry = 0;
                toast("Enable Air Remote in Accessibility Settings");
            }
            return;
        }
        ccRetry = 0;
        android.util.Log.i("AirRemote", "showControlCenter");
        dismissControlCenter();
        activeSlider = -1;
        pendingSlider = -1;
        try {
            Context displayContext = createDisplayContext(glasses);
            android.content.res.Configuration ccCfg = new android.content.res.Configuration(
                    displayContext.getResources().getConfiguration());
            ccCfg.densityDpi = 160;
            displayContext = displayContext.createConfigurationContext(ccCfg);
            View view = buildControlCenter(displayContext);
            if (airScreen == null) ensureAirScreen();
            if (airScreen == null) {
                toast("Could not open Control Center");
                return;
            }
            ccReturnToPicker = glassesPicker != null;
            airScreen.showUi(view);
            controlCenterView = view;
            if (pad != null) pad.applyPointer();
            ui.removeCallbacks(ccTimeTick);
            ui.postDelayed(ccTimeTick, 20_000);
            svc.setChromeVisible(false);
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> refreshControlCenterBounds());
            view.postDelayed(this::refreshControlCenterBounds, 520);
            tapFeedback();
        } catch (Exception e) {
            controlCenterView = null;
            toast("Could not open Control Center");
        }
    }

    private View buildControlCenter(Context c) {
        FrameLayout root = new FrameLayout(c);
        ccRows.clear(); ccActions.clear(); ccBounds.clear();
        ccSliders.clear(); ccSliderMax.clear(); ccSliderActions.clear(); ccSliderBounds.clear();
        ccSelected = -1;

        if (backdropAmbient) {
            ImageView backdrop = new ImageView(c);
            backdrop.setImageBitmap(TvIcons.ambient(c));
            backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
            root.addView(backdrop, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            View dim = new View(c);
            dim.setBackgroundColor(0x52000000);
            root.addView(dim, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else {
            root.addView(new ArBackdropView(c), new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }

        LinearLayout cards = new LinearLayout(c);
        cards.setTag("cc-panel");
        cards.setOrientation(LinearLayout.HORIZONTAL);
        cards.setGravity(Gravity.CENTER);
        cards.setPadding(48, 48, 48, 0);
        FrameLayout.LayoutParams cardsLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, 820, Gravity.TOP);
        root.addView(cards, cardsLp);

        // ---------------- left: clock, now playing, quick actions ----------------
        LinearLayout left = ccCard(c, 0);
        cards.addView(left, ccCardLp(c, 512, 0, 12));

        TextView eyebrow = text(c, "AIR REMOTE", 18, 0xB3F5F5F7);
        eyebrow.setLetterSpacing(.2f);
        left.addView(eyebrow);
        TextView bigTime = text(c, new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date()), 116, 0xFFF5F5F7);
        bigTime.setTypeface(TvFonts.light());
        bigTime.setIncludeFontPadding(false);
        bigTime.setPadding(0, dp(c, 2), 0, 0);
        ccTimeView = bigTime;
        left.addView(bigTime);
        TextView bigDate = text(c, new SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH)
                .format(new Date()), 24, 0xB3F5F5F7);
        left.addView(bigDate);

        LinearLayout battery = new LinearLayout(c);
        battery.setOrientation(LinearLayout.HORIZONTAL);
        battery.setGravity(Gravity.CENTER_VERTICAL);
        battery.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        battery.setBackground(round(c, 0x1FFFFFFF, 22, 0x33FFFFFF));
        int level = -1;
        try {
            BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
            level = bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        } catch (Exception ignored) { }
        ImageView batteryIcon = new ImageView(c);
        batteryIcon.setImageResource(R.drawable.ic_battery);
        batteryIcon.setImageTintList(ColorStateList.valueOf(0xFFE8E0D4));
        battery.addView(batteryIcon, new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        TextView batteryText = text(c, level >= 0 ? level + "%" : "—", 18, 0xFFF5F5F7);
        batteryText.setTypeface(TvFonts.medium());
        LinearLayout.LayoutParams btp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btp.setMargins(dp(c, 8), 0, 0, 0);
        battery.addView(batteryText, btp);
        left.addView(battery, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(c, 44)));
        left.addView(new Space(c), new LinearLayout.LayoutParams(1, dp(c, 16)));

        LinearLayout now = new LinearLayout(c);
        now.setOrientation(LinearLayout.VERTICAL);
        now.setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 12));
        now.setBackground(round(c, 0x1FFFFFFF, 28, 0x33FFFFFF));
        LinearLayout nowRow = new LinearLayout(c);
        nowRow.setOrientation(LinearLayout.HORIZONTAL);
        nowRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView appArt = new ImageView(c);
        Bitmap art = targetPackage == null ? null : TvIcons.appIcon(c, targetPackage);
        if (art != null) appArt.setImageBitmap(art);
        else {
            appArt.setImageResource(R.drawable.ic_apps);
            appArt.setImageTintList(ColorStateList.valueOf(0xFFEFE7DA));
        }
        nowRow.addView(appArt, new LinearLayout.LayoutParams(dp(c, 112), dp(c, 112)));
        LinearLayout nowText = new LinearLayout(c);
        nowText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ntl = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        ntl.setMargins(dp(c, 13), 0, 0, 0);
        TextView nowTitle = text(c, targetPackage == null ? "Ready on the glasses"
                : appLabel(targetPackage), 30, 0xFFF5F5F7);
        nowTitle.setTypeface(TvFonts.medium());
        nowText.addView(nowTitle);
        TextView nowSub = text(c, appLaunched ? "Playing on the glasses"
                : "Pick an app to begin", 20, 0xB3F5F5F7);
        nowSub.setPadding(0, dp(c, 2), 0, 0);
        nowText.addView(nowSub);
        nowRow.addView(nowText, ntl);
        now.addView(nowRow);
        View progress = new View(c);
        progress.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x99FFFFFF, 0x33FFFFFF}));
        LinearLayout.LayoutParams pgl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 6));
        pgl.setMargins(0, dp(c, 14), 0, dp(c, 12));
        now.addView(progress, pgl);
        LinearLayout transport = ccButtonRow(c);
        ccRoundButton(c, transport, R.drawable.ic_back, () -> {
            RemoteAccessibility svc = RemoteAccessibility.instance;
            if (svc != null) svc.backOnDisplay(gestureDisplayId());
        });
        ccRoundButton(c, transport, R.drawable.ic_home, () -> {
            dismissControlCenter();
            showGlassesPicker();
        });
        ccRoundButton(c, transport, R.drawable.ic_close, this::dismissAll);
        now.addView(transport, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 72)));
        left.addView(now, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        left.addView(ccSection(c, "SHORTCUTS"), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 24)));
        LinearLayout shortcuts1 = ccButtonRow(c);
        ccAppTile(c, shortcuts1, R.drawable.ic_keyboard, "Keyboard", "Phone IME", () -> {
            dismissControlCenter();
            showPhoneKeyboard();
        });
        ccAppTile(c, shortcuts1, R.drawable.ic_reset, "Recenter", "Reset 3DoF anchor",
                this::recenterSpatial);
        left.addView(shortcuts1, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 72)));
        LinearLayout shortcuts2 = ccButtonRow(c);
        ccAppTile(c, shortcuts2, R.drawable.ic_back, "Back", "Glasses app", () -> {
            RemoteAccessibility svc = RemoteAccessibility.instance;
            if (svc != null) svc.backOnDisplay(gestureDisplayId());
        });
        ccAppTile(c, shortcuts2, R.drawable.ic_head, "Mode: " + spatialModeLabel(),
                spatialModeSub(), this::cycleSpatialModeFromCc);
        left.addView(shortcuts2, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 72)));
        LinearLayout shortcuts3 = ccButtonRow(c);
        ccAppTile(c, shortcuts3, R.drawable.ic_notification, "Notifications",
                notificationsEnabled() ? "On · while watching" : "Grant access",
                this::openNotificationAccess);
        ccAppTile(c, shortcuts3, R.drawable.ic_window_full, "Mirror on exit",
                mirrorOnExit ? "On · phone mirrors" : "Off · stay on glasses",
                this::toggleMirrorOnExit);
        left.addView(shortcuts3, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 72)));
        left.addView(new Space(c), new LinearLayout.LayoutParams(1, 0, 1f));

        LinearLayout notifications = new LinearLayout(c);
        notifications.setOrientation(LinearLayout.HORIZONTAL);
        notifications.setGravity(Gravity.CENTER_VERTICAL);
        notifications.setPadding(dp(c, 14), 0, dp(c, 12), 0);
        notifications.setBackground(round(c, 0x1FFFFFFF, 24, 0x2EFFFFFF));
        ImageView noteIcon = new ImageView(c);
        noteIcon.setImageResource(R.drawable.ic_all_apps);
        noteIcon.setImageTintList(ColorStateList.valueOf(0xFFF0E8DC));
        notifications.addView(noteIcon, new LinearLayout.LayoutParams(dp(c, 32), dp(c, 32)));
        TextView noteTitle = text(c, (allApps == null ? 0 : allApps.size()) + " apps", 22, 0xFFF5F5F7);
        noteTitle.setTypeface(TvFonts.medium());
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nlp.setMargins(dp(c, 10), 0, 0, 0);
        notifications.addView(noteTitle, nlp);
        TextView chev = text(c, "❯", 24, 0xB3F5F5F7);
        notifications.addView(chev);
        LinearLayout.LayoutParams notifLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 64));
        notifLp.setMargins(0, 0, 0, 0);
        left.addView(notifications, notifLp);
        attachHover(notifications, () -> { dismissControlCenter(); showAllApps(); });
        ccRows.add(notifications);
        ccActions.add(() -> { dismissControlCenter(); showAllApps(); });

        // ---------------- middle: quick toggles, functions, levels ----------------
        LinearLayout mid = ccCard(c, 70);
        cards.addView(mid, ccCardLp(c, 576, 12, 12));
        TextView midTop = text(c, "CONTROL CENTER", 18, 0xB3F5F5F7);
        midTop.setLetterSpacing(.18f);
        mid.addView(midTop);

        LinearLayout quick = new LinearLayout(c);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        mid.addView(quick, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 128)));
        ccQuickTile(c, quick, R.drawable.ic_brightness, "Display", 0xFF0A84FF, true,
                () -> {
                    int next = HardwareController.getBrightnessPercent() >= 90 ? 60
                            : HardwareController.getBrightnessPercent() >= 70 ? 85 : 100;
                    HardwareController.setBrightness(next);
                    toast("Brightness " + next + "%");
                });
        ccQuickTile(c, quick, R.drawable.ic_volume, "Sound", 0xFF0A84FF, true,
                () -> { toggleMute(); });
        ccQuickTile(c, quick, R.drawable.ic_window_full, "Window", 0xFF0A84FF, true,
                () -> {
                    currentWindow = (currentWindow + 1) % 4;
                    applyWindowPreset(currentWindow);
                });
        ccQuickTile(c, quick, R.drawable.ic_head, spatialModeLabel(), 0xFF0A84FF,
                spatialMode != SPATIAL_NORMAL, this::cycleSpatialModeFromCc);

        mid.addView(new Space(c), new LinearLayout.LayoutParams(1, 18));
        mid.addView(ccSection(c, "APPS"), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 24)));
        LinearLayout row1 = ccButtonRow(c);
        ccAppTile(c, row1, R.drawable.ic_apps, "Apps", targetPackage == null
                ? "Switch app" : appLabel(targetPackage) + " · running",
                () -> { dismissControlCenter(); showGlassesPicker(); });
        ccAppTile(c, row1, R.drawable.ic_all_apps, "All apps",
                (allApps == null ? 0 : allApps.size()) + " installed",
                () -> { dismissControlCenter(); showAllApps(); });
        mid.addView(row1, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 72)));

        LinearLayout row2 = ccButtonRow(c);
        ccAppTile(c, row2, R.drawable.ic_pc_stream, "PC Stream", "Moonlight / Steam Link",
                this::launchPcStream);
        ccAppTile(c, row2, R.drawable.ic_brightness, "Screen", panelOff ? "Off · tap phone" : "Panel on",
                this::togglePanelOff);
        mid.addView(row2, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 72)));

        LinearLayout row3 = ccButtonRow(c);
        ccAppTile(c, row3, R.drawable.ic_reset, "120 Hz", panel120 ? "Smooth" : "Standard",
                this::togglePanel120);
        ccAppTile(c, row3, R.drawable.ic_color, "HDR", panelHdr ? "High dynamic" : "SDR",
                this::togglePanelHdr);
        mid.addView(row3, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 72)));

        LinearLayout row4 = ccButtonRow(c);
        ccAppTile(c, row4, R.drawable.ic_backdrop, "Backdrop",
                backdropAmbient ? "Ambient" : "AR grid", this::toggleBackdrop);
        ccAppTile(c, row4, R.drawable.ic_reset, "Recenter", "Reset 3DoF anchor",
                this::recenterSpatial);
        mid.addView(row4, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 72)));

        mid.addView(new Space(c), new LinearLayout.LayoutParams(1, 10));
        mid.addView(ccSection(c, "LEVELS"), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 24)));
        ccBigSlider(c, mid, R.drawable.ic_brightness, "Brightness", 100,
                HardwareController.getBrightnessPercent(), v -> HardwareController.setBrightness(v));
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        int vmax = am == null ? 15 : Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int vcur = am == null ? 0 : am.getStreamVolume(AudioManager.STREAM_MUSIC);
        ccBigSlider(c, mid, R.drawable.ic_volume, "Volume", vmax, vcur, v -> {
            AudioManager a = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (a != null) a.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
        });

        TextView hint = text(c, "Hold 3 fingers: recenter   ·   Hold 2 fingers: home", 18, 0x99F5F5F7);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(c, 2), 0, 0);
        mid.addView(hint, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 24)));

        // ---------------- right: live app preview ----------------
        FrameLayout right = new FrameLayout(c);
        right.setBackgroundColor(0xFF0B0B0C);
        right.setClipToOutline(true);
        right.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 44);
            }
        });
        right.setAlpha(0f);
        right.setTranslationY(26);
        right.animate().alpha(1f).translationY(0f).setStartDelay(140).setDuration(380)
                .setInterpolator(new android.view.animation.PathInterpolator(.16f, 1f, .3f, 1f)).start();
        cards.addView(right, ccCardLp(c, 688, 12, 0));

        final boolean live = appLaunched && targetPackage != null;
        ImageView preview = new ImageView(c);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        right.addView(preview, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (live) {
            startPreview(preview);
            if (airScreen != null) {
                Bitmap first = airScreen.preview(688, 820);
                preview.setImageBitmap(first != null ? first : TvIcons.ambient(c));
            } else {
                preview.setImageBitmap(TvIcons.ambient(c));
            }
        } else {
            preview.setImageBitmap(TvIcons.ambient(c));
        }

        View previewScrim = new View(c);
        previewScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x66000000, 0x00000000, 0x00000000, 0xCC000000}));
        right.addView(previewScrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView previewSub = text(c, live ? "NOW ON GLASSES" : "READY", 18, 0xB3F5F5F7);
        previewSub.setLetterSpacing(.14f);
        FrameLayout.LayoutParams psub = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.LEFT);
        psub.setMargins(96, 96, 0, 0);
        right.addView(previewSub, psub);
        TextView previewTitle = text(c, live ? appLabel(targetPackage) : "Pick an app",
                40, 0xFFF5F5F7);
        previewTitle.setTypeface(TvFonts.semibold());
        FrameLayout.LayoutParams ptitle = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.LEFT);
        ptitle.setMargins(94, 126, 0, 0);
        right.addView(previewTitle, ptitle);

        if (live) {
            TextView play = new TextView(c);
            play.setText("▶");
            play.setTextSize(34);
            play.setTypeface(TvFonts.medium());
            play.setTextColor(0xFF111111);
            play.setGravity(Gravity.CENTER);
            play.setBackground(round(c, 0xCCFFFFFF, 40, 0x00FFFFFF));
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(80, 80, Gravity.CENTER);
            right.addView(play, plp);
        }

        FrameLayout.LayoutParams topLeft = new FrameLayout.LayoutParams(
                56, 56, Gravity.TOP | Gravity.LEFT);
        topLeft.setMargins(24, 24, 0, 0);
        View displayButton = roundIcon(c, R.drawable.ic_all_apps, () -> {
            dismissControlCenter();
            showAllApps();
        });
        right.addView(displayButton, topLeft);
        FrameLayout.LayoutParams topRight = new FrameLayout.LayoutParams(
                56, 56, Gravity.TOP | Gravity.RIGHT);
        topRight.setMargins(0, 24, 24, 0);
        View soundButton = roundIcon(c, R.drawable.ic_volume, this::toggleMute);
        right.addView(soundButton, topRight);

        ImageView homeCircle = new ImageView(c);
        homeCircle.setImageResource(R.drawable.ic_home);
        homeCircle.setImageTintList(ColorStateList.valueOf(0xFF1B1A18));
        homeCircle.setPadding(18, 18, 18, 18);
        homeCircle.setBackground(round(c, 0xFFF5F5F7, 34, 0x00FFFFFF));
        homeCircle.setClickable(true);
        homeCircle.setOnClickListener(v -> { dismissControlCenter(); showGlassesPicker(); });
        FrameLayout.LayoutParams hcl = new FrameLayout.LayoutParams(
                72, 72, Gravity.BOTTOM | Gravity.LEFT);
        hcl.setMargins(28, 0, 0, 28);
        right.addView(homeCircle, hcl);
        ccRows.add(homeCircle);
        ccActions.add(() -> { dismissControlCenter(); showGlassesPicker(); });
        attachHover(homeCircle, () -> { dismissControlCenter(); showGlassesPicker(); });

        TextView pcPill = text(c, "PC Stream  ❯", 20, 0xFFF5F5F7);
        pcPill.setTypeface(TvFonts.medium());
        pcPill.setGravity(Gravity.CENTER);
        pcPill.setPadding(20, 0, 20, 0);
        pcPill.setBackground(round(c, 0x33FFFFFF, 28, 0x4DFFFFFF));
        pcPill.setClickable(true);
        pcPill.setOnClickListener(v -> { dismissControlCenter(); launchPcStream(); });
        FrameLayout.LayoutParams pcp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, 56, Gravity.BOTTOM | Gravity.RIGHT);
        pcp.setMargins(0, 0, 28, 36);
        right.addView(pcPill, pcp);
        ccRows.add(pcPill);
        ccActions.add(() -> { dismissControlCenter(); launchPcStream(); });
        attachHover(pcPill, () -> { dismissControlCenter(); launchPcStream(); });

        right.setOnClickListener(v -> {
            if (live) {
                startPreview(preview);
                preview.animate().scaleX(1.04f).scaleY(1.04f).alpha(0.15f)
                        .setDuration(220).start();
                ui.postDelayed(this::dismissControlCenter, 90);
            } else {
                dismissControlCenter();
                showAllApps();
            }
        });
        ccRows.add(right);
        ccActions.add(() -> {
            if (live) {
                startPreview(preview);
                preview.animate().scaleX(1.04f).scaleY(1.04f).alpha(0.15f)
                        .setDuration(220).start();
                ui.postDelayed(this::dismissControlCenter, 90);
            } else {
                dismissControlCenter();
                showAllApps();
            }
        });

        // ---------------- close ----------------
        TextView close = new TextView(c);
        close.setText("✕");
        close.setTextSize(20);
        close.setTypeface(TvFonts.medium());
        close.setGravity(Gravity.CENTER);
        close.setTextColor(0xFFF3ECE1);
        close.setBackground(round(c, 0x33FFFFFF, 28, 0x44FFFFFF));
        close.setClickable(true);
        final boolean[] armed = {false};
        close.setOnClickListener(v -> {
            if (!armed[0]) {
                armed[0] = true;
                close.setBackground(round(c, 0x66C94B4B, 28, 0x99FF8A8A));
                toast("Tap ✕ again to close");
                tapFeedback();
                ui.postDelayed(() -> {
                    if (armed[0]) {
                        armed[0] = false;
                        close.setBackground(round(c, 0x33FFFFFF, 28, 0x44FFFFFF));
                    }
                }, 2600);
            } else {
                armed[0] = false;
                dismissAll();
            }
        });
        FrameLayout.LayoutParams closeLp = new FrameLayout.LayoutParams(
                dp(c, 60), dp(c, 60), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        closeLp.setMargins(0, 0, 0, dp(c, 18));
        root.addView(close, closeLp);
        ccRows.add(close);
        ccActions.add(close::performClick);
        attachHover(close, close::performClick);

        ccCursorView = null;
        return root;
    }

    private LinearLayout ccCard(Context c, int delay) {
        GlassCardLayout card = new GlassCardLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(40, 40, 40, 36);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xB85E5C59, 0xB8403E3B});
        bg.setCornerRadius(44);
        bg.setStroke(1, 0x44FFFFFF);
        card.setBackground(bg);
        card.setElevation(dp(c, 22));
        card.setAlpha(0f);
        card.setTranslationY(dp(c, 26));
        card.animate().alpha(1f).translationY(0f).setStartDelay(delay)
                .setDuration(360)
                .setInterpolator(new android.view.animation.PathInterpolator(.16f, 1f, .3f, 1f))
                .start();
        return card;
    }

    private LinearLayout.LayoutParams ccCardLp(Context c, int width, int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, 820);
        lp.setMargins(left, 0, right, 0);
        return lp;
    }

    private void ccQuickTile(Context c, LinearLayout row, int iconRes, String label,
                             int accent, boolean active, Runnable action) {
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        GradientDrawable idle = round(c, 0x00FFFFFF, 24, 0x00FFFFFF);
        GradientDrawable hover = round(c, 0x22FFFFFF, 24, 0x33FFFFFF);
        wrap.setBackground(idle);
        wrap.setPadding(0, dp(c, 6), 0, dp(c, 2));
        LinearLayout circle = new LinearLayout(c);
        circle.setGravity(Gravity.CENTER);
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(active ? accent : 0x2EFFFFFF);
        circle.setBackground(shape);
        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
        circle.addView(icon, new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40)));
        wrap.addView(circle, new LinearLayout.LayoutParams(dp(c, 92), dp(c, 92)));
        TextView name = text(c, label, 18, 0xB3F5F5F7);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(c, 8), 0, 0);
        wrap.addView(name);
        wrap.setOnClickListener(v -> { tapFeedback(); action.run(); });
        wrap.setTag(R.id.cc_idle, idle);
        wrap.setTag(R.id.cc_hover, hover);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(dp(c, 6), 0, dp(c, 6), 0);
        row.addView(wrap, lp);
        ccRows.add(wrap);
        ccActions.add(action);
    }

    private void ccRoundButton(Context c, LinearLayout row, int iconRes, Runnable action) {
        LinearLayout button = new LinearLayout(c);
        button.setGravity(Gravity.CENTER);
        GradientDrawable idle = round(c, 0x1FFFFFFF, 22, 0x33FFFFFF);
        GradientDrawable hover = round(c, 0x44FFFFFF, 22, 0x66FFFFFF);
        button.setBackground(idle);
        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(0xFFFCF7EE));
        button.addView(icon, new LinearLayout.LayoutParams(dp(c, 28), dp(c, 28)));
        button.setOnClickListener(v -> { tapFeedback(); action.run(); });
        button.setTag(R.id.cc_idle, idle);
        button.setTag(R.id.cc_hover, hover);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 64),
                LinearLayout.LayoutParams.MATCH_PARENT);
        lp.setMargins(dp(c, 8), 0, dp(c, 8), 0);
        row.addView(button, lp);
        ccRows.add(button);
        ccActions.add(action);
    }

    private void ccBigSlider(Context c, LinearLayout card, int iconRes, String label,
                             int max, int initial, CcSliderAction action) {
        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(0xFFEDE5D9));
        top.addView(icon, new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24)));
        TextView name = text(c, label, 24, 0xFFF5F5F7);
        name.setTypeface(TvFonts.medium());
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        np.setMargins(dp(c, 9), 0, 0, 0);
        top.addView(name, np);
        TextView value = text(c, Math.round(initial * 100f / Math.max(1, max)) + "%", 40,
                0xFFF5F5F7);
        value.setTypeface(TvFonts.light());
        value.setGravity(Gravity.RIGHT);
        top.addView(value);
        card.addView(top, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 36)));
        SeekBar bar = new SeekBar(c);
        bar.setMax(max);
        bar.setProgress(initial);
        bar.setProgressDrawable(c.getDrawable(R.drawable.slider_track));
        bar.setThumb(c.getDrawable(R.drawable.slider_thumb));
        bar.setSplitTrack(false);
        bar.setPadding(0, dp(c, 4), 0, dp(c, 4));
        bar.setMinimumHeight(dp(c, 34));
        bar.setBackground(null);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                value.setText(Math.round(progress * 100f / Math.max(1, max)) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        card.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 36)));
        ccSliders.add(bar);
        ccSliderMax.add(max);
        ccSliderActions.add(action);
    }

    private View roundIcon(Context c, int iconRes, Runnable action) {
        FrameLayout button = new FrameLayout(c);
        GradientDrawable idle = round(c, 0x33FFFFFF, 24, 0x4DFFFFFF);
        GradientDrawable hover = round(c, 0x55FFFFFF, 24, 0x77FFFFFF);
        button.setBackground(idle);
        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(0xFFFCF7EE));
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(c, 20), dp(c, 20),
                Gravity.CENTER);
        button.addView(icon, ilp);
        button.setClickable(true);
        button.setOnClickListener(v -> { tapFeedback(); action.run(); });
        button.setTag(R.id.cc_idle, idle);
        button.setTag(R.id.cc_hover, hover);
        ccRows.add(button);
        ccActions.add(action);
        return button;
    }

    private TextView roundGlyph(Context c, String glyph, Runnable action) {
        TextView button = new TextView(c);
        button.setText(glyph);
        button.setTextSize(18);
        button.setTypeface(TvFonts.medium());
        button.setGravity(Gravity.CENTER);
        button.setTextColor(0xFFFCF7EE);
        button.setBackground(round(c, 0x33FFFFFF, 24, 0x4DFFFFFF));
        button.setClickable(true);
        button.setOnClickListener(v -> { tapFeedback(); action.run(); });
        ccRows.add(button);
        ccActions.add(action);
        attachHover(button, action);
        return button;
    }

    private void attachHover(View view, Runnable action) {
        GradientDrawable idle = round(view.getContext(), 0x00FFFFFF, 20, 0x00FFFFFF);
        GradientDrawable hover = round(view.getContext(), 0x22FFFFFF, 20, 0x33FFFFFF);
        view.setTag(R.id.cc_idle, view.getBackground());
        view.setTag(R.id.cc_hover, hover);
    }

    private void toggleMute() {
        AudioManager manager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (manager == null) return;
        int now = manager.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (now > 0) {
            volumeBeforeMute = now;
            manager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
            toast("Muted");
        } else {
            int restore = volumeBeforeMute > 0 ? volumeBeforeMute : 5;
            manager.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0);
            toast("Volume restored");
        }
    }

    private static final class LandscapeView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String label = "Air Remote";
        private String sub = "NOW ON GLASSES";

        LandscapeView(Context c) { super(c); }

        void setLabel(String value) { label = value == null ? "Air Remote" : value; invalidate(); }
        void setSub(String value) { sub = value; invalidate(); }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            paint.setShader(new android.graphics.LinearGradient(0, 0, 0, h,
                    new int[]{0xFF2A70D0, 0xFF1A477F, 0xFF102A4C},
                    new float[]{0f, .55f, 1f}, android.graphics.Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            paint.setColor(0x22FFFFFF);
            canvas.drawCircle(w * .78f, h * .22f, h * .10f, paint);
            Path back = new Path();
            back.moveTo(0, h * .64f);
            back.lineTo(w * .24f, h * .40f);
            back.lineTo(w * .40f, h * .56f);
            back.lineTo(w * .62f, h * .31f);
            back.lineTo(w * .88f, h * .58f);
            back.lineTo(w, h * .50f);
            back.lineTo(w, h);
            back.lineTo(0, h);
            back.close();
            paint.setColor(0xFFBFD8EE);
            canvas.drawPath(back, paint);
            Path front = new Path();
            front.moveTo(0, h * .78f);
            front.lineTo(w * .18f, h * .62f);
            front.lineTo(w * .36f, h * .74f);
            front.lineTo(w * .58f, h * .55f);
            front.lineTo(w * .80f, h * .76f);
            front.lineTo(w, h * .66f);
            front.lineTo(w, h);
            front.lineTo(0, h);
            front.close();
            paint.setColor(0xFFE9F2FA);
            canvas.drawPath(front, paint);
            paint.setShader(new android.graphics.LinearGradient(0, h * .72f, 0, h,
                    0x00000000, 0xCC07111F, android.graphics.Shader.TileMode.CLAMP));
            canvas.drawRect(0, h * .70f, w, h, paint);
            paint.setShader(null);
            TvIcons.label(canvas, sub, w * .07f, h * .16f, 14, 0xCCE7F0FA, Paint.Align.LEFT);
            TvIcons.text(canvas, label, w * .07f, h * .27f, 36, 0xFFFCF8F1,
                    Paint.Align.LEFT, true);
        }
    }

    private View buildControlCenterLegacy(Context c) {
        FrameLayout root = new FrameLayout(c);
        if (!appLaunched) {
            root.addView(new ArBackdropView(c), new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            View dim = new View(c);
            dim.setBackgroundColor(0x33000000);
            root.addView(dim, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        }
        LinearLayout clockCard = new LinearLayout(c);
        clockCard.setOrientation(LinearLayout.VERTICAL);
        clockCard.setPadding(dp(c, 34), dp(c, 30), dp(c, 34), dp(c, 30));
        GradientDrawable clockBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xD94A433A, 0xD9241F1B});
        clockBg.setCornerRadius(dp(c, 38));
        clockBg.setStroke(Math.max(1, dp(c, 1)), 0x4DFFFFFF);
        clockCard.setBackground(clockBg);
        TextView eyebrow = text(c, "AIR REMOTE", 20, 0xCCE8DECF);
        eyebrow.setLetterSpacing(.18f);
        clockCard.addView(eyebrow);
        TextView bigTime = text(c, new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date()), 112, 0xFFFBF7F0);
        bigTime.setTypeface(TvFonts.light());
        bigTime.setIncludeFontPadding(false);
        bigTime.setPadding(0, dp(c, 8), 0, 0);
        ccTimeView = bigTime;
        clockCard.addView(bigTime);
        TextView bigDate = text(c, new SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH)
                .format(new Date()), 24, 0xFFDDD3C5);
        bigDate.setPadding(0, dp(c, 2), 0, 0);
        clockCard.addView(bigDate);
        TextView nowText = text(c, targetPackage == null ? "Ready on the glasses"
                        : "Now playing  ·  " + appLabel(targetPackage),
                22, 0xFFEFE7DB);
        nowText.setPadding(0, dp(c, 20), 0, 0);
        clockCard.addView(nowText);
        FrameLayout.LayoutParams clockLp = new FrameLayout.LayoutParams(
                dp(c, 520), dp(c, 330), Gravity.TOP | Gravity.LEFT);
        clockLp.setMargins(dp(c, 90), dp(c, 140), 0, 0);
        root.addView(clockCard, clockLp);

        LinearLayout panel = new LinearLayout(c);
        panel.setTag("cc-panel");
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(c, 28), dp(c, 26), dp(c, 28), dp(c, 24));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xE64C453C, 0xE624201C});
        bg.setCornerRadius(dp(c, 34));
        bg.setStroke(Math.max(1, dp(c, 1)), 0x4DFFFFFF);
        panel.setBackground(bg);
        panel.setElevation(dp(c, 30));
        panel.setAlpha(0f);
        panel.setTranslationX(dp(c, 26));
        panel.setScaleX(.97f);
        panel.setScaleY(.97f);

        int battery = -1;
        try {
            BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
            battery = bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        } catch (Exception ignored) { }

        LinearLayout header = new LinearLayout(c);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.TOP);
        LinearLayout titleBlock = new LinearLayout(c);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        TextView time = text(c, new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()),
                42, 0xFFF7F9FC);
        ccTimeView = time;
        time.setTypeface(TvFonts.light());
        time.setIncludeFontPadding(false);
        TextView context = text(c, "CONTROL CENTER  ·  "
                        + new SimpleDateFormat("EEE d MMM", Locale.ENGLISH).format(new Date()).toUpperCase(Locale.ENGLISH),
                10.5f, 0xFF9DAEBF);
        context.setLetterSpacing(.14f);
        context.setPadding(0, dp(c, 4), 0, 0);
        titleBlock.addView(time);
        titleBlock.addView(context);
        header.addView(titleBlock, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout status = new LinearLayout(c);
        status.setOrientation(LinearLayout.VERTICAL);
        status.setGravity(Gravity.END);
        LinearLayout batteryPill = new LinearLayout(c);
        batteryPill.setOrientation(LinearLayout.HORIZONTAL);
        batteryPill.setGravity(Gravity.CENTER_VERTICAL);
        batteryPill.setPadding(dp(c, 10), dp(c, 5), dp(c, 12), dp(c, 5));
        batteryPill.setBackground(round(c, 0x1AFFFFFF, 18, 0x26FFFFFF));
        ImageView batteryIcon = new ImageView(c);
        batteryIcon.setImageResource(R.drawable.ic_battery);
        batteryIcon.setImageTintList(ColorStateList.valueOf(battery >= 0 && battery < 15
                ? 0xFFFF7B7B : 0xFFC3CEDB));
        batteryPill.addView(batteryIcon, new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)));
        TextView batteryText = text(c, battery >= 0 ? battery + "%" : "—", 15, 0xFFF7F9FC);
        batteryText.setTypeface(TvFonts.medium());
        LinearLayout.LayoutParams btp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btp.setMargins(dp(c, 7), 0, 0, 0);
        batteryPill.addView(batteryText, btp);
        status.addView(batteryPill);
        TextView device = text(c, "RayNeo Air 2  ·  1920×1080", 10, 0xFF9DAEBF);
        device.setGravity(Gravity.END);
        device.setPadding(0, dp(c, 8), 0, 0);
        status.addView(device);
        header.addView(status);
        panel.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 74)));

        ccRows.clear(); ccActions.clear(); ccBounds.clear();
        ccSliders.clear(); ccSliderMax.clear(); ccSliderActions.clear(); ccSliderBounds.clear();

        TextView appsLabel = ccSection(c, "APPS");
        appsLabel.setPadding(0, dp(c, 16), 0, dp(c, 6));
        panel.addView(appsLabel);
        String currentApp = "Switch app";
        if (targetPackage != null) {
            try {
                PackageManager pm = getPackageManager();
                currentApp = pm.getApplicationLabel(pm.getApplicationInfo(targetPackage, 0)).toString();
            } catch (Exception ignored) { }
        }
        int appCount = allApps == null ? 0 : allApps.size();
        LinearLayout appsRow = new LinearLayout(c);
        appsRow.setOrientation(LinearLayout.HORIZONTAL);
        ccAppTile(c, appsRow, R.drawable.ic_apps, "Apps", targetPackage != null ? currentApp + " · running" : "Switch app",
                () -> { dismissControlCenter(); showGlassesPicker(); });
        ccAppTile(c, appsRow, R.drawable.ic_all_apps, "All apps", appCount > 0 ? appCount + " installed" : "Every installed app",
                () -> { dismissControlCenter(); showAllApps(); });
        panel.addView(appsRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 62)));

        LinearLayout modules = new LinearLayout(c);
        modules.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams modulesLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 186));
        modulesLp.setMargins(0, dp(c, 16), 0, 0);
        panel.addView(modules, modulesLp);

        LinearLayout display = ccModule(c, "DISPLAY");
        ccSlider(c, display, R.drawable.ic_brightness, "Brightness", 100,
                HardwareController.getBrightnessPercent(),
                value -> HardwareController.setBrightness(value));
        TextView displayCaption = text(c, "Glasses panel · live", 10, 0xFF8FA2B4);
        displayCaption.setPadding(dp(c, 2), 0, 0, dp(c, 5));
        display.addView(displayCaption);
        LinearLayout colorRow = ccButtonRow(c);
        ccButtonH(c, colorRow, R.drawable.ic_color, "Color", this::showColorMenu, 38);
        ccButtonH(c, colorRow, R.drawable.ic_reset, "Reset", () -> {
            HardwareController.setBrightness(100);
            HardwareController.setColorTemperature(50);
            colorTemp = 50;
            overlayDim = 0f;
            if (!ccSliders.isEmpty()) ccSliders.get(0).setProgress(100, true);
            RemoteAccessibility svc = RemoteAccessibility.instance;
            if (svc != null) { svc.setDim(0f); svc.setTint(0); }
            toast("Glasses display reset");
        }, 38);
        display.addView(colorRow);
        LinearLayout.LayoutParams displayLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        displayLp.setMargins(0, 0, dp(c, 7), 0);
        modules.addView(display, displayLp);

        LinearLayout audio = ccModule(c, "SOUND");
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        int vmax = am == null ? 15 : Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int vcur = am == null ? 0 : am.getStreamVolume(AudioManager.STREAM_MUSIC);
        ccSlider(c, audio, R.drawable.ic_volume, "Volume", vmax, vcur, value -> {
            AudioManager manager = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (manager != null) manager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
        });
        TextView audioCaption = text(c, "Media · route best effort", 10, 0xFF8FA2B4);
        audioCaption.setPadding(dp(c, 2), 0, 0, dp(c, 5));
        audio.addView(audioCaption);
        LinearLayout audioRow = ccButtonRow(c);
        ccButtonH(c, audioRow, R.drawable.ic_mute, "Mute", () -> {
            AudioManager manager = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (manager == null) return;
            int now = manager.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (now > 0) {
                volumeBeforeMute = now;
                manager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
                if (ccSliders.size() > 1) ccSliders.get(1).setProgress(0, true);
                toast("Muted");
            } else {
                int restore = volumeBeforeMute > 0 ? volumeBeforeMute : Math.max(1, vmax / 2);
                manager.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0);
                if (ccSliders.size() > 1) ccSliders.get(1).setProgress(restore, true);
                toast("Unmuted");
            }
        }, 38);
        ccButtonH(c, audioRow, R.drawable.ic_output, "Output", () -> {
            AudioRouteHelper.prefer(this);
            toast("Audio: " + AudioRouteHelper.describe(this));
        }, 38);
        audio.addView(audioRow);
        LinearLayout.LayoutParams audioLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        audioLp.setMargins(dp(c, 7), 0, 0, 0);
        modules.addView(audio, audioLp);

        LinearLayout window = ccModule(c, "WINDOW");
        LinearLayout windowRow = ccButtonRow(c);
        windowRow.setPadding(0, dp(c, 4), 0, 0);
        ccButtonH(c, windowRow, R.drawable.ic_window_left, "Left", () -> applyWindowPreset(0), 40);
        ccButtonH(c, windowRow, R.drawable.ic_window_right, "Right", () -> applyWindowPreset(1), 40);
        ccButtonH(c, windowRow, R.drawable.ic_window_full, "Full", () -> applyWindowPreset(2), 40);
        ccButtonH(c, windowRow, R.drawable.ic_window_left, "Phone", () -> applyWindowPreset(3), 40);
        window.addView(windowRow);
        LinearLayout.LayoutParams windowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 84));
        windowLp.setMargins(0, dp(c, 14), 0, 0);
        panel.addView(window, windowLp);

        TextView systemLabel = ccSection(c, "SYSTEM");
        systemLabel.setPadding(0, dp(c, 14), 0, dp(c, 4));
        panel.addView(systemLabel);
        LinearLayout systemRow = ccButtonRow(c);
        ccButtonH(c, systemRow, R.drawable.ic_keyboard, "Keyboard", () -> {
            dismissControlCenter();
            showPhoneKeyboard();
        }, 54);
        ccButtonH(c, systemRow, R.drawable.ic_back, "Back", () -> {
            RemoteAccessibility svc = RemoteAccessibility.instance;
            if (svc != null && glasses != null) {
                svc.backOnDisplay(gestureDisplayId());
            }
            dismissControlCenter();
        }, 54);
        ccButtonH(c, systemRow, R.drawable.ic_home, "Home",
                () -> { dismissControlCenter(); showGlassesPicker(); }, 54);
        ccButtonH(c, systemRow, R.drawable.ic_touch, "Touch", () -> {
            dismissControlCenter();
            if (pad != null) pad.applyMode(true);
            toast("Touch mode · two-finger double-tap to return");
        }, 54);
        panel.addView(systemRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 54)));

        LinearLayout headRow = ccButtonRow(c);
        ccButtonH(c, headRow, R.drawable.ic_head,
                "Mode: " + spatialModeLabel(), this::cycleSpatialModeFromCc, 44);
        ccButtonH(c, headRow, R.drawable.ic_reset, "Recenter", () -> {
            HardwareController.recenterHead();
            resetHeadBaseline();
            toast("Head recentered");
        }, 44);
        panel.addView(headRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 54)));

        Space spacer = new Space(c);
        panel.addView(spacer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        addCloseFooter(c, panel);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(c, 571), dp(c, 703), Gravity.TOP | Gravity.RIGHT);
        lp.setMargins(0, dp(c, 54), dp(c, 30), 0);
        root.addView(panel, lp);
        ccCursorView = null;
        root.post(() -> panel.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                .setDuration(340)
                .setInterpolator(new android.view.animation.PathInterpolator(.16f, 1f, .3f, 1f))
                .start());
        return root;
    }

    private void showColorMenu() {
        RemoteAccessibility svc = RemoteAccessibility.instance;
        if (svc == null || glasses == null) return;
        colorTemp = HardwareController.getColorTemperature();
        dismissControlCenter();
        try {
            Context displayContext = createDisplayContext(glasses);
            View view = buildColorMenu(displayContext);
            if (airScreen == null) ensureAirScreen();
            if (airScreen == null) return;
            ccReturnToPicker = glassesPicker != null;
            airScreen.showUi(view);
            controlCenterView = view;
            colorMenu = true;
            svc.setChromeVisible(false);
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> refreshControlCenterBounds());
            view.postDelayed(this::refreshControlCenterBounds, 400);
            tapFeedback();
        } catch (Exception e) {
            controlCenterView = null;
            toast("Could not open Color");
        }
    }

    private View buildColorMenu(Context c) {
        FrameLayout root = new FrameLayout(c);
        LinearLayout panel = new LinearLayout(c);
        panel.setTag("cc-panel");
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(c, 28), dp(c, 26), dp(c, 28), dp(c, 24));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xDD0A0F17);
        bg.setCornerRadius(dp(c, 30));
        bg.setStroke(Math.max(1, dp(c, 1)), 0x3DFFFFFF);
        panel.setBackground(bg);
        panel.setElevation(dp(c, 30));
        panel.setAlpha(0f);
        panel.setTranslationX(dp(c, 26));
        panel.setScaleX(.97f);
        panel.setScaleY(.97f);

        ccRows.clear(); ccActions.clear(); ccBounds.clear();
        ccSliders.clear(); ccSliderMax.clear(); ccSliderActions.clear(); ccSliderBounds.clear();

        LinearLayout header = new LinearLayout(c);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleBlock = new LinearLayout(c);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(c, "Color", 38, 0xFFF7F9FC);
        title.setTypeface(TvFonts.light());
        title.setIncludeFontPadding(false);
        TextView sub = text(c, "GLASSES PANEL · TEMPERATURE", 10.5f, 0xFF9DAEBF);
        sub.setLetterSpacing(.14f);
        sub.setPadding(0, dp(c, 4), 0, 0);
        titleBlock.addView(title);
        titleBlock.addView(sub);
        header.addView(titleBlock, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout back = new LinearLayout(c);
        back.setGravity(Gravity.CENTER);
        GradientDrawable backIdle = round(c, 0x14FFFFFF, 22, 0x2EFFFFFF);
        GradientDrawable backHover = round(c, 0x2EFFFFFF, 22, 0x66FFFFFF);
        back.setBackground(backIdle);
        ImageView backIcon = new ImageView(c);
        backIcon.setImageResource(R.drawable.ic_back);
        backIcon.setImageTintList(ColorStateList.valueOf(0xFFF7F9FC));
        back.addView(backIcon, new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)));
        back.setClickable(true);
        back.setFocusable(true);
        back.setOnClickListener(v -> { tapFeedback(); dismissControlCenter(); showControlCenter(); });
        back.setTag(R.id.cc_idle, backIdle);
        back.setTag(R.id.cc_hover, backHover);
        ccRows.add(back);
        ccActions.add(() -> { dismissControlCenter(); showControlCenter(); });
        header.addView(back, new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        panel.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 70)));

        LinearLayout valueRow = new LinearLayout(c);
        valueRow.setOrientation(LinearLayout.HORIZONTAL);
        valueRow.setGravity(Gravity.BOTTOM);
        LinearLayout valueLabels = new LinearLayout(c);
        valueLabels.setOrientation(LinearLayout.VERTICAL);
        TextView warmth = text(c, "WARMTH", 10.5f, 0xFF9DAEBF);
        warmth.setLetterSpacing(.16f);
        valueLabels.addView(warmth);
        TextView help = text(c, "Cool to warm · live panel", 10, 0xFF8FA2B4);
        help.setPadding(0, dp(c, 3), 0, 0);
        valueLabels.addView(help);
        valueRow.addView(valueLabels, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = text(c, colorTemp + "%", 36, 0xFFF7F9FC);
        value.setTypeface(TvFonts.light());
        value.setIncludeFontPadding(false);
        valueRow.addView(value);
        LinearLayout.LayoutParams valueRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 56));
        valueRowLp.setMargins(0, dp(c, 18), 0, 0);
        panel.addView(valueRow, valueRowLp);

        FrameLayout rail = new FrameLayout(c);
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF6FA8FF, 0xFFE8EDF2, 0xFFFFB46B});
        gradient.setCornerRadius(dp(c, 9));
        rail.setBackground(gradient);
        SeekBar bar = new SeekBar(c);
        bar.setMax(100);
        bar.setProgress(colorTemp);
        bar.setProgressDrawable(new ColorDrawable(Color.TRANSPARENT));
        bar.setThumb(c.getDrawable(R.drawable.slider_thumb));
        bar.setSplitTrack(false);
        bar.setPadding(0, 0, 0, 0);
        bar.setBackground(null);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                value.setText(progress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        rail.addView(bar, barLp);
        LinearLayout.LayoutParams railLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 34));
        railLp.setMargins(0, dp(c, 18), 0, 0);
        panel.addView(rail, railLp);

        LinearLayout railLabels = new LinearLayout(c);
        railLabels.setOrientation(LinearLayout.HORIZONTAL);
        TextView cool = text(c, "COOL", 9.5f, 0xFF8FA2B4);
        cool.setLetterSpacing(.14f);
        TextView warm = text(c, "WARM", 9.5f, 0xFF8FA2B4);
        warm.setLetterSpacing(.14f);
        warm.setGravity(Gravity.END);
        railLabels.addView(cool, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        railLabels.addView(warm, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        railLabels.setPadding(0, dp(c, 4), 0, 0);
        panel.addView(railLabels);

        TextView presets = text(c, "PRESETS", 10.5f, 0xFF9DAEBF);
        presets.setLetterSpacing(.16f);
        presets.setPadding(0, dp(c, 18), 0, dp(c, 6));
        panel.addView(presets);

        final TextView valueRef = value;
        final SeekBar barRef = bar;
        int[] colors = {0xFFFFB46B, 0xFFFFFFFF, 0xFF6FA8FF, 0xFFFFD9A0, 0xFFA78BFA, 0xFF5BE0A0};
        String[] names = {"Warm", "Neutral", "Cool", "Soft", "Vivid", "Eye"};
        int[] temps = {80, 50, 20, 35, 65, 30};
        final View[] dots = new View[temps.length];
        final TextView[] labels = new TextView[temps.length];
        final ImageView[] checks = new ImageView[temps.length];
        final Runnable[] refresh = new Runnable[1];
        LinearLayout swatches = new LinearLayout(c);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < temps.length; i++) {
            final int temp = temps[i];
            LinearLayout wrap = new LinearLayout(c);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setGravity(Gravity.CENTER);
            GradientDrawable wrapIdle = round(c, 0x0DFFFFFF, 16, 0x14FFFFFF);
            GradientDrawable wrapHover = round(c, 0x1FFFFFFF, 16, 0x40FFFFFF);
            wrap.setBackground(wrapIdle);
            wrap.setPadding(0, dp(c, 7), 0, dp(c, 6));
            View dot = new View(c);
            GradientDrawable oval = new GradientDrawable();
            oval.setShape(GradientDrawable.OVAL);
            oval.setColor(colors[i] == 0xFFFFFFFF ? 0xCCFFFFFF : colors[i]);
            oval.setStroke(dp(c, 1), 0x99FFFFFF);
            dot.setBackground(oval);
            FrameLayout dotBox = new FrameLayout(c);
            dotBox.addView(dot, new FrameLayout.LayoutParams(dp(c, 36), dp(c, 36), Gravity.CENTER));
            ImageView check = new ImageView(c);
            check.setImageResource(R.drawable.ic_check);
            int rgb = colors[i] == 0xFFFFFFFF ? 0xFF141A24 : 0xFF10161F;
            check.setImageTintList(ColorStateList.valueOf(rgb));
            check.setVisibility(View.INVISIBLE);
            dotBox.addView(check, new FrameLayout.LayoutParams(dp(c, 14), dp(c, 14), Gravity.CENTER));
            wrap.addView(dotBox, new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
            TextView name = text(c, names[i], 10, 0xFFC3CEDB);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, dp(c, 8), 0, 0);
            wrap.addView(name);
            wrap.setClickable(true);
            wrap.setFocusable(true);
            final int ownIndex = i;
            wrap.setOnClickListener(v -> {
                tapFeedback();
                colorTemp = temp;
                valueRef.setText(temp + "%");
                barRef.setProgress(temp, true);
                HardwareController.setColorTemperature(temp);
                if (refresh[0] != null) refresh[0].run();
            });
            wrap.setTag(R.id.cc_idle, wrapIdle);
            wrap.setTag(R.id.cc_hover, wrapHover);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(dp(c, 3), 0, dp(c, 3), 0);
            swatches.addView(wrap, lp);
            ccRows.add(wrap);
            ccActions.add(() -> {
                colorTemp = temp;
                valueRef.setText(temp + "%");
                barRef.setProgress(temp, true);
                HardwareController.setColorTemperature(temp);
                if (refresh[0] != null) refresh[0].run();
            });
            dots[i] = dot;
            labels[i] = name;
            checks[i] = check;
        }
        refresh[0] = () -> {
            int selected = nearestTemp(temps, colorTemp);
            for (int j = 0; j < dots.length; j++) {
                GradientDrawable d = new GradientDrawable();
                d.setShape(GradientDrawable.OVAL);
                int rgb = colors[j] == 0xFFFFFFFF ? 0xCCFFFFFF : colors[j];
                d.setColor(rgb);
                d.setStroke(dp(c, j == selected ? 3 : 1),
                        j == selected ? 0xFFFFFFFF : 0x99FFFFFF);
                dots[j].setBackground(d);
                dots[j].setScaleX(j == selected ? 1.12f : 1f);
                dots[j].setScaleY(j == selected ? 1.12f : 1f);
                labels[j].setTextColor(j == selected ? 0xFFF7F9FC : 0xFFC3CEDB);
                checks[j].setVisibility(j == selected ? View.VISIBLE : View.INVISIBLE);
            }
        };
        panel.addView(swatches, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 68)));
        refresh[0].run();

        ccSliders.add(bar);
        ccSliderMax.add(100);
        ccSliderActions.add(v -> {
            colorTemp = v;
            HardwareController.setColorTemperature(v);
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                valueRef.setText(progress + "%");
                if (refresh[0] != null) refresh[0].run();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(c, 571), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
        lp.setMargins(0, dp(c, 54), dp(c, 30), 0);
        root.addView(panel, lp);
        ccCursorView = null;
        root.post(() -> panel.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                .setDuration(340)
                .setInterpolator(new android.view.animation.PathInterpolator(.16f, 1f, .3f, 1f))
                .start());
        return root;
    }

    private static int nearestTemp(int[] temps, int value) {
        int best = 0;
        for (int i = 1; i < temps.length; i++) {
            if (Math.abs(temps[i] - value) < Math.abs(temps[best] - value)) best = i;
        }
        return best;
    }

    private static int indexOfTemp(int[] temps, int value) {
        for (int i = 0; i < temps.length; i++) if (temps[i] == value) return i;
        return 0;
    }

    private void applyColor() {
        RemoteAccessibility svc = RemoteAccessibility.instance;
        if (colorRgb == 0xFFFFFFFF) {
            if (airScreen != null) airScreen.setTint(0);
            if (svc != null) svc.setTint(0);
            return;
        }
        int alpha = Math.round(colorIntensity * 0.8f);
        int tint = Color.argb(alpha, Color.red(colorRgb), Color.green(colorRgb), Color.blue(colorRgb));
        if (airScreen != null) {
            airScreen.setTint(tint);
            if (svc != null) svc.setTint(0);
        } else if (svc != null) {
            svc.setTint(tint);
        }
    }

    private void startPreview(ImageView view) {
        stopPreview();
        previewTick = new Runnable() {
            @Override public void run() {
                if (controlCenterView == null || airScreen == null) return;
                Bitmap bitmap = airScreen.preview(688, 820);
                if (bitmap != null) view.setImageBitmap(bitmap);
                ui.postDelayed(this, 450);
            }
        };
        ui.postDelayed(previewTick, 80);
    }

    private void stopPreview() {
        if (previewTick != null) ui.removeCallbacks(previewTick);
        previewTick = null;
    }

    private void requestNotificationRebind() {
        try {
            android.service.notification.NotificationListenerService.requestRebind(
                    new android.content.ComponentName(this, NotificationRelay.class));
        } catch (Throwable ignored) { }
    }

    private boolean notificationsEnabled() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    "enabled_notification_listeners");
            return enabled != null && enabled.contains(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void openNotificationAccess() {
        if (notificationsEnabled()) {
            toast("Notifications are on");
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            toast("Allow Air Remote notification access");
        } catch (Throwable t) {
            toast("Open Settings → Notifications → Notification access");
        }
        dismissControlCenter();
    }

    private void showGlassNotification(NotificationCenter.Item item) {
        if (airScreen == null || panelOff) return;
        View card = buildNotificationCard(airScreen.getContext(), item);
        airScreen.showNotification(item.key, card);
        ui.postDelayed(() -> {
            if (airScreen != null) airScreen.removeNotification(item.key);
        }, 4200);
    }

    private View buildNotificationCard(Context c, NotificationCenter.Item item) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(16, 14, 16, 14);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xD946413B, 0xD926221F});
        bg.setCornerRadius(30);
        bg.setStroke(1, 0x55FFFFFF);
        card.setBackground(bg);
        card.setElevation(18);
        View accent = new View(c);
        accent.setBackground(round(c, 0xFF0A84FF, 3, 0x00000000));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(4, 64);
        alp.setMargins(0, 0, 14, 0);
        card.addView(accent, alp);
        ImageView icon = new ImageView(c);
        if (item.icon != null) icon.setImageBitmap(item.icon);
        else {
            icon.setImageResource(R.drawable.ic_notification);
            icon.setImageTintList(ColorStateList.valueOf(0xFFF5F5F7));
        }
        card.addView(icon, new LinearLayout.LayoutParams(52, 52));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        wlp.setMargins(12, 0, 0, 0);
        TextView app = text(c, item.app == null ? "" : item.app.toUpperCase(Locale.ENGLISH),
                13, 0xB3F5F5F7);
        app.setLetterSpacing(.08f);
        words.addView(app);
        if (item.title != null && !item.title.isEmpty()) {
            TextView title = text(c, item.title, 23, 0xFFF5F5F7);
            title.setTypeface(TvFonts.medium());
            title.setMaxLines(1);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(title);
        }
        if (item.text != null && !item.text.isEmpty()) {
            TextView body = text(c, item.text, 17, 0xB3F5F5F7);
            body.setMaxLines(2);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
            body.setPadding(0, 2, 0, 0);
            words.addView(body);
        }
        card.addView(words, wlp);
        TextView time = text(c, new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date(item.time)), 13, 0x99F5F5F7);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.setMargins(10, 0, 0, 0);
        card.addView(time, tlp);
        return card;
    }

    private void stopTargetApp() {
        String pkg = targetPackage != null ? targetPackage : lastLaunchedPackage;
        if (pkg != null) AirDisplayManager.forceStop(pkg);
        targetPackage = null;
        streamTarget = false;
        appLaunched = false;
        lastLaunchedPackage = null;
        getSharedPreferences("air", 0).edit().remove("lastPackage").apply();
    }

    private void togglePanelOff() {
        panelOff = !panelOff;
        resetHeadBaseline();
        HardwareController.setPanelPower(!panelOff);
        toast(panelOff ? "Panel off · tap the phone to wake" : "Panel on");
        if (pad != null) pad.invalidate();
        refreshPhoneControls();
    }

    private void togglePanel120() {
        panel120 = !panel120;
        HardwareController.setPanelFrameRate(panel120 ? 120 : 60);
        toast(panel120 ? "Panel 120 Hz" : "Panel 60 Hz");
        dismissControlCenter();
        ui.postDelayed(this::showControlCenter, 280);
    }

    private void togglePanelHdr() {
        panelHdr = !panelHdr;
        HardwareController.setPanelHdr(panelHdr);
        toast(panelHdr ? "HDR / high dynamic on" : "HDR off");
        dismissControlCenter();
        ui.postDelayed(this::showControlCenter, 280);
    }

    private void setTouchLocked(boolean locked) {
        if (pad != null) pad.cancelInput();
        resetHeadBaseline();
        touchLocked = locked;
        getSharedPreferences("air", 0).edit().putBoolean("touchLocked", locked).apply();
        if (pad != null) pad.invalidate();
        refreshPhoneControls();
        tapFeedback();
        toast(locked ? "Touch locked · 3-finger tap to unlock" : "Touch unlocked");
        showInfoHud(locked ? "Touch locked" : "Touch unlocked",
                locked ? "Three-finger tap to unlock" : "Trackpad active");
    }

    private void showInfoHud(String title, String sub) {
        if (airScreen == null) return;
        View hud = buildInfoHud(airScreen.getContext(), title, sub);
        airScreen.showHud(hud);
        statusHudToken++;
        long token = statusHudToken;
        ui.postDelayed(() -> {
            if (token == statusHudToken && airScreen != null) airScreen.hideHudAnimated();
        }, 2400);
    }

    private View buildInfoHud(Context c, String title, String sub) {
        FrameLayout root = new FrameLayout(c);
        LinearLayout pill = new LinearLayout(c);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setPadding(26, 16, 26, 16);
        pill.setBackground(round(c, 0xCC2E2B28, 32, 0x44FFFFFF));
        TextView t = text(c, title, 30, 0xFFF5F5F7);
        t.setTypeface(TvFonts.medium());
        pill.addView(t);
        TextView s = text(c, sub, 18, 0xB3F5F5F7);
        pill.addView(s);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(0, 28, 0, 0);
        root.addView(pill, lp);
        root.setClickable(false);
        root.setFocusable(false);
        return root;
    }

    private String spatialModeLabel() {
        if (spatialMode == SPATIAL_FIXED) return "Fixed";
        if (spatialMode == SPATIAL_FOLLOW) return "Follow";
        return "Normal";
    }

    private String spatialModeSub() {
        if (spatialMode == SPATIAL_FIXED) return "Anchored in space";
        if (spatialMode == SPATIAL_FOLLOW) return "Smooth stabilized";
        return "Locked to glasses";
    }

    private void startSpatialLoop() {
        if (spatialLoopRunning) return;
        spatialLoopRunning = true;
        android.view.Choreographer.getInstance().postFrameCallback(spatialFrame);
    }

    private void stopSpatialLoop() {
        if (!spatialLoopRunning) return;
        spatialLoopRunning = false;
        android.view.Choreographer.getInstance().removeFrameCallback(spatialFrame);
    }

    private void ensureHeadPointer() {
        if (spatialMode == SPATIAL_NORMAL) {
            stopSpatialLoop();
            if (airScreen != null) airScreen.resetSpatialTransform();
            return;
        }
        if (headStarted) {
            startSpatialLoop();
            return;
        }
        if (pad == null) return;
        if (!HardwareController.isConnected()) {
            if (headRetries++ < 30) ui.postDelayed(this::ensureHeadPointer, 1000);
            return;
        }
        headRetries = 0;
        resetHeadBaseline();
        boolean ok = HardwareController.startImu(null);
        headStarted = ok;
        if (ok) {
            startSpatialLoop();
        } else if (headRetries++ < 10) {
            ui.postDelayed(this::ensureHeadPointer, 1500);
        }
    }

    private void cycleSpatialMode() {
        setSpatialMode((spatialMode + 1) % 3, false);
    }

    private void cycleSpatialModeFromCc() {
        setSpatialMode((spatialMode + 1) % 3, true);
    }

    private void setSpatialMode(int mode, boolean reopenCc) {
        spatialMode = mode;
        getSharedPreferences("air", 0).edit().putInt("spatialMode", spatialMode).apply();
        if (glassesPicker instanceof TvHomeView) {
            ((TvHomeView) glassesPicker).setSpatialState(spatialModeLabel(), spatialMode != SPATIAL_NORMAL);
        }
        tapFeedback();
        if (spatialMode == SPATIAL_NORMAL) {
            stopSpatialLoop();
            HardwareController.stopImu();
            headStarted = false;
            resetHeadBaseline();
            if (airScreen != null) airScreen.resetSpatialTransform();
        } else {
            resetHeadBaseline();
            if (!headStarted) {
                headRetries = 0;
                ensureHeadPointer();
            } else {
                HardwareController.recenterHead();
                startSpatialLoop();
            }
        }
        showInfoHud("Mode: " + spatialModeLabel(), spatialModeSub());
        if (reopenCc) {
            dismissControlCenter();
            ui.postDelayed(this::showControlCenter, 220);
        }
    }

    private void recenterSpatial() {
        HardwareController.recenterHead();
        resetHeadBaseline();
        tapFeedback();
        showInfoHud("Screen recentered", spatialMode == SPATIAL_NORMAL ? "Switch to Fixed or Follow to anchor" : spatialModeLabel() + " anchor updated");
    }

    private void toggleMirrorOnExit() {
        mirrorOnExit = !mirrorOnExit;
        getSharedPreferences("air", 0).edit().putBoolean("mirrorOnExit", mirrorOnExit).apply();
        tapFeedback();
        showInfoHud("Mirror on exit: " + (mirrorOnExit ? "On" : "Off"),
                mirrorOnExit ? "Phone mirrors when leaving Air Remote" : "Glasses stay on Air Remote");
        dismissControlCenter();
        ui.postDelayed(this::showControlCenter, 220);
    }

    private void resetHeadBaseline() {
        anchorValid = false;
        followValid = false;
        prevQuatValid = false;
        angVelX = angVelY = angVelZ = 0f;
    }

    private static void quatToRot9(float[] q, float[] r9) {
        float x = q[0], y = q[1], z = q[2], w = q[3];
        float xx = x * x, yy = y * y, zz = z * z;
        float xy = x * y, xz = x * z, yz = y * z;
        float wx = w * x, wy = w * y, wz = w * z;
        // Column-major 3x3 matching FXRPoseInfo.GetRotationMatrix()
        r9[0] = 1f - 2f * (yy + zz);
        r9[1] = 2f * (xy + wz);
        r9[2] = 2f * (xz - wy);
        r9[3] = 2f * (xy - wz);
        r9[4] = 1f - 2f * (xx + zz);
        r9[5] = 2f * (yz + wx);
        r9[6] = 2f * (xz + wy);
        r9[7] = 2f * (yz - wx);
        r9[8] = 1f - 2f * (xx + yy);
    }

    private static float dotCol(float[] a, int colA, float[] b, int colB) {
        int ia = colA * 3, ib = colB * 3;
        return a[ia] * b[ib] + a[ia + 1] * b[ib + 1] + a[ia + 2] * b[ib + 2];
    }

    private static void orthonormalize(float[] m) {
        // Gram-Schmidt on column-major 3x3: col0, col1, col2
        float n0 = (float) Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]);
        if (n0 > 1e-6f) { m[0] /= n0; m[1] /= n0; m[2] /= n0; }
        float d01 = m[0] * m[3] + m[1] * m[4] + m[2] * m[5];
        m[3] -= d01 * m[0]; m[4] -= d01 * m[1]; m[5] -= d01 * m[2];
        float n1 = (float) Math.sqrt(m[3] * m[3] + m[4] * m[4] + m[5] * m[5]);
        if (n1 > 1e-6f) { m[3] /= n1; m[4] /= n1; m[5] /= n1; }
        // col2 = col0 x col1
        m[6] = m[1] * m[5] - m[2] * m[4];
        m[7] = m[2] * m[3] - m[0] * m[5];
        m[8] = m[0] * m[4] - m[1] * m[3];
    }

    private void toggleBackdrop() {
        backdropAmbient = !backdropAmbient;
        getSharedPreferences("air", 0).edit().putBoolean("backdropAmbient", backdropAmbient).apply();
        toast(backdropAmbient ? "Ambient backdrop" : "AR grid backdrop");
        boolean picker = glassesPicker != null;
        boolean apps = allAppsPicker != null;
        dismissControlCenter();
        if (picker) { dismissGlassesPicker(); showGlassesPicker(); }
        else if (apps) { dismissAllAppsPicker(); showAllAppsPage(); }
        ui.postDelayed(this::showControlCenter, 300);
    }

    private void renderTvShot() {
        try {
            View home = new TvHomeView(this, APPS, backdropAmbient, this::handleTvAction);
            home.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
            home.layout(0, 0, 1920, 1080);
            Bitmap bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
            home.draw(new Canvas(bmp));
            java.io.File dir = getExternalFilesDir(null);
            java.io.File f = new java.io.File(dir, "airhome.png");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            TrackpadView padView = new TrackpadView(this);
            padView.measure(View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2670, View.MeasureSpec.EXACTLY));
            padView.layout(0, 0, 1200, 2670);
            Bitmap pb = Bitmap.createBitmap(1200, 2670, Bitmap.Config.ARGB_8888);
            padView.draw(new Canvas(pb));
            java.io.File pfile = new java.io.File(dir, "airpad.png");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(pfile)) {
                pb.compress(Bitmap.CompressFormat.PNG, 100, out);
            }

            if (allApps == null || allApps.isEmpty()) allApps = loadLaunchableApps();
            if (allApps != null && !allApps.isEmpty()) {
                int pages = Math.max(1, (allApps.size() + ALL_APPS_PAGE_SIZE - 1) / ALL_APPS_PAGE_SIZE);
                int count = Math.min(ALL_APPS_PAGE_SIZE, allApps.size());
                String[][] items = new String[count][2];
                for (int i = 0; i < count; i++) {
                    AppEntry e = allApps.get(i);
                    items[i][0] = e.label;
                    items[i][1] = e.pkg;
                }
                View apps = new TvAppsView(this, items, 0, pages, allApps.size(), backdropAmbient, this::handleTvAction);
                apps.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
                apps.layout(0, 0, 1920, 1080);
                Bitmap ab = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
                apps.draw(new Canvas(ab));
                java.io.File af = new java.io.File(dir, "airapps.png");
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(af)) {
                    ab.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
            }
            {
                android.content.res.Configuration cfg =
                        new android.content.res.Configuration(getResources().getConfiguration());
                cfg.densityDpi = 160;
                Context displayLike = createConfigurationContext(cfg);
                View cc = buildControlCenter(displayLike);
                cc.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
                cc.layout(0, 0, 1920, 1080);
                View ccPanel = cc.findViewWithTag("cc-panel");
                if (ccPanel != null) {
                    ccPanel.setAlpha(1f);
                    ccPanel.setTranslationX(0f);
                    ccPanel.setScaleX(1f);
                    ccPanel.setScaleY(1f);
                    if (ccPanel instanceof ViewGroup) {
                        ViewGroup group = (ViewGroup) ccPanel;
                        for (int gi = 0; gi < group.getChildCount(); gi++) {
                            View child = group.getChildAt(gi);
                            child.setAlpha(1f);
                            child.setTranslationY(0f);
                            child.setTranslationX(0f);
                        }
                    }
                }
                for (View row : ccRows) {
                    row.setAlpha(1f);
                    row.setTranslationY(0f);
                }
                Bitmap cb = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
                cc.draw(new Canvas(cb));
                java.io.File cf = new java.io.File(dir, "aircc.png");
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(cf)) {
                    cb.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
            }
            toast("Saved UI screenshots");
        } catch (Throwable t) {
            toast("Shot failed: " + t);
        }
    }

    private String appLabel(String pkg) {
        if (pkg == null) return "Air Remote";
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            for (String[] app : APPS) if (pkg.equals(app[1])) return app[0];
            if ("com.limelight".equals(pkg)) return "Moonlight";
            if ("com.valvesoftware.steamlink".equals(pkg)) return "Steam Link";
            return "Current app";
        }
    }

    private void updateSpatialFrame(long frameTimeNanos) {
        if (spatialMode == SPATIAL_NORMAL || panelOff || !resumed || airScreen == null) return;
        if (!HardwareController.sampleQuaternionNow(curQuat)) return;

        // Normalize quaternion
        float qn = (float) Math.sqrt(curQuat[0] * curQuat[0] + curQuat[1] * curQuat[1]
                + curQuat[2] * curQuat[2] + curQuat[3] * curQuat[3]);
        if (qn < 1e-6f) return;
        curQuat[0] /= qn; curQuat[1] /= qn; curQuat[2] /= qn; curQuat[3] /= qn;

        // Motion-to-photon forward prediction (~18ms cancels 60Hz scanout + compositor lag)
        if (prevQuatValid) {
            float dt = (frameTimeNanos - prevFrameNs) * 1e-9f;
            if (dt > 0.002f && dt < 0.1f) {
                // Ensure shortest-arc hemisphere
                float dot = prevQuat[0] * curQuat[0] + prevQuat[1] * curQuat[1]
                        + prevQuat[2] * curQuat[2] + prevQuat[3] * curQuat[3];
                float sign = dot < 0f ? -1f : 1f;
                float cx = curQuat[0] * sign, cy = curQuat[1] * sign,
                        cz = curQuat[2] * sign, cw = curQuat[3] * sign;
                // q_delta = conj(prevQuat) * curQuat
                float dx = prevQuat[3] * cx - prevQuat[0] * cw - prevQuat[1] * cz + prevQuat[2] * cy;
                float dy = prevQuat[3] * cy + prevQuat[0] * cz - prevQuat[1] * cw - prevQuat[2] * cx;
                float dz = prevQuat[3] * cz - prevQuat[0] * cy + prevQuat[1] * cx - prevQuat[2] * cw;
                float rx = 2f * dx / dt;
                float ry = 2f * dy / dt;
                float rz = 2f * dz / dt;
                // Light angular-velocity filter prevents noise spikes / overshoot on stop
                float vf = 0.55f;
                angVelX += (rx - angVelX) * vf;
                angVelY += (ry - angVelY) * vf;
                angVelZ += (rz - angVelZ) * vf;
            } else {
                angVelX = angVelY = angVelZ = 0f;
            }
        }
        System.arraycopy(curQuat, 0, prevQuat, 0, 4);
        prevQuatValid = true;
        prevFrameNs = frameTimeNanos;

        // Integrate forward by 18ms, capped at 3.5 deg so sudden stops never overcompensate
        float predictSec = 0.018f;
        float wx = angVelX * predictSec;
        float wy = angVelY * predictSec;
        float wz = angVelZ * predictSec;
        float wMag = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
        float maxStepRad = (float) Math.toRadians(3.5);
        if (wMag > maxStepRad) {
            float k = maxStepRad / wMag;
            wx *= k; wy *= k; wz *= k;
        }
        float hx = 0.5f * wx, hy = 0.5f * wy, hz = 0.5f * wz;
        // predQuat = curQuat * [hx, hy, hz, 1]
        predQuat[0] = curQuat[3] * hx + curQuat[0] + curQuat[1] * hz - curQuat[2] * hy;
        predQuat[1] = curQuat[3] * hy - curQuat[0] * hz + curQuat[1] + curQuat[2] * hx;
        predQuat[2] = curQuat[3] * hz + curQuat[0] * hy - curQuat[1] * hx + curQuat[2];
        predQuat[3] = curQuat[3] - curQuat[0] * hx - curQuat[1] * hy - curQuat[2] * hz;
        float pn = (float) Math.sqrt(predQuat[0] * predQuat[0] + predQuat[1] * predQuat[1]
                + predQuat[2] * predQuat[2] + predQuat[3] * predQuat[3]);
        if (pn > 1e-6f) {
            predQuat[0] /= pn; predQuat[1] /= pn; predQuat[2] /= pn; predQuat[3] /= pn;
        }
        quatToRot9(predQuat, curRot9);

        float[] ref;
        float scale;
        float focalPx;
        if (spatialMode == SPATIAL_FIXED) {
            if (!anchorValid) {
                System.arraycopy(curRot9, 0, anchorRot9, 0, 9);
                anchorValid = true;
            }
            ref = anchorRot9;
            scale = 0.88f;
            focalPx = 2280f;
        } else {
            if (!followValid) {
                System.arraycopy(curRot9, 0, followRot9, 0, 9);
                followValid = true;
            }
            float e02 = dotCol(followRot9, 0, curRot9, 2);
            float e12 = dotCol(followRot9, 1, curRot9, 2);
            float e22 = dotCol(followRot9, 2, curRot9, 2);
            float errYaw = (float) -Math.toDegrees(Math.atan2(e02, e22));
            float errPitch = (float) Math.toDegrees(Math.asin(Math.max(-1f, Math.min(1f, e12))));
            float mag = (float) Math.hypot(errYaw, errPitch);
            float alpha = mag < 0.6f ? 0.012f : (mag > 14f ? 0.26f : 0.15f);
            for (int i = 0; i < 9; i++) {
                followRot9[i] += (curRot9[i] - followRot9[i]) * alpha;
            }
            orthonormalize(followRot9);
            ref = followRot9;
            scale = 0.90f;
            focalPx = 2200f;
        }

        // Exact 3D relative rotation R_rel = ref^T * curRot
        float r02 = dotCol(ref, 0, curRot9, 2);
        float r12 = dotCol(ref, 1, curRot9, 2);
        float r22 = dotCol(ref, 2, curRot9, 2);
        float r10 = dotCol(ref, 1, curRot9, 0);
        float r11 = dotCol(ref, 1, curRot9, 1);

        float relYawRad = (float) -Math.atan2(r02, r22);
        float relPitchRad = (float) Math.asin(Math.max(-1f, Math.min(1f, r12)));
        float relYaw = (float) Math.toDegrees(relYawRad);
        float relPitch = (float) Math.toDegrees(relPitchRad);
        float relRoll = (float) Math.toDegrees(Math.atan2(r10, r11));

        // Hide completely when looking far away in Fixed mode so no corner stays visible
        if (spatialMode == SPATIAL_FIXED && (Math.abs(relYaw) > 62f || Math.abs(relPitch) > 46f)) {
            airScreen.setSpatialTransform(0f, 0f, 0f, 0f, 0f, scale, false);
            return;
        }

        // True pinhole optical projection: tx = -f * tan(yaw), ty = -f * tan(pitch)
        float tx = (float) (-focalPx * Math.tan(Math.max(-1.05, Math.min(1.05, relYawRad))));
        float ty = (float) (-focalPx * Math.tan(Math.max(-0.85, Math.min(0.85, relPitchRad))));
        float rotY = Math.max(-28f, Math.min(28f, relYaw * 0.42f));
        float rotX = Math.max(-22f, Math.min(22f, -relPitch * 0.42f));
        float rotZ = Math.max(-45f, Math.min(45f, relRoll));

        airScreen.setSpatialTransform(tx, ty, rotX, rotY, rotZ, scale, true);
    }

    private void showStatusHud() {
        if (airScreen == null) return;
        View hud = buildStatusHud(airScreen.getContext());
        airScreen.showHud(hud);
        statusHudToken++;
        long token = statusHudToken;
        ui.postDelayed(() -> {
            if (token == statusHudToken && airScreen != null) airScreen.hideHudAnimated();
        }, 3400);
    }

    private View buildStatusHud(Context c) {
        FrameLayout root = new FrameLayout(c);
        LinearLayout pill = new LinearLayout(c);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(22, 14, 24, 14);
        pill.setBackground(round(c, 0xCC2E2B28, 32, 0x44FFFFFF));
        Bitmap icon = targetPackage == null ? null : TvIcons.appIcon(c, targetPackage);
        ImageView art = new ImageView(c);
        if (icon != null) art.setImageBitmap(icon);
        else {
            art.setImageResource(R.drawable.ic_apps);
            art.setImageTintList(ColorStateList.valueOf(0xFFF5F5F7));
        }
        pill.addView(art, new LinearLayout.LayoutParams(44, 44));
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        wlp.setMargins(14, 0, 0, 0);
        TextView title = text(c, targetPackage == null ? "Air Remote" : appLabel(targetPackage),
                26, 0xFFF5F5F7);
        title.setTypeface(TvFonts.medium());
        words.addView(title);
        String sub = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date())
                + "  ·  " + (targetPackage == null ? "pick an app" : "on the glasses")
                + "  ·  " + spatialModeLabel();
        TextView meta = text(c, sub, 18, 0xB3F5F5F7);
        words.addView(meta);
        pill.addView(words, wlp);
        TextView nod = text(c, "NOD", 16, 0xFF0A84FF);
        nod.setTypeface(TvFonts.semibold());
        pill.addView(nod);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(0, 28, 0, 0);
        root.addView(pill, lp);
        root.setClickable(false);
        root.setFocusable(false);
        return root;
    }

    private TextView ccSection(Context c, String label) {
        TextView section = text(c, label, 18, 0xB3F5F5F7);
        section.setLetterSpacing(.09f);
        section.setTypeface(TvFonts.medium());
        return section;
    }

    private LinearLayout ccModule(Context c, String label) {
        LinearLayout module = new LinearLayout(c);
        module.setOrientation(LinearLayout.VERTICAL);
        module.setPadding(dp(c, 12), dp(c, 11), dp(c, 12), dp(c, 11));
        module.setBackground(glass(c, 0x18FFFFFF, 0x0AFFFFFF, 20, 0x1FFFFFFF));
        TextView section = ccSection(c, label);
        section.setPadding(dp(c, 2), 0, 0, dp(c, 3));
        module.addView(section);
        return module;
    }

    private LinearLayout ccButtonRow(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private LinearLayout.LayoutParams ccModuleLp(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(c, 8));
        return lp;
    }

    private void ccAppTile(Context c, LinearLayout row, int iconRes, String title,
                           String subtitle, Runnable action) {
        LinearLayout tile = new LinearLayout(c);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(c, 16), 0, dp(c, 14), 0);
        GradientDrawable idle = glass(c, 0x1FFFFFFF, 0x14FFFFFF, 22, 0x26FFFFFF);
        GradientDrawable hover = glass(c, 0x33FFFFFF, 0x22FFFFFF, 22, 0x55FFFFFF);
        tile.setBackground(idle);
        LinearLayout iconBox = new LinearLayout(c);
        iconBox.setGravity(Gravity.CENTER);
        iconBox.setBackground(round(c, 0x1FFFFFFF, 16, 0x33FFFFFF));
        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(0xFFE8FFFE));
        iconBox.addView(icon, new LinearLayout.LayoutParams(dp(c, 26), dp(c, 26)));
        tile.addView(iconBox, new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
        LinearLayout labels = new LinearLayout(c);
        labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams labelsLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        labelsLp.setMargins(dp(c, 10), 0, 0, 0);
        TextView name = text(c, title, 24, 0xFFF5F5F7);
        name.setTypeface(TvFonts.medium());
        name.setIncludeFontPadding(false);
        TextView sub = text(c, subtitle, 16, 0xB3F5F5F7);
        sub.setMaxLines(1);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(0, dp(c, 2), 0, 0);
        labels.addView(name);
        labels.addView(sub);
        tile.addView(labels, labelsLp);
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setOnClickListener(v -> { tapFeedback(); action.run(); });
        tile.setTag(R.id.cc_idle, idle);
        tile.setTag(R.id.cc_hover, hover);
        int index = row.getChildCount();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(index == 0 ? 0 : dp(c, 6), 0, index == 0 ? dp(c, 6) : 0, 0);
        row.addView(tile, lp);
        ccRows.add(tile);
        ccActions.add(action);
        tile.setAlpha(0f);
        tile.setTranslationY(dp(c, 6));
        tile.animate().alpha(1f).translationY(0f).setStartDelay(80 + index * 24).setDuration(220).start();
    }

    private void ccButton(Context c, LinearLayout row, int iconRes, String label, Runnable action) {
        ccButtonH(c, row, iconRes, label, action, 54);
    }

    private void ccButtonH(Context c, LinearLayout row, int iconRes, String label,
                           Runnable action, int heightDp) {
        LinearLayout button = new LinearLayout(c);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
        GradientDrawable idle = glass(c, 0x18FFFFFF, 0x0AFFFFFF, 14, 0x1AFFFFFF);
        GradientDrawable hover = glass(c, 0x2AFFFFFF, 0x14FFFFFF, 14, 0x40FFFFFF);
        button.setBackground(idle);
        boolean compact = heightDp < 48;
        button.setOrientation(compact ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(0xFFEAF4FF));
        button.addView(icon, new LinearLayout.LayoutParams(dp(c, compact ? 17 : 20),
                dp(c, compact ? 17 : 20)));
        TextView name = text(c, label, compact ? 11.5f : 10.5f, 0xFFE2EDF6);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(1);
        if (compact) name.setPadding(dp(c, 7), 0, 0, 0);
        button.addView(name);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(v -> { tapFeedback(); action.run(); });
        button.setTag(R.id.cc_idle, idle);
        button.setTag(R.id.cc_hover, hover);
        int index = ccRows.size();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(c, heightDp), 1f);
        lp.setMargins(dp(c, 3), 0, dp(c, 3), 0);
        row.addView(button, lp);
        ccRows.add(button);
        ccActions.add(action);
        button.setAlpha(0f);
        button.setTranslationY(dp(c, 7));
        button.animate().alpha(1f).translationY(0f)
                .setStartDelay(Math.min(240, 60 + index * 10)).setDuration(220).start();
    }

    private void ccSlider(Context c, LinearLayout module, int iconRes, String label,
                          int max, int initial, CcSliderAction action) {
        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(0xFFDCEAF5));
        top.addView(icon, new LinearLayout.LayoutParams(dp(c, 17), dp(c, 17)));
        TextView name = text(c, label, 12, 0xFFC3CEDB);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        np.setMargins(dp(c, 7), 0, 0, 0);
        top.addView(name, np);
        TextView value = text(c, Math.round(initial * 100f / Math.max(1, max)) + "%",
                26, 0xFFF7F9FC);
        value.setTypeface(TvFonts.light());
        value.setGravity(Gravity.RIGHT);
        value.setIncludeFontPadding(false);
        top.addView(value);
        module.addView(top, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 38)));
        SeekBar bar = new SeekBar(c);
        bar.setMax(max);
        bar.setProgress(initial);
        bar.setProgressDrawable(c.getDrawable(R.drawable.slider_track));
        bar.setThumb(c.getDrawable(R.drawable.slider_thumb));
        bar.setSplitTrack(false);
        bar.setPadding(0, dp(c, 6), 0, dp(c, 6));
        bar.setMinimumHeight(dp(c, 34));
        bar.setBackground(null);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                value.setText(Math.round(progress * 100f / Math.max(1, max)) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        module.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 34)));
        ccSliders.add(bar);
        ccSliderMax.add(max);
        ccSliderActions.add(action);
    }

    private void ccSwatch(Context c, LinearLayout row, int rgb, String label, Runnable action) {
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setClickable(true);
        wrap.setFocusable(true);
        GradientDrawable idle = round(c, 0x0DFFFFFF, 14, 0x14FFFFFF);
        GradientDrawable hover = round(c, 0x1FFFFFFF, 14, 0x40FFFFFF);
        wrap.setBackground(idle);
        View dot = new View(c);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(rgb == 0xFFFFFFFF ? 0x99FFFFFF : rgb);
        oval.setStroke(dp(c, 1), 0x99FFFFFF);
        dot.setBackground(oval);
        wrap.addView(dot, new LinearLayout.LayoutParams(dp(c, 34), dp(c, 34)));
        TextView name = text(c, label, 9.5f, 0xFFC3CEDB);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(c, 4), 0, 0);
        wrap.addView(name);
        wrap.setOnClickListener(v -> { tapFeedback(); action.run(); });
        wrap.setTag(R.id.cc_idle, idle);
        wrap.setTag(R.id.cc_hover, hover);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(c, 62), 1f);
        lp.setMargins(dp(c, 3), 0, dp(c, 3), 0);
        row.addView(wrap, lp);
        ccRows.add(wrap);
        ccActions.add(action);
    }

    private void addCloseFooter(Context c, LinearLayout panel) {
        final boolean[] armed = {false};
        LinearLayout close = new LinearLayout(c);
        close.setOrientation(LinearLayout.HORIZONTAL);
        close.setGravity(Gravity.CENTER_VERTICAL);
        close.setPadding(dp(c, 15), 0, dp(c, 15), 0);
        GradientDrawable idle = round(c, 0x1FFF5A5A, 18, 0x33FF5A5A);
        GradientDrawable hover = round(c, 0x2EFF5A5A, 18, 0x66FF5A5A);
        close.setBackground(idle);
        close.setClickable(true);
        close.setFocusable(true);
        ImageView icon = new ImageView(c);
        icon.setImageResource(R.drawable.ic_close);
        icon.setImageTintList(ColorStateList.valueOf(0xFFFF9A9A));
        close.addView(icon, new LinearLayout.LayoutParams(dp(c, 19), dp(c, 19)));
        TextView title = text(c, "Close Air Remote", 15, 0xFFFF9A9A);
        title.setTypeface(TvFonts.medium());
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.setMargins(dp(c, 12), 0, 0, 0);
        close.addView(title, tp);
        TextView hint = text(c, "Stops this remote", 10, 0xFFC3CEDB);
        hint.setGravity(Gravity.END);
        close.addView(hint, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        close.setOnClickListener(v -> {
            if (!armed[0]) {
                armed[0] = true;
                title.setText("Tap again to close");
                hint.setText("3 s");
                close.setBackground(hover);
                tapFeedback();
                ui.postDelayed(() -> {
                    if (armed[0]) {
                        armed[0] = false;
                        title.setText("Close Air Remote");
                        hint.setText("Stops this remote");
                        close.setBackground((Drawable) close.getTag(R.id.cc_idle));
                    }
                }, 3000);
            } else {
                tapFeedback();
                dismissAll();
            }
        });
        close.setTag(R.id.cc_idle, idle);
        close.setTag(R.id.cc_hover, hover);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 52));
        lp.setMargins(0, dp(c, 8), 0, 0);
        panel.addView(close, lp);
        ccRows.add(close);
        ccActions.add(close::performClick);
    }

    private void dismissAll() {
        dismissControlCenter();
        dismissAllAppsPicker();
        dismissGlassesPicker();
        stopTargetApp();
        dismissAirScreen();
        AirDisplayManager.stop();
        finishAndRemoveTask();
    }

    private Presentation showGlassPresentation(View view) {
        if (glasses == null) return null;
        try {
            Presentation pres = new Presentation(this, glasses);
            Window w = pres.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
                w.setDimAmount(0f);
                w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT);
                w.setGravity(Gravity.TOP | Gravity.LEFT);
            }
            pres.setContentView(view);
            pres.show();
            return pres;
        } catch (Throwable t) {
            return null;
        }
    }

    private static final class CursorView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float x = 960, y = 540;

        CursorView(Context c) {
            super(c);
            setClickable(false);
            setFocusable(false);
        }

        void set(float nx, float ny) {
            x = nx;
            y = ny;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x66000000);
            canvas.drawCircle(x, y, 17, paint);
            paint.setColor(0xFF4DA3FF);
            canvas.drawCircle(x, y, 5, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f);
            paint.setColor(0xFF4DA3FF);
            canvas.drawCircle(x, y, 13, paint);
        }
    }

    private void ensurePointerOverlay() {
        if (glasses == null) return;
        RemoteAccessibility svc = RemoteAccessibility.instance;
        long now = SystemClock.uptimeMillis();
        if ((svc == null || !svc.isOverlayReady()) && now - lastRebindAt > 15_000) {
            lastRebindAt = now;
            ui.postDelayed(() -> {
                RemoteAccessibility s2 = RemoteAccessibility.instance;
                if (s2 == null || !s2.isOverlayReady()) {
                    AccessibilityHelper.rebind(this, () -> {
                        if (pad != null) pad.applyPointer();
                    });
                }
            }, 700);
        }
    }

    private void attachCursor(CursorView cursor) {
        ccCursorView = cursor;
        cursor.setAlpha(1f);
        ui.removeCallbacks(hideCcCursor);
        ui.postDelayed(hideCcCursor, 3500);
    }

    private void refreshControlCenterBounds() {
        if (controlCenterView == null) return;
        View panel = controlCenterView.findViewWithTag("cc-panel");
        if (panel != null) {
            int[] pl = new int[2];
            panel.getLocationOnScreen(pl);
            ccPanelRect.set(pl[0], pl[1], pl[0] + panel.getWidth(), pl[1] + panel.getHeight());
        }
        ccBounds.clear();
        ccSliderBounds.clear();
        for (View v : ccRows) {
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            ccBounds.add(new int[]{loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight()});
        }
        for (SeekBar bar : ccSliders) {
            int[] loc = new int[2];
            bar.getLocationOnScreen(loc);
            ccSliderBounds.add(new int[]{loc[0], loc[1], loc[0] + bar.getWidth(), loc[1] + bar.getHeight()});
        }
        updateControlCenterHover();
    }

    private int ccSliderIndexAtPointer() {
        refreshControlCenterBounds();
        if (controlCenterView == null || pad == null) return -1;
        for (int i = 0; i < ccSliderBounds.size(); i++) {
            int[] b = ccSliderBounds.get(i);
            if (pad.cursorX >= b[0] && pad.cursorX <= b[2]
                    && pad.cursorY >= b[1] && pad.cursorY <= b[3]) {
                return i;
            }
        }
        return -1;
    }

    private boolean ccSliderDownAtPointer() {
        int index = ccSliderIndexAtPointer();
        if (index < 0) return false;
        activeSlider = index;
        setSliderFromX(index);
        return true;
    }

    private void ccSliderMove() {
        if (activeSlider >= 0) setSliderFromX(activeSlider);
    }

    private void ccSliderUp() {
        activeSlider = -1;
    }

    private void setSliderFromX(int index) {
        if (index < 0 || index >= ccSliders.size() || index >= ccSliderBounds.size()) return;
        int[] b = ccSliderBounds.get(index);
        float t = (pad.cursorX - b[0]) / Math.max(1f, b[2] - b[0]);
        t = Math.max(0f, Math.min(1f, t));
        int max = ccSliderMax.get(index);
        int value = Math.round(t * max);
        SeekBar bar = ccSliders.get(index);
        if (bar.getProgress() == value) return;
        bar.setProgress(value, true);
        CcSliderAction action = ccSliderActions.get(index);
        if (action != null) action.onChanged(value);
        hoverFeedback();
    }

    private void applyWindowPreset(int mode) {
        if (targetPackage == null) {
            toast("Launch an app first");
            return;
        }
        if (glasses == null) return;
        int displayId = AirDisplayManager.displayId();
        if (displayId <= 0) { toast("Glasses display is not ready"); return; }
        Intent intent = getPackageManager().getLaunchIntentForPackage(targetPackage);
        if (intent == null) { toast("App unavailable"); return; }
        Point s = glassesSize();
        Rect bounds;
        if (mode == 0) bounds = new Rect(0, 0, s.x / 2, s.y);
        else if (mode == 1) bounds = new Rect(s.x / 2, 0, s.x, s.y);
        else if (mode == 3) bounds = new Rect(Math.max(0, s.x / 2 - 360), 0,
                Math.min(s.x, s.x / 2 + 360), s.y);
        else bounds = new Rect(0, 0, s.x, s.y);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        try {
            ActivityOptions options = ActivityOptions.makeBasic()
                    .setLaunchDisplayId(displayId)
                    .setLaunchBounds(bounds);
            RemoteAccessibility veilSvc = RemoteAccessibility.instance;
            if (veilSvc != null) veilSvc.fadeVeil(.72f, 120);
            startActivity(intent, options.toBundle());
            ui.postDelayed(() -> {
                RemoteAccessibility s2 = RemoteAccessibility.instance;
                if (s2 != null) s2.fadeVeil(0f, 320);
            }, 900);
            dismissControlCenter();
            toast("Window " + (mode == 0 ? "left" : mode == 1 ? "right"
                    : mode == 3 ? "phone" : "full"));
        } catch (Exception e) {
            toast("Window request failed");
        }
    }

    private void updateControlCenterHover() {
        if (controlCenterView == null || pad == null) return;
        int index = -1;
        for (int i = 0; i < ccBounds.size(); i++) {
            int[] b = ccBounds.get(i);
            if (pad.cursorX >= b[0] && pad.cursorX <= b[2]
                    && pad.cursorY >= b[1] && pad.cursorY <= b[3]) {
                index = i;
                break;
            }
        }
        setCcSelected(index);
    }

    private void setCcSelected(int index) {
        if (index == ccSelected) return;
        if (ccSelected >= 0 && ccSelected < ccRows.size()) {
            View old = ccRows.get(ccSelected);
            Object idle = old.getTag(R.id.cc_idle);
            if (idle instanceof Drawable) old.setBackground((Drawable) idle);
            old.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
        }
        ccSelected = index;
        if (index >= 0 && index < ccRows.size()) {
            View row = ccRows.get(index);
            Object hover = row.getTag(R.id.cc_hover);
            if (hover instanceof Drawable) row.setBackground((Drawable) hover);
            row.animate().scaleX(1.015f).scaleY(1.015f).setDuration(120).start();
            hoverFeedback();
        }
    }

    private boolean handleControlCenterTap() {
        if (controlCenterView == null || pad == null) return false;
        int sliderIndex = ccSliderIndexAtPointer();
        if (sliderIndex >= 0) {
            setSliderFromX(sliderIndex);
            tapFeedback();
            return true;
        }
        refreshControlCenterBounds();
        for (int i = 0; i < ccBounds.size(); i++) {
            int[] b = ccBounds.get(i);
            if (pad.cursorX >= b[0] && pad.cursorX <= b[2]
                    && pad.cursorY >= b[1] && pad.cursorY <= b[3]) {
                tapFeedback();
                ccActions.get(i).run();
                return true;
            }
        }
        if (!ccPanelRect.contains((int) pad.cursorX, (int) pad.cursorY)) {
            dismissControlCenter();
        }
        return true;
    }

    private View glassesCard(Context c, String label, String pkg) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 14));
        card.setBackground(glass(c, 0x1AFFFFFF, 0x0AFFFFFF, 28, 0x2EFFFFFF));
        card.setElevation(dp(c, 4));
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription("Open " + label + " on the glasses");

        FrameLayout iconHolder = new FrameLayout(c);
        GradientDrawable holderBg = new GradientDrawable();
        holderBg.setColor(0x08FFFFFF);
        holderBg.setCornerRadius(dp(c, 22));
        iconHolder.setBackground(holderBg);
        iconHolder.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(c, 20));
            }
        });
        iconHolder.setClipToOutline(true);
        ImageView icon = new ImageView(c);
        try {
            ApplicationInfo info = c.getPackageManager().getApplicationInfo(pkg, 0);
            Drawable d = c.getPackageManager().getResourcesForApplication(info)
                    .getDrawable(info.icon, c.getTheme());
            icon.setImageDrawable(d);
        } catch (Exception ignored) {
            icon.setImageDrawable(null);
        }
        iconHolder.addView(icon, new FrameLayout.LayoutParams(dp(c, 88), dp(c, 88), Gravity.CENTER));
        card.addView(iconHolder, new LinearLayout.LayoutParams(dp(c, 88), dp(c, 88)));

        TextView name = text(c, label, 24, 0xFFF7F9FC);
        name.setTypeface(TvFonts.medium());
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(c, 12), 0, 0);
        card.addView(name);
        card.setOnClickListener(v -> launchApp(label, pkg));
        return card;
    }

    private TextView text(Context c, String value, float size, int color) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(TvFonts.regular());
        return t;
    }

    private GradientDrawable round(Context c, int color, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 1), strokeColor);
        return g;
    }

    private GradientDrawable glass(Context c, int top, int bottom, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(top);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 1), strokeColor);
        return g;
    }

    private int dp(Context c, float v) {
        return (int) (c.getResources().getDisplayMetrics().density * v + .5f);
    }

    static boolean isGlassesDisplay(int id, int flags, String name, boolean valid, int ownedId) {
        return id != Display.DEFAULT_DISPLAY && valid
                && (ownedId <= 0 || id != ownedId)
                && (flags & Display.FLAG_PRIVATE) == 0
                && !"Air Remote".equalsIgnoreCase(name == null ? "" : name.trim());
    }

    private void findDisplay() {
        Display best = null;
        int bestRank = -1;
        int ownedId = AirDisplayManager.displayId();
        for (Display d : displays.getDisplays()) {
            if (!isGlassesDisplay(d.getDisplayId(), d.getFlags(), d.getName(), d.isValid(), ownedId)) continue;
            String name = d.getName() == null ? "" : d.getName().toLowerCase(Locale.ROOT);
            int rank = name.contains("hdmi") ? 2 : (d.getFlags() & Display.FLAG_PRESENTATION) != 0 ? 1 : 0;
            if (rank > bestRank) {
                best = d;
                bestRank = rank;
            }
        }
        glasses = best;
    }

    private int airDisplayId() {
        int id = AirDisplayManager.displayId();
        return id > 0 ? id : (glasses == null ? 0 : glasses.getDisplayId());
    }

    private int gestureDisplayId() {
        if (glassesPicker != null || allAppsPicker != null || controlCenterView != null) {
            return glasses == null ? 0 : glasses.getDisplayId();
        }
        return airDisplayId();
    }

    private Point glassesSize() {
        Point p = new Point(1920, 1080);
        if (glasses != null) glasses.getRealSize(p);
        return p;
    }

    private String[] pickerAppAt(float x, float y) {
        Point s = glassesSize();
        if (allAppsPicker instanceof TvAppsView) {
            String[] a = ((TvAppsView) allAppsPicker).actionAt(x, y);
            if (a == null) return null;
            if ("__prev".equals(a[1])) return ALL_PREV;
            if ("__back".equals(a[1])) return ALL_BACK;
            if ("__next".equals(a[1])) return ALL_NEXT;
            return a;
        }
        if (glassesPicker instanceof TvHomeView) {
            String[] a = ((TvHomeView) glassesPicker).actionAt(x, y);
            if (a == null) return null;
            if ("__pc".equals(a[1])) return PC_STREAM;
            if ("__all".equals(a[1])) return ALL_APPS;
            if ("__cc".equals(a[1])) return CONTROL;
            if ("__spatial".equals(a[1])) return SPATIAL;
            if ("__home".equals(a[1])) return null;
            return a;
        }
        if (allAppsPicker != null) {
            if (y > s.y * .80f && y < s.y * .94f) {
                if (x < s.x * .33f) return ALL_PREV;
                if (x > s.x * .67f) return ALL_NEXT;
                return ALL_BACK;
            }
            if (y < s.y * .18f || y > s.y * .79f) return null;
            int col = (int) Math.max(0, Math.min(2, (x - s.x * .04f) / (s.x * .92f) * 3));
            int row = y < s.y * .485f ? 0 : 1;
            int index = allAppsPage * ALL_APPS_PAGE_SIZE + row * 3 + col;
            if (allApps != null && index < allApps.size()) {
                AppEntry entry = allApps.get(index);
                return new String[]{entry.label, entry.pkg};
            }
            return null;
        }
        if (glassesPicker == null) return null;
        if (x < s.x * .05f || x > s.x * .95f) return null;
        if (y > s.y * .78f && y < s.y * .93f) return x < s.x * .5f ? PC_STREAM : ALL_APPS;
        if (y < s.y * .24f || y > s.y * .77f) return null;
        int col = x < s.x * .5f ? 0 : 1;
        int row = y < s.y * .51f ? 0 : 1;
        int index = row * 2 + col;
        return index < APPS.length ? APPS[index] : null;
    }

    private void closePreviousApp() {
        if (lastLaunchedPackage == null) return;
        AirDisplayManager.forceStop(lastLaunchedPackage);
        getSharedPreferences("air", 0).edit().remove("lastPackage").apply();
        lastLaunchedPackage = null;
    }

    private void showSelector() {
        if (sessionDisplayId >= 0) releaseDisplaySession();
        findDisplay();
        stopTargetApp();
        closePreviousApp();
        dismissControlCenter();
        dismissAllAppsPicker();
        if (pad != null) pad.cancelInput();
        pad = null;
        phoneControls = null;
        ui.removeCallbacks(keepAlive);
        AccessibilityHelper.ensure(this);
        RemoteAccessibility service = RemoteAccessibility.instance;
        if (service != null) service.hideOverlay();
        applyImmersive(false);
        root.removeAllViews();
        keyboardInput = null;
        keyboardVisible = false;
        keyboardDismissed = false;
        targetPackage = null;
        RemoteAccessibility active = RemoteAccessibility.instance;
        if (active != null) {
            active.targetPackage = null;
            active.resetEditableTracking();
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(24), dp(30), dp(24), dp(24));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF17191E, 0xFF0B0F15, 0xFF14171C});
        column.setBackground(bg);

        TextView eyebrow = text("AIR REMOTE", 11, 0xB3F5F5F7);
        eyebrow.setLetterSpacing(.2f);
        column.addView(eyebrow);
        TextView title = text("Your apps, on the glasses", 30, 0xFFF5F5F7);
        title.setTypeface(TvFonts.semibold());
        title.setPadding(0, dp(8), 0, 0);
        column.addView(title);
        TextView sub = text("A big screen on your glasses. A simple remote in your hand.", 14, 0xB3F5F5F7);
        sub.setPadding(0, dp(8), 0, dp(22));
        column.addView(sub);

        Point size = glassesSize();
        boolean okSize = glasses != null && size.x < 3000;
        TextView status = text(glasses == null ? "Connect your AR/XR glasses via USB-C"
                        : okSize ? "Glasses connected · " + size.x + " × " + size.y
                        : "Exit 3D/XR mode to restore 16:9 · now " + size.x + " × " + size.y,
                12, okSize ? 0xFF9EF1BD : 0xFFE7C27A);
        status.setPadding(dp(14), dp(11), dp(14), dp(11));
        status.setBackground(round(0x26FFFFFF, 18, 0x33FFFFFF));
        column.addView(status, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView audio = text("Audio: " + AudioRouteHelper.describe(this), 11, 0xFF9FB3C4);
        audio.setPadding(0, dp(8), 0, 0);
        column.addView(audio);

        // Device setup & permissions checklist
        TextView setupHdr = text("DEVICE SETUP", 11, 0x99F5F5F7);
        setupHdr.setLetterSpacing(.16f);
        setupHdr.setPadding(0, dp(18), 0, dp(8));
        column.addView(setupHdr);

        boolean a11yOk = RemoteAccessibility.instance != null;
        boolean overlayOk = android.provider.Settings.canDrawOverlays(this);
        boolean shizukuOk = AirDisplayManager.hasPermission();
        boolean notifOk = notificationsEnabled();

        addSetupRow(column, "Accessibility Service",
                a11yOk ? "Active · cursor & gestures ready" : "Required · tap to enable",
                a11yOk, () -> {
                    try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                    catch (Throwable ignored) { }
                });
        addSetupRow(column, "Display Over Apps",
                overlayOk ? "Allowed" : "Recommended · tap to allow",
                overlayOk, () -> {
                    try {
                        startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + getPackageName())));
                    } catch (Throwable ignored) { }
                });
        addSetupRow(column, "Shizuku (3DoF & HyperOS/MIUI)",
                shizukuOk ? "Connected · virtual display ready" : "Optional on stock Android · tap to grant",
                shizukuOk, () -> {
                    AirDisplayManager.requestPermission();
                    if (!AirDisplayManager.hasPermission()) {
                        Intent sz = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
                        if (sz != null) { try { startActivity(sz); } catch (Throwable ignored) { } }
                        else toast("Install Shizuku for 3DoF & HyperOS support");
                    }
                });
        addSetupRow(column, "Glass Notifications",
                notifOk ? "On · notifications appear on glasses" : "Optional · tap to allow",
                notifOk, this::openNotificationAccess);
        addSetupRow(column, "Customize Home Screen Apps",
                homeApps().length + " apps selected · tap to edit",
                true, this::showHomeAppPicker);
        addSetupRow(column, "Mirror Phone on Exit",
                mirrorOnExit ? "On · glasses mirror phone when you leave" : "Off · glasses stay on Air Remote",
                mirrorOnExit, () -> {
                    mirrorOnExit = !mirrorOnExit;
                    getSharedPreferences("air", 0).edit().putBoolean("mirrorOnExit", mirrorOnExit).apply();
                    showSelector();
                });

        TextView favHdr = text("HOME SCREEN APPS", 11, 0x99F5F5F7);
        favHdr.setLetterSpacing(.16f);
        favHdr.setPadding(0, dp(16), 0, dp(4));
        column.addView(favHdr);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gp.setMargins(0, dp(6), 0, 0);
        column.addView(grid, gp);

        for (String[] app : homeApps()) {
            View card = appCard(app[0], app[1]);
            GridLayout.LayoutParams cp = new GridLayout.LayoutParams();
            cp.width = 0;
            cp.height = dp(152);
            cp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            cp.setMargins(dp(4), dp(6), dp(4), dp(6));
            grid.addView(card, cp);
        }

        View stream = appCard("PC Stream", "__pc");
        stream.setOnClickListener(v -> launchPcStream());
        GridLayout.LayoutParams streamParams = new GridLayout.LayoutParams();
        streamParams.width = 0;
        streamParams.height = dp(152);
        streamParams.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        streamParams.setMargins(dp(4), dp(6), dp(4), dp(6));
        grid.addView(stream, streamParams);

        TextView hint = text("One finger: move & tap · Two-finger tap: Control Center · Two-finger drag: scroll\nHold two fingers: Home · Hold three fingers: Recenter 3DoF · Three-finger tap: Lock", 12, 0x99F5F5F7);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(0, dp(20), 0, 0);
        column.addView(hint);

        scroll.addView(column);
        // Keep app cards readable on a large tablet without stretching across it.
        root.setBackgroundColor(0xFF0D1521);
        FrameLayout.LayoutParams panel = new FrameLayout.LayoutParams(
                Math.min(getResources().getDisplayMetrics().widthPixels, dp(720)),
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL);
        root.addView(scroll, panel);
        if (glasses != null && glassesSize().x >= 3000) ui.post(this::switchFromXr);
    }

    private void addSetupRow(LinearLayout parent, String title, String sub, boolean ok, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(round(0x1EFFFFFF, 18, ok ? 0x4430D158 : 0x33FFFFFF));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> action.run());
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(title, 14, 0xFFF5F5F7);
        t.setTypeface(TvFonts.medium());
        col.addView(t);
        TextView s = text(sub, 11, ok ? 0xFF9EF1BD : 0xB3F5F5F7);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView chev = text("❯", 16, 0x99F5F5F7);
        row.addView(chev);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        parent.addView(row, lp);
    }

    /** Brings RayNeo XR forward and clicks its Exit control so the glasses return to 1920x1080. */
    private void switchFromXr() {
        if (switchingXr) return;
        if (SystemClock.elapsedRealtime() - lastXrSwitch < 8000) return;
        if (glasses == null || glassesSize().x < 3000) return;
        switchingXr = true;
        lastXrSwitch = SystemClock.elapsedRealtime();
        toast("Switching glasses to 16:9…");
        Intent xr = null;
        for (String pkg : new String[]{"com.tcl.xrmanager.main", "com.tcl.xrmanager.wide"}) {
            xr = getPackageManager().getLaunchIntentForPackage(pkg);
            if (xr != null) break;
        }
        if (xr == null) {
            switchingXr = false;
            toast("RayNeo XR is not installed");
            return;
        }
        xr.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        try {
            startActivity(xr);
        } catch (Exception e) {
            switchingXr = false;
            toast("Could not open RayNeo XR");
            return;
        }
        ui.postDelayed(() -> {
            RemoteAccessibility service = RemoteAccessibility.instance;
            if (service != null) service.clickXrExit();
        }, 900);
        ui.postDelayed(() -> {
            findDisplay();
            switchingXr = false;
            if (glasses != null && glassesSize().x < 3000) {
                toast("Glasses ready · 16:9");
                showTrackpad();
                appLaunched = false;
                showGlassesPicker();
            } else {
                toast("Could not exit XR mode; tap Exit in RayNeo XR");
            }
            Intent back = new Intent(this, MainActivity.class);
            back.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(back); } catch (Exception ignored) { }
        }, 2400);
    }

    private View appCard(String label, String pkg) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(14), dp(14), dp(14), dp(12));
        card.setBackground(glass(this, 0x30FFFFFF, 0x14FFFFFF, 26, 0x33FFFFFF));
        card.setElevation(dp(4));
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription("Open " + label + " on the glasses");

        ImageView icon = new ImageView(this);
        try {
            ApplicationInfo info = getPackageManager().getApplicationInfo(pkg, 0);
            Drawable d = getPackageManager().getResourcesForApplication(info)
                    .getDrawable(info.icon, getTheme());
            icon.setImageDrawable(d);
        } catch (Exception ignored) {
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
            } catch (PackageManager.NameNotFoundException e) {
                icon.setImageDrawable(null);
            }
        }
        if (icon.getDrawable() == null) {
            icon.setImageResource("__pc".equals(pkg) ? R.drawable.ic_pc_stream : R.drawable.ic_apps);
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(0xB3F5F5F7));
        }
        card.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));

        TextView name = text(label, 16, 0xFFF2F7FB);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(10), 0, 0);
        card.addView(name);

        boolean installed = getPackageManager().getLaunchIntentForPackage(pkg) != null;
        boolean pc = "__pc".equals(pkg);
        TextView sub = text(pc ? "Moonlight / Steam Link" : installed ? "Open on glasses" : "Not installed", 11,
                installed || pc ? 0x99F5F5F7 : 0xFFFFC36E);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(3), 0, 0);
        card.addView(sub);

        card.setOnClickListener(v -> launchApp(label, pkg));
        return card;
    }

    private void launchApp(String label, String pkg) {
        findDisplay();
        if (glasses == null) {
            toast("Connect the RayNeo glasses first");
            return;
        }
        Point size = glassesSize();
        if (size.x >= 3000) {
            toast("Close RayNeo XR first, then reopen Air Remote");
            return;
        }
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) {
            toast(label + " is not installed");
            appLaunched = false;
            if (glasses != null) showGlassesPicker(); else showSelector();
            return;
        }
        final int airId = AirDisplayManager.displayId();
        final boolean useDirectPhysical = airId <= 0 && !AirDisplayManager.hasPermission();
        if (airId <= 0 && !useDirectPhysical) {
            toast("Preparing the glasses display…");
            AirDisplayManager.ensureStarted(() -> ui.post(() -> launchApp(label, pkg)));
            return;
        }
        final int launchDisplayId = airId > 0 ? airId : glasses.getDisplayId();
        if (targetPackage != null && !targetPackage.equals(pkg)) stopTargetApp();
        dismissControlCenter();
        dismissAllAppsPicker();
        dismissGlassesPicker();
        tapFeedback();
        appLaunched = true;
        lastLaunchedPackage = pkg;
        getSharedPreferences("air", 0).edit().putString("lastPackage", pkg).apply();
        targetPackage = pkg;
        streamTarget = pkg.equals("com.limelight") || pkg.equals("com.valvesoftware.steamlink");
        keyboardDismissed = false;
        AudioRouteHelper.prefer(this);
        RemoteAccessibility active = RemoteAccessibility.instance;
        if (active != null) {
            active.targetPackage = pkg;
            active.resetEditableTracking();
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        try {
            if (active != null) active.fadeVeil(.72f, 120);
            launchAt = SystemClock.uptimeMillis();
            android.content.ComponentName cn = intent.getComponent();
            boolean launchedByShell = airId > 0 && cn != null
                    && AirDisplayManager.launchApp(cn.flattenToShortString());
            if (!launchedByShell) {
                ActivityOptions options = ActivityOptions.makeBasic()
                        .setLaunchDisplayId(launchDisplayId);
                startActivity(intent, options.toBundle());
            }
            if (pad == null) {
                showTrackpad();
            } else {
                pad.applyMode(streamTarget);
                pad.invalidate();
            }
            ui.postDelayed(() -> {
                RemoteAccessibility veilSvc = RemoteAccessibility.instance;
                if (veilSvc != null) veilSvc.fadeVeil(0f, 320);
            }, 900);
            if (!launchedByShell) {
                ui.postDelayed(() -> {
                    Intent back = new Intent(this, MainActivity.class);
                    back.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { startActivity(back); } catch (Exception ignored) { }
                }, 1400);
            }
        } catch (SecurityException se) {
            toast("Start Shizuku to launch apps on this device");
            appLaunched = false;
            if (glasses != null) showGlassesPicker(); else showSelector();
        } catch (Exception e) {
            toast("Could not open " + label + ": " + e.getMessage());
            appLaunched = false;
            if (glasses != null) showGlassesPicker(); else showSelector();
        }
    }

    private void showTrackpad() {
        int currentId = glasses == null ? -1 : glasses.getDisplayId();
        if (sessionDisplayId >= 0 && sessionDisplayId != currentId) releaseDisplaySession();
        sessionDisplayId = currentId;
        pad = new TrackpadView(this);
        root.removeAllViews();
        applyImmersive(true);
        root.addView(pad, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        pad.resetCursor();
        pad.applyMode(streamTarget);
        ui.postDelayed(() -> { if (pad != null) pad.applyPointer(); }, 350);
        setupKeyboard();
        phoneControls = null;
        attachEditableListener();
        AccessibilityHelper.ensure(this);
        ui.removeCallbacks(keepAlive);
        ui.post(keepAlive);
        ui.postDelayed(() -> {
            if (RemoteAccessibility.instance == null && !AccessibilityHelper.canWrite(this)) {
                new AlertDialog.Builder(this)
                        .setTitle("One ADB permission needed")
                        .setMessage("Run this once from a computer, then reopen Air Remote:\n\nadb shell pm grant com.elytraed.airremote android.permission.WRITE_SECURE_SETTINGS\n\nThis lets Air Remote re-enable its accessibility service automatically.")
                        .setPositiveButton("OK", null)
                        .show();
            }
        }, 900);
    }

    private void addPhoneControls() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        bar.setBackground(glass(this, 0xCC25282D, 0xB3171A1F, 28, 0x33FFFFFF));
        bar.setElevation(dp(10));
        addPhoneAction(bar, "Back", R.drawable.ic_back, this::onBackPressed);
        addPhoneAction(bar, "Apps", R.drawable.ic_apps, () -> {
            appLaunched = false;
            showGlassesPicker();
        });
        addPhoneAction(bar, "Keyboard", R.drawable.ic_keyboard, this::showPhoneKeyboard);
        addPhoneAction(bar, "Controls", R.drawable.ic_sliders, this::showControlCenter);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, dp(76), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(26);
        phoneControls = bar;
        root.addView(bar, lp);
        refreshPhoneControls();
    }

    private void addPhoneAction(LinearLayout bar, String label, int icon, Runnable action) {
        TextView button = text(label, 11, 0xFFF5F5F7);
        button.setGravity(Gravity.CENTER);
        button.setMaxLines(1);
        button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        button.setContentDescription(label + ("Back".equals(label) ? " on glasses" : ""));
        Drawable glyph = getDrawable(icon).mutate();
        glyph.setTint(0xFFF5F5F7);
        glyph.setBounds(0, 0, dp(23), dp(23));
        button.setCompoundDrawables(null, glyph, null, null);
        button.setCompoundDrawablePadding(dp(5));
        button.setPadding(dp(4), dp(8), dp(4), dp(4));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF),
                null, round(0xFFFFFFFF, 20, 0)));
        button.setFocusable(true);
        button.setClickable(true);
        button.setOnClickListener(v -> {
            if (touchLocked || panelOff) return;
            if (pad != null) pad.cancelInput();
            tapFeedback();
            action.run();
        });
        bar.addView(button, new LinearLayout.LayoutParams(dp(66),
                LinearLayout.LayoutParams.MATCH_PARENT));
    }

    private void refreshPhoneControls() {
        if (phoneControls != null) {
            phoneControls.setVisibility(touchLocked || panelOff || keyboardVisible ? View.GONE : View.VISIBLE);
        }
    }

    private void applyImmersive(boolean immersive) {
        View decor = getWindow().getDecorView();
        if (immersive) {
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
        } else {
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            getWindow().setStatusBarColor(Color.rgb(13, 21, 33));
            getWindow().setNavigationBarColor(Color.rgb(13, 21, 33));
        }
    }

    private TextView text(String value, float size, int color) {
        return text(this, value, size, color);
    }

    private GradientDrawable round(int color, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), strokeColor);
        return g;
    }

    private int dp(float v) {
        return (int) (getResources().getDisplayMetrics().density * v + .5f);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void attachEditableListener() {
        RemoteAccessibility service = RemoteAccessibility.instance;
        if (service != null && pad != null) {
            service.targetPackage = targetPackage;
            service.editableListener = () -> ui.post(this::showPhoneKeyboard);
        }
        android.util.Log.i("AirRemote", "listener attached=" + (service != null) + " pad=" + (pad != null));
    }

    private void setupKeyboard() {
        keyboardInput = new EditText(this);
        keyboardInput.setAlpha(0.02f);
        keyboardInput.setBackgroundColor(Color.TRANSPARENT);
        keyboardInput.setTextColor(Color.TRANSPARENT);
        keyboardInput.setHintTextColor(Color.TRANSPARENT);
        keyboardInput.setCursorVisible(false);
        keyboardInput.setShowSoftInputOnFocus(true);
        keyboardInput.setPadding(0, 0, 0, 0);
        keyboardInput.setInputType(InputType.TYPE_CLASS_TEXT);
        keyboardInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        keyboardInput.setSingleLine(true);
        keyboardInput.setFocusable(true);
        root.addView(keyboardInput, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(44), Gravity.BOTTOM));
        keyboardInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                if (!keyboardVisible || sendingText) return;
                RemoteAccessibility service = RemoteAccessibility.instance;
                if (service != null) service.setEditableText(s.toString());
            }
        });
        keyboardInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                RemoteAccessibility service = RemoteAccessibility.instance;
                if (service != null) service.sendEditableEnter();
                hidePhoneKeyboard();
                return true;
            }
            return false;
        });
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            keyboardVisible = insets.isVisible(WindowInsets.Type.ime());
            refreshPhoneControls();
            return insets;
        });
    }

    private void showPhoneKeyboard() {
        if (pad == null || keyboardInput == null) return;
        keyboardDismissed = false;
        RemoteAccessibility service = RemoteAccessibility.instance;
        if (service == null) {
            AccessibilityHelper.ensure(this);
            return;
        }
        String current = service.editableText();
        if (current == null) {
            toast("Select a text field on the glasses first");
            return;
        }
        if (!current.equals(keyboardInput.getText().toString())) {
            sendingText = true;
            keyboardInput.setText(current);
            keyboardInput.setSelection(current.length());
            sendingText = false;
        }
        keyboardInput.requestFocus();
        keyboardInput.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(keyboardInput, InputMethodManager.SHOW_IMPLICIT);
            keyboardVisible = true;
        }, 100);
    }

    private void hidePhoneKeyboard() {
        if (keyboardInput != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(keyboardInput.getWindowToken(), 0);
            keyboardInput.clearFocus();
        }
        keyboardVisible = false;
        keyboardDismissed = true;
        refreshPhoneControls();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleSpecialIntent(intent);
        if (Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
            appLaunched = false;
            showInitial();
            return;
        }
        if (android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) {
            appLaunched = false;
            showInitial();
            return;
        }
        if (pad != null) {
            applyImmersive(true);
            pad.applyMode(pad.touchMode);
            pad.applyPointer();
            ensurePointerOverlay();
            if (!appLaunched && glasses != null && glassesSize().x < 3000
                    && glassesPicker == null && allAppsPicker == null) {
                showGlassesPicker();
            }
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                && event.getAction() == KeyEvent.ACTION_UP && keyboardVisible) {
            hidePhoneKeyboard();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public void onBackPressed() {
        if (keyboardVisible) {
            hidePhoneKeyboard();
            return;
        }
        if (pad != null) {
            pad.cancelInput();
            if (controlCenterView != null) {
                dismissControlCenter();
                return;
            }
            if (allAppsPicker != null) {
                dismissAllAppsPicker();
                showGlassesPicker();
                return;
            }
            if (glassesPicker != null) return;
            RemoteAccessibility service = RemoteAccessibility.instance;
            if (service != null && glasses != null
                    && service.backOnDisplay(gestureDisplayId())) return;
            AccessibilityHelper.ensure(this);
            toast("Reconnecting the remote…");
            return;
        }
        super.onBackPressed();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && pad != null) applyImmersive(true);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        android.util.Log.i("AirRemote", "onResume");
        findDisplay();
        AccessibilityHelper.ensure(this);
        attachEditableListener();
        ensureHeadPointer();
        activeSlider = -1;
        pendingSlider = -1;
        if (sliderHold != null) { ui.removeCallbacks(sliderHold); sliderHold = null; }
        if (RemoteAccessibility.instance == null && !rebindPending
                && SystemClock.uptimeMillis() - lastRebindAt > 30_000) {
            lastRebindAt = SystemClock.uptimeMillis();
            rebindPending = true;
            ui.postDelayed(() -> {
                rebindPending = false;
                if (RemoteAccessibility.instance == null) {
                    AccessibilityHelper.rebind(this, () -> {
                        if (pad != null) pad.applyPointer();
                    });
                }
            }, 800);
        }
        if (pad != null) {
            ensureAirScreen();
            applyImmersive(true);
            ui.removeCallbacks(keepAlive);
            ui.post(keepAlive);
            pad.applyMode(pad.touchMode);
            pad.applyPointer();
            ensurePointerOverlay();
            if (!appLaunched && glasses != null && glassesSize().x < 3000
                    && glassesPicker == null && allAppsPicker == null) {
                showGlassesPicker();
            }
        }
    }

    @Override protected void onPause() {
        resumed = false;
        stopSpatialLoop();
        android.util.Log.i("AirRemote", "onPause");
        ui.removeCallbacks(keepAlive);
        if (pad != null) pad.cancelInput();
        hidePhoneKeyboard();
        RemoteAccessibility service = RemoteAccessibility.instance;
        if (service != null) service.editableListener = null;
        super.onPause();
    }

    @Override protected void onStop() {
        super.onStop();
        if (isChangingConfigurations()) return;
        if (SystemClock.uptimeMillis() - launchAt < 2500) return;
        // Screen-off / doze is not an exit: keep the target app alive so the
        // trackpad does not come back to a dead target after waking.
        android.os.PowerManager pm =
                (android.os.PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) return;
        stopTargetApp();
        if (mirrorOnExit) {
            dismissControlCenter();
            dismissAllAppsPicker();
            dismissGlassesPicker();
            dismissAirScreen();
            RemoteAccessibility service = RemoteAccessibility.instance;
            if (service != null) service.hideOverlay();
        }
    }

    @Override protected void onDestroy() {
        boolean configChange = isChangingConfigurations();
        dismissControlCenter();
        dismissAllAppsPicker();
        dismissGlassesPicker();
        if (!configChange) {
            stopTargetApp();
            dismissAirScreen();
            AirDisplayManager.stop();
        } else {
            dismissAirScreen();
        }
        stopSpatialLoop();
        HardwareController.stopImu();
        headStarted = false;
        if (vibrator != null) vibrator.cancel();
        if (tone != null) { tone.release(); tone = null; }
        ui.removeCallbacks(keepAlive);
        if (pad != null) pad.cancelInput();
        hidePhoneKeyboard();
        RemoteAccessibility service = RemoteAccessibility.instance;
        if (service != null) {
            service.editableListener = null;
            service.hideOverlay();
        }
        if (displays != null) displays.unregisterDisplayListener(this);
        super.onDestroy();
    }

    private void releaseDisplaySession() {
        sessionDisplayId = -1;
        if (pad != null) pad.cancelInput();
        stopTargetApp();
        ccReturnToPicker = false;
        dismissControlCenter();
        dismissAllAppsPicker();
        dismissGlassesPicker();
        dismissAirScreen();
        HardwareController.stopImu();
        headStarted = false;
        headRetries = 0;
        resetHeadBaseline();
        AirDisplayManager.stop();
        panelOff = false;
        ui.removeCallbacks(keepAlive);
    }

    private void reconcileDisplays() {
        int previousId = sessionDisplayId;
        findDisplay();
        int currentId = glasses == null ? -1 : glasses.getDisplayId();
        if (previousId != currentId) {
            if (previousId >= 0) releaseDisplaySession();
            if (glasses == null) {
                showSelector();
            } else {
                showInitial();
                ensureHeadPointer();
            }
        } else if (glasses != null && pad == null) {
            showInitial();
            ensureHeadPointer();
        }
    }

    @Override public void onDisplayAdded(int displayId) { ui.post(this::reconcileDisplays); }
    @Override public void onDisplayRemoved(int displayId) { ui.post(this::reconcileDisplays); }
    @Override public void onDisplayChanged(int displayId) { ui.post(this::reconcileDisplays); }

    /** Full-screen black trackpad. Cursor mode uses a relative pointer; touch mode maps the phone screen directly. */
    private final class TrackpadView extends View {
        private float lastX, lastY, downX, downY, cursorX, cursorY;
        private long downTime;
        private boolean moved, touchMode, doubleTap;
        private boolean twoFinger;
        private float scrollLastY, scrollTotal;
        private boolean pinching;
        private boolean liveScrolled;
        private float twoStartGap, twoLastGap, twoCenterX, twoCenterY;
        private float scrollLastX;
        private long twoDownTime, lastTwoTap;
        private boolean twoFingerDouble;
        private Runnable dragHold;
        private boolean dragMode;
        boolean touching;
        private boolean touchStrokeActive;
        private int scrollAxis;
        private long scrollLastSend;
        private float scrollVel, scrollThumb;
        private long scrollIndicatorUntil;
        private long modeChangedAt;
        private boolean tappingWake;
        private boolean suppressUntilUp;
        private boolean touchHandled;
        private boolean threeFinger, threeMoved, gestureTraveled;
        private int trackedPointerCount;
        private final int[] threeIds = new int[3];
        private final float[] threeXs = new float[3];
        private final float[] threeYs = new float[3];
        private long threeDownTime;
        private float twoLastX, twoLastY;
        private long lastLiveSend;
        private float lastLiveX, lastLiveY;
        private Runnable pickerHold;
        private Runnable recenterHold;
        private Runnable pendingTap;
        private final ArrayList<Float> pathX = new ArrayList<>();
        private final ArrayList<Float> pathY = new ArrayList<>();
        private final int slop = dp(9);

        TrackpadView(Activity a) {
            super(a);
            setBackgroundColor(Color.BLACK);
            setFocusable(true);
            setClickable(true);
            setContentDescription("Glasses trackpad. Move one finger to aim, tap to click, "
                    + "hold and move to drag. Two fingers scroll; hold two fingers for apps. "
                    + "Double-tap two fingers to switch mode. Three-finger tap locks or unlocks.");
        }

        private void finishStroke() {
            RemoteAccessibility service = RemoteAccessibility.instance;
            if ((dragMode || touchStrokeActive) && service != null) service.endDrag();
            if ((touchMode || touchStrokeActive) && service != null && glasses != null) {
                service.touch(glasses.getDisplayId(), lastLiveX, lastLiveY, false);
            }
            dragMode = false;
            touchStrokeActive = false;
        }

        private void cancelPickerHold() {
            if (pickerHold != null) { removeCallbacks(pickerHold); pickerHold = null; }
            if (recenterHold != null) { removeCallbacks(recenterHold); recenterHold = null; }
        }

        void cancelInput() {
            if (pendingTap != null) { removeCallbacks(pendingTap); pendingTap = null; }
            if (dragHold != null) { removeCallbacks(dragHold); dragHold = null; }
            cancelPickerHold();
            if (sliderHold != null) { removeCallbacks(sliderHold); sliderHold = null; }
            ccSliderUp();
            pendingSlider = -1;
            finishStroke();
            touching = false;
            twoFinger = pinching = threeFinger = threeMoved = gestureTraveled = false;
            trackedPointerCount = 0;
            touchHandled = tappingWake = false;
            scrollTotal = scrollVel = 0;
            scrollAxis = 0;
            lastTwoTap = 0;
            suppressUntilUp = true;
        }

        @Override protected void onDetachedFromWindow() {
            cancelInput();
            super.onDetachedFromWindow();
        }

        void resetCursor() {
            Point s = glassesSize();
            cursorX = s.x / 2f;
            cursorY = s.y / 2f;
            applyPointer();
        }

        void applyMode(boolean touch) {
            touchMode = false;
            modeChangedAt = SystemClock.uptimeMillis();
            RemoteAccessibility service = RemoteAccessibility.instance;
            if (service != null && glasses != null) service.mode(glasses.getDisplayId(), false);
            applyPointer();
            invalidate();
        }

        private void applyPointer() {
            boolean appActive = glassesPicker == null && allAppsPicker == null && controlCenterView == null;
            if (airScreen != null) {
                airScreen.setPointer(cursorX, cursorY, appActive);
            }
            RemoteAccessibility service = RemoteAccessibility.instance;
            if (service != null && glasses != null) {
                service.pointer(glasses.getDisplayId(), cursorX, cursorY);
            }
            ensurePointerOverlay();
            if (glassesPicker instanceof TvHomeView) {
                ((TvHomeView) glassesPicker).setPointer(cursorX, cursorY);
            }
            if (allAppsPicker instanceof TvAppsView) {
                ((TvAppsView) allAppsPicker).setPointer(cursorX, cursorY);
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.BLACK);
            float scale = getWidth() / 1200f;
            if (scale <= 0 || getHeight() <= 0) return;
            if (!panelOff && !touchLocked) return;
            int save = canvas.save();
            canvas.scale(scale, scale);
            int w = 1200, h = Math.round(getHeight() / scale);
            if (panelOff) {
                TvIcons.text(canvas, "Tap to wake", w / 2f, h / 2f,
                        32, 0x33FFFFFF, Paint.Align.CENTER, false);
            } else if (touchLocked) {
                TvIcons.text(canvas, "Touch locked", w / 2f, h / 2f - 10,
                        32, 0x33FFFFFF, Paint.Align.CENTER, false);
                TvIcons.text(canvas, "Three-finger tap to unlock", w / 2f, h / 2f + 38,
                        20, 0x26FFFFFF, Paint.Align.CENTER, false);
            }
            canvas.restoreToCount(save);
        }

        private void toggleMode() {
            // Touch mode removed; stay in cursor mode
            applyMode(false);
        }

        private float mappedX(float x) {
            Point s = glassesSize();
            return x / Math.max(1, getWidth()) * s.x;
        }

        private float mappedY(float y) {
            Point s = glassesSize();
            return y / Math.max(1, getHeight()) * s.y;
        }

        private float averageY(MotionEvent e) {
            float sum = 0;
            int count = e.getPointerCount();
            for (int i = 0; i < count; i++) sum += e.getY(i);
            return sum / Math.max(1, count);
        }

        private float averageX(MotionEvent e) {
            float sum = 0;
            int count = e.getPointerCount();
            for (int i = 0; i < count; i++) sum += e.getX(i);
            return sum / Math.max(1, count);
        }

        private float distance(MotionEvent e) {
            if (e.getPointerCount() < 2) return 0;
            return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
        }

        private void sendScrollAt(float delta, float ax, float ay, long duration) {
            RemoteAccessibility svc = RemoteAccessibility.instance;
            if (svc == null || glasses == null) return;
            Point s = glassesSize();
            float d = Math.max(-s.y * .55f, Math.min(s.y * .55f, delta * 1.25f));
            if (Math.abs(d) < 6) return;
            float x = touchMode ? mappedX(ax) : cursorX;
            float y = touchMode ? mappedY(ay) : cursorY;
            if (streamTarget) {
                svc.twoFingerSwipe(gestureDisplayId(), x, y, d, duration);
                return;
            }
            float start = y - d / 2f;
            float end = y + d / 2f;
            float shift = Math.max(0, 10 - Math.min(start, end))
                    - Math.max(0, Math.max(start, end) - (s.y - 10));
            start += shift;
            end += shift;
            svc.swipe(gestureDisplayId(), x, start, x, end, duration);
        }

        private void sendHorizontalScrollAt(float delta, float ax, float ay, long duration) {
            RemoteAccessibility svc = RemoteAccessibility.instance;
            if (svc == null || glasses == null) return;
            Point s = glassesSize();
            float d = Math.max(-s.x * .5f, Math.min(s.x * .5f, delta * 1.25f));
            if (Math.abs(d) < 6) return;
            float x = touchMode ? mappedX(ax) : cursorX;
            float y = touchMode ? mappedY(ay) : cursorY;
            if (streamTarget) {
                svc.twoFingerSwipe(gestureDisplayId(), x, y, d, 0f, duration);
                return;
            }
            float start = x - d / 2f;
            float end = x + d / 2f;
            float shift = Math.max(0, 10 - Math.min(start, end))
                    - Math.max(0, Math.max(start, end) - (s.x - 10));
            start += shift;
            end += shift;
            svc.swipe(gestureDisplayId(), start, y, end, y, duration);
        }

        private void sendScroll(float totalDy) {
            RemoteAccessibility service = RemoteAccessibility.instance;
            if (service == null || glasses == null) return;
            Point s = glassesSize();
            float dy = Math.max(-s.y * .6f, Math.min(s.y * .6f, totalDy * 2.0f));
            if (Math.abs(dy) < 8) return;
            if (streamTarget) {
                service.twoFingerSwipe(gestureDisplayId(), cursorX, cursorY, dy, 300);
                return;
            }
            float start = cursorY - dy / 2f;
            float end = cursorY + dy / 2f;
            float shift = Math.max(0, 10 - Math.min(start, end))
                    - Math.max(0, Math.max(start, end) - (s.y - 10));
            start += shift;
            end += shift;
            service.swipe(gestureDisplayId(), cursorX, start, cursorX, end, 300);
        }

        private void moveCursor(float dx, float dy) {
            Point s = glassesSize();
            float speed = (float) Math.hypot(dx, dy);
            float gain = 1.15f + Math.min(1.25f, speed / 26f);
            cursorX = Math.max(2, Math.min(s.x - 2, cursorX + dx * gain));
            cursorY = Math.max(2, Math.min(s.y - 2, cursorY + dy * gain));
            applyPointer();
            updateControlCenterHover();
            if (controlCenterView == null && glassesPicker == null && allAppsPicker == null) {
                boolean hot = cursorX < 280f && cursorY > 860f;
                if (hot && !hotspotHot) hoverFeedback();
                hotspotHot = hot;
            } else {
                hotspotHot = false;
            }
        }

        private boolean threePointersMoved(MotionEvent event) {
            for (int i = 0; i < trackedPointerCount; i++) {
                int index = event.findPointerIndex(threeIds[i]);
                if (index < 0 || Math.hypot(event.getX(index) - threeXs[i],
                        event.getY(index) - threeYs[i]) > slop) return true;
            }
            return false;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) suppressUntilUp = false;
            if (action == MotionEvent.ACTION_CANCEL) {
                cancelInput();
                suppressUntilUp = false;
                return true;
            }
            if (tappingWake || suppressUntilUp) {
                if (action == MotionEvent.ACTION_UP) {
                    tappingWake = false;
                    suppressUntilUp = false;
                    touching = false;
                }
                return true;
            }
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    if (panelOff) {
                        panelOff = false;
                        resetHeadBaseline();
                        refreshPhoneControls();
                        HardwareController.setPanelPower(true);
                        tappingWake = true;
                        tapFeedback();
                        invalidate();
                        return true;
                    }
                    tappingWake = false;
                    touchHandled = false;
                    touching = true;
                    threeFinger = false;
                    threeMoved = false;
                    threeDownTime = e.getEventTime();
                    gestureTraveled = false;
                    liveScrolled = false;
                    trackedPointerCount = 1;
                    threeIds[0] = e.getPointerId(0);
                    threeXs[0] = e.getX();
                    threeYs[0] = e.getY();
                    downX = e.getX();
                    downY = e.getY();
                    if (touchLocked) return true;
                    activeSlider = -1;
                    pendingSlider = -1;
                    android.util.Log.i("AirRemoteTouch", "down touch=" + touchMode
                            + " x=" + e.getX() + " y=" + e.getY());
                    if (touchMode && (controlCenterView != null || glassesPicker != null
                            || allAppsPicker != null)) {
                        cursorX = mappedX(e.getX());
                        cursorY = mappedY(e.getY());
                    }
                    applyPointer();
                    if (sliderHold != null) {
                        removeCallbacks(sliderHold);
                        sliderHold = null;
                    }
                    if (RemoteAccessibility.instance == null) {
                        AccessibilityHelper.ensure(getContext());
                        toast("Reconnecting the remote…");
                    }
                    if (controlCenterView != null) {
                        int sliderIndex = ccSliderIndexAtPointer();
                        if (sliderIndex >= 0) {
                            if (touchMode) {
                                activeSlider = sliderIndex;
                                setSliderFromX(sliderIndex);
                                tapFeedback();
                            } else {
                                pendingSlider = sliderIndex;
                                final int held = sliderIndex;
                                sliderHold = () -> {
                                    sliderHold = null;
                                    if (touching && pendingSlider == held && !moved && !touchMode) {
                                        activeSlider = held;
                                        setSliderFromX(held);
                                        tapFeedback();
                                    }
                                };
                                postDelayed(sliderHold, 350);
                            }
                        }
                    }
                    doubleTap = false;
                    if (dragHold != null) { removeCallbacks(dragHold); dragHold = null; }
                    if (!touchMode) {
                        dragHold = () -> {
                            dragHold = null;
                            if (!touching || moved || touchMode || glasses == null || touchLocked
                                    || controlCenterView != null || glassesPicker != null
                                    || allAppsPicker != null || pendingSlider >= 0
                                    || activeSlider >= 0) return;
                            RemoteAccessibility svc = RemoteAccessibility.instance;
                            if (svc != null && svc.startDrag(gestureDisplayId(), cursorX, cursorY)) {
                                lastTwoTap = 0;
                                dragMode = true;
                                tapFeedback();
                            }
                        };
                        postDelayed(dragHold, 360);
                    }
                    downX = lastX = e.getX();
                    downY = lastY = e.getY();
                    downTime = SystemClock.uptimeMillis();
                    moved = false;
                    twoFinger = false;
                    pinching = false;
                    scrollTotal = 0;
                    pathX.clear();
                    pathY.clear();
                    pathX.add(mappedX(downX));
                    pathY.add(mappedY(downY));
                    if (touchMode && controlCenterView == null && glassesPicker == null
                            && allAppsPicker == null) {
                        lastLiveX = mappedX(downX);
                        lastLiveY = mappedY(downY);
                        lastLiveSend = SystemClock.uptimeMillis();
                        RemoteAccessibility svc = RemoteAccessibility.instance;
                        if (svc != null && glasses != null) {
                            touchStrokeActive = svc.startTouch(gestureDisplayId(), lastLiveX, lastLiveY);
                            touchHandled = touchStrokeActive;
                            svc.touch(glasses.getDisplayId(), lastLiveX, lastLiveY, true);
                        }
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    gestureTraveled |= dragMode || threePointersMoved(e);
                    for (int index = 0; index < e.getPointerCount() && trackedPointerCount < 3; index++) {
                        int id = e.getPointerId(index);
                        boolean known = false;
                        for (int i = 0; i < trackedPointerCount; i++) known |= threeIds[i] == id;
                        if (!known) {
                            threeIds[trackedPointerCount] = id;
                            threeXs[trackedPointerCount] = e.getX(index);
                            threeYs[trackedPointerCount++] = e.getY(index);
                        }
                    }
                    if (e.getPointerCount() > 3) {
                        cancelInput();
                        suppressUntilUp = true;
                        touching = true;
                        return true;
                    }
                    if (e.getPointerCount() == 3) {
                        boolean invalidTap = gestureTraveled || dragMode
                                || e.getEventTime() - threeDownTime > 420;
                        finishStroke();
                        if (sliderHold != null) { removeCallbacks(sliderHold); sliderHold = null; }
                        ccSliderUp();
                        pendingSlider = -1;
                        threeFinger = true;
                        threeMoved = invalidTap;
                        lastTwoTap = 0;
                        twoFingerDouble = false;
                        twoFinger = false;
                        if (pendingTap != null) { removeCallbacks(pendingTap); pendingTap = null; }
                        if (dragHold != null) { removeCallbacks(dragHold); dragHold = null; }
                        if (pickerHold != null) { removeCallbacks(pickerHold); pickerHold = null; }
                        if (recenterHold != null) { removeCallbacks(recenterHold); recenterHold = null; }
                        if (threeFinger && !touchLocked) {
                            recenterHold = () -> {
                                recenterHold = null;
                                if (threeFinger && !threeMoved) {
                                    threeFinger = false;
                                    threeMoved = false;
                                    suppressUntilUp = true;
                                    recenterSpatial();
                                }
                            };
                            postDelayed(recenterHold, 450);
                        }
                        return true;
                    }
                    if (touchLocked) return true;
                    if (e.getPointerCount() >= 2) {
                        finishStroke();
                        if (sliderHold != null) { removeCallbacks(sliderHold); sliderHold = null; }
                        ccSliderUp();
                        pendingSlider = -1;
                        twoFinger = true;
                        moved = true;
                        scrollTotal = 0;
                        pinching = false;
                        twoStartGap = distance(e);
                        twoLastGap = twoStartGap;
                        twoCenterX = averageX(e);
                        twoCenterY = averageY(e);
                        scrollLastY = averageY(e);
                        scrollLastX = averageX(e);
                        liveScrolled = false;
                        twoDownTime = SystemClock.uptimeMillis();
                        scrollAxis = 0;
                        scrollLastSend = twoDownTime;
                        scrollVel = 0;
                        scrollTotal = 0;
                        twoLastX = twoCenterX;
                        twoLastY = twoCenterY;
                        twoFingerDouble = lastTwoTap > 0 && twoDownTime - lastTwoTap < 380;
                        if (pendingTap != null) { removeCallbacks(pendingTap); pendingTap = null; }
                        if (dragHold != null) { removeCallbacks(dragHold); dragHold = null; }
                        if (dragMode) {
                            RemoteAccessibility active = RemoteAccessibility.instance;
                            if (active != null) active.endDrag();
                            dragMode = false;
                        }
                        doubleTap = false;
                        if (pickerHold != null) removeCallbacks(pickerHold);
                        pickerHold = () -> {
                            pickerHold = null;
                            finishStroke();
                            suppressUntilUp = true;
                            appLaunched = false;
                            showGlassesPicker();
                        };
                        postDelayed(pickerHold, 900);
                        RemoteAccessibility svc = RemoteAccessibility.instance;
                        if (touchMode && svc != null && glasses != null) {
                            svc.touch(glasses.getDisplayId(), mappedX(e.getX()), mappedY(e.getY()), false);
                        }
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!twoFinger) {
                        gestureTraveled |= threePointersMoved(e);
                        if (gestureTraveled) cancelPickerHold();
                    }
                    if (threeFinger) {
                        threeMoved |= threePointersMoved(e);
                        return true;
                    }
                    if (!twoFinger && Math.hypot(e.getX() - downX, e.getY() - downY) > slop) {
                        gestureTraveled = true;
                        lastTwoTap = 0;
                    }
                    if (touchLocked) return true;
                    if (activeSlider >= 0) {
                        if (touchMode) {
                            cursorX = mappedX(e.getX());
                            cursorY = mappedY(e.getY());
                            applyPointer();
                        } else {
                            moveCursor(e.getX() - lastX, e.getY() - lastY);
                        }
                        lastX = e.getX();
                        lastY = e.getY();
                        ccSliderMove();
                        return true;
                    }
                    if (pendingSlider >= 0) {
                        if (sliderHold != null) {
                            removeCallbacks(sliderHold);
                            sliderHold = null;
                        }
                        if (Math.hypot(e.getX() - downX, e.getY() - downY) > slop) {
                            pendingSlider = -1;
                        }
                    }
                    if (dragMode) {
                        Point s = glassesSize();
                        cursorX = Math.max(2, Math.min(s.x - 2, cursorX + (e.getX() - lastX) * 1.5f));
                        cursorY = Math.max(2, Math.min(s.y - 2, cursorY + (e.getY() - lastY) * 1.5f));
                        lastX = e.getX();
                        lastY = e.getY();
                        RemoteAccessibility svc = RemoteAccessibility.instance;
                        if (svc != null && glasses != null) svc.moveDrag(cursorX, cursorY);
                        applyPointer();
                        return true;
                    }
                    if (twoFinger) {
                        if (e.getPointerCount() >= 2) {
                            float gap = distance(e);
                            float deltaGap = gap - twoStartGap;
                            float totalX = averageX(e) - twoCenterX;
                            float totalY = averageY(e) - twoCenterY;
                            if (Math.hypot(totalX, totalY) > dp(28) || Math.abs(deltaGap) > dp(34)) {
                                gestureTraveled = true;
                                cancelPickerHold();
                            }
                            if (Math.abs(deltaGap) > 90
                                    && Math.abs(deltaGap) > Math.abs(scrollTotal) * 1.3f) {
                                pinching = true;
                            }
                            twoLastGap = gap;
                            if (controlCenterView != null || glassesPicker != null || allAppsPicker != null) {
                                twoLastX = averageX(e);
                                twoLastY = averageY(e);
                                return true;
                            }
                            if (!pinching) {
                                float ax = averageX(e);
                                float ay = averageY(e);
                                float mdx = ax - scrollLastX;
                                float mdy = ay - scrollLastY;
                                scrollLastX = ax;
                                scrollLastY = ay;
                                twoLastX = ax;
                                twoLastY = ay;
                                if (scrollAxis == 0 && Math.hypot(totalX, totalY) > 8) {
                                    scrollAxis = Math.abs(totalX) > Math.abs(totalY) ? 2 : 1;
                                }
                                float delta = scrollAxis == 2 ? mdx : mdy;
                                scrollTotal += delta;
                                if (Math.abs(scrollTotal) > 12 && pickerHold != null) {
                                    removeCallbacks(pickerHold);
                                    pickerHold = null;
                                }
                                long now = SystemClock.uptimeMillis();
                                if (Math.abs(scrollTotal) > 10 && now - scrollLastSend > 30) {
                                    gestureTraveled = true;
                                    cancelPickerHold();
                                    if (scrollAxis == 2) {
                                        sendHorizontalScrollAt(scrollTotal, ax, ay, 60);
                                    } else {
                                        sendScrollAt(scrollTotal, ax, ay, 60);
                                    }
                                    scrollVel = 0.65f * scrollVel + 0.35f *
                                            (scrollTotal / Math.max(1, now - scrollLastSend));
                                    scrollLastSend = now;
                                    liveScrolled = true;
                                    scrollThumb = Math.max(-1f, Math.min(1f,
                                            scrollThumb + scrollTotal * 0.012f));
                                    scrollIndicatorUntil = now + 800;
                                    scrollTotal = 0;
                                    invalidate();
                                }
                            }
                        }
                        return true;
                    }
                    float dx = e.getX() - lastX, dy = e.getY() - lastY;
                    if (Math.hypot(e.getX() - downX, e.getY() - downY) > slop) moved = true;
                    if (touchMode && (controlCenterView != null || glassesPicker != null
                            || allAppsPicker != null)) {
                        cursorX = mappedX(e.getX());
                        cursorY = mappedY(e.getY());
                        applyPointer();
                        updateControlCenterHover();
                    } else if (touchMode) {
                        float gx = mappedX(e.getX()), gy = mappedY(e.getY());
                        android.util.Log.i("AirRemoteTouch", "move " + gx + "," + gy
                                + " stroke=" + touchStrokeActive);
                        RemoteAccessibility service = RemoteAccessibility.instance;
                        if (service != null && glasses != null) {
                            service.touch(glasses.getDisplayId(), gx, gy, true);
                            if (touchStrokeActive && !service.moveDrag(gx, gy)) {
                                service.endDrag();
                                touchStrokeActive = false;
                                touchHandled = false;
                            }
                            if (!touchStrokeActive) {
                                long now = SystemClock.uptimeMillis();
                                if (now - lastLiveSend > 40) {
                                    service.swipe(gestureDisplayId(), lastLiveX, lastLiveY, gx, gy, 50);
                                    lastLiveSend = now;
                                }
                            }
                            lastLiveX = gx; lastLiveY = gy;
                        }
                        if (pathX.size() < 240) {
                            pathX.add(gx);
                            pathY.add(gy);
                        }
                    } else {
                        moveCursor(dx, dy);
                    }
                    lastX = e.getX();
                    lastY = e.getY();
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    if (recenterHold != null) { removeCallbacks(recenterHold); recenterHold = null; }
                    if (threeFinger) {
                        long elapsed = e.getEventTime() - threeDownTime;
                        threeMoved |= threePointersMoved(e);
                        if (!threeMoved && elapsed >= 0 && elapsed < 420) {
                            setTouchLocked(!touchLocked);
                        }
                        threeFinger = false;
                        threeMoved = false;
                        twoFinger = false;
                        suppressUntilUp = true;
                        touching = true;
                        return true;
                    }
                    if (touchLocked) return true;
                    if (twoFinger) {
                        if (Math.hypot(averageX(e) - twoCenterX, averageY(e) - twoCenterY) > dp(28)) {
                            gestureTraveled = true;
                        }
                        cancelPickerHold();
                        // Keep the gesture in scroll mode until the last finger lifts.
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    touching = false;
                    if (threeFinger) {
                        threeFinger = false;
                        threeMoved = false;
                        return true;
                    }
                    if (touchLocked) return true;
                    android.util.Log.i("AirRemoteTouch", "up touch=" + touchMode
                            + " moved=" + moved + " stroke=" + touchStrokeActive);
                    if (dragHold != null) { removeCallbacks(dragHold); dragHold = null; }
                    if (activeSlider >= 0) {
                        ccSliderUp();
                        pendingSlider = -1;
                        return true;
                    }
                    if (pendingSlider >= 0) {
                        if (sliderHold != null) {
                            removeCallbacks(sliderHold);
                            sliderHold = null;
                        }
                        if (!moved) {
                            setSliderFromX(pendingSlider);
                            tapFeedback();
                            pendingSlider = -1;
                            return true;
                        }
                        pendingSlider = -1;
                    }
                    if (twoFinger) {
                        if (pickerHold != null) { removeCallbacks(pickerHold); pickerHold = null; }
                        long now = SystemClock.uptimeMillis();
                        if (!gestureTraveled && !pinching && !liveScrolled
                                && Math.abs(scrollTotal) < dp(24) && now - twoDownTime < 420) {
                            twoFinger = false;
                            pinching = false;
                            scrollTotal = 0;
                            scrollVel = 0;
                            scrollAxis = 0;
                            lastTwoTap = 0;
                            if (controlCenterView != null) dismissControlCenter();
                            else showControlCenter();
                            tapFeedback();
                            return true;
                        }
                        lastTwoTap = 0;
                        if (controlCenterView != null || glassesPicker != null || allAppsPicker != null) {
                            float pageDx = twoLastX - twoCenterX;
                            float pageDy = twoLastY - twoCenterY;
                            twoFinger = false;
                            pinching = false;
                            scrollTotal = scrollVel = 0;
                            scrollAxis = 0;
                            if (allAppsPicker != null && allApps != null
                                    && Math.abs(pageDx) > slop * 3f && Math.abs(pageDx) > Math.abs(pageDy) * 1.2f) {
                                int pages = Math.max(1, (allApps.size() + ALL_APPS_PAGE_SIZE - 1) / ALL_APPS_PAGE_SIZE);
                                int next = Math.max(0, Math.min(pages - 1, allAppsPage + (pageDx < 0 ? 1 : -1)));
                                if (next != allAppsPage) {
                                    allAppsPage = next;
                                    showAllAppsPage();
                                    tapFeedback();
                                }
                            }
                            return true;
                        }
                        if (streamTarget && pinching && twoStartGap > 0) {
                            Point s = glassesSize();
                            float cx = mappedX(twoCenterX);
                            float cy = mappedY(twoCenterY);
                            float sg = twoStartGap / Math.max(1, getWidth()) * s.x;
                            float eg = twoLastGap / Math.max(1, getWidth()) * s.x;
                            RemoteAccessibility svc = RemoteAccessibility.instance;
                            if (svc != null && glasses != null) {
                                svc.pinch(gestureDisplayId(), cx, cy, sg, eg, 300);
                            }
                        } else if (!pinching && Math.abs(scrollVel) > 0.10f
                                && now - scrollLastSend < 140) {
                            Point s = glassesSize();
                            float dist = Math.max(-s.y * .45f,
                                    Math.min(s.y * .45f, scrollVel * 260f));
                            if (scrollAxis == 2) {
                                sendHorizontalScrollAt(dist, twoLastX, twoLastY, 240);
                            } else {
                                sendScrollAt(dist, twoLastX, twoLastY, 240);
                            }
                            scrollIndicatorUntil = now + 800;
                            scrollThumb = Math.max(-1f, Math.min(1f,
                                    scrollThumb + dist * 0.003f));
                        }
                        twoFinger = false;
                        pinching = false;
                        scrollTotal = 0;
                        scrollVel = 0;
                        scrollAxis = 0;
                        return true;
                    }
                    if (dragHold != null) { removeCallbacks(dragHold); dragHold = null; }
                    if (dragMode) {
                        RemoteAccessibility active = RemoteAccessibility.instance;
                        if (active != null) active.endDrag();
                        dragMode = false;
                        return true;
                    }
                    boolean handledTouch = touchMode && touchHandled;
                    finishStroke();
                    if (handledTouch) {
                        touchHandled = false;
                        return true;
                    }
                    if (moved) {
                        if (touchMode && controlCenterView == null && glassesPicker == null
                                && allAppsPicker == null) {
                            RemoteAccessibility service = RemoteAccessibility.instance;
                            if (service != null && glasses != null) {
                                service.swipe(gestureDisplayId(), lastLiveX, lastLiveY,
                                        mappedX(e.getX()), mappedY(e.getY()), 50);
                            }
                        }
                    } else {
                        final float tx = touchMode ? mappedX(e.getX()) : cursorX;
                        final float ty = touchMode ? mappedY(e.getY()) : cursorY;
                        lastTwoTap = 0;
                        pendingTap = () -> {
                            pendingTap = null;
                            if (controlCenterView != null) {
                                handleControlCenterTap();
                                return;
                            }
                            if (glassesPicker == null && allAppsPicker == null && pad != null) {
                                if (tx < 280f && ty > 860f) {
                                    showControlCenter();
                                    return;
                                }
                            }
                            if (allAppsPicker != null) {
                                String[] app = pickerAppAt(tx, ty);
                                if (app == ALL_PREV) {
                                    if (allAppsPage > 0) { allAppsPage--; showAllAppsPage(); }
                                    return;
                                }
                                if (app == ALL_NEXT) {
                                    int pages = Math.max(1, (allApps.size() + ALL_APPS_PAGE_SIZE - 1) / ALL_APPS_PAGE_SIZE);
                                    if (allAppsPage < pages - 1) { allAppsPage++; showAllAppsPage(); }
                                    return;
                                }
                                if (app == ALL_BACK) {
                                    dismissAllAppsPicker();
                                    showGlassesPicker();
                                    return;
                                }
                                if (app != null) { launchApp(app[0], app[1]); return; }
                                return;
                            }
                            if (glassesPicker != null) {
                                String[] app = pickerAppAt(tx, ty);
                                if (app != null) {
                                    if (app == PC_STREAM) launchPcStream();
                                    else if (app == ALL_APPS) showAllApps();
                                    else if (app == CONTROL) showControlCenter();
                                    else if (app == SPATIAL) cycleSpatialMode();
                                    else launchApp(app[0], app[1]);
                                    return;
                                }
                            }
                            RemoteAccessibility service = RemoteAccessibility.instance;
                            if (service != null && glasses != null) {
                                service.tap(gestureDisplayId(), tx, ty);
                            }
                        };
                        pendingTap.run();
                    }
                    return true;

            }
            return super.onTouchEvent(e);
        }
    }
}
