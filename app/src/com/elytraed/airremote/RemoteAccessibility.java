package com.elytraed.airremote;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import java.util.List;

/**
 * Draws the glasses pointer/mode dot, sends gestures to the glasses display, and
 * auto-approves HyperOS's "Chain start" launch confirmation. It never stores app content.
 */
public class RemoteAccessibility extends AccessibilityService {
    public static RemoteAccessibility instance;
    private static final int BLUE = 0xFF4DA3FF;
    private static final int PURPLE = 0xFFB06CFF;
    private static final String SECURITY = "com.miui.securitycenter";

    private WindowManager wm;
    private FrameLayout host;
    private Overlay overlay;
    private View panel;
    private int overlayDisplay = -1;
    private int overlayRetries;
    private final Handler handler = new Handler(Looper.getMainLooper());
    public interface EditableListener { void onEditableFocused(); }
    public volatile EditableListener editableListener;
    public volatile String targetPackage;
    private AccessibilityNodeInfo editableNode;
    private String lastEditableSignature;
    private final Handler infoHandler = new Handler(Looper.getMainLooper());
    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) updateTopInfo();
        }
    };
    private DragSession drag;
    private boolean chromeVisible = true;
    private boolean topInfoEnabled = true;
    private float veilAlpha;
    private android.animation.ValueAnimator veilAnim;
    private android.animation.ValueAnimator cursorAnim;
    private float lastPointerX = 960, lastPointerY = 540;
    private final Runnable hideCursor = new Runnable() {
        @Override public void run() {
            if (overlay == null || overlay.touchMode) return;
            if (cursorAnim != null) cursorAnim.cancel();
            cursorAnim = android.animation.ValueAnimator.ofFloat(overlay.cursorAlpha, 0f);
            cursorAnim.setDuration(260);
            cursorAnim.addUpdateListener(a -> {
                if (overlay != null) {
                    overlay.cursorAlpha = (float) a.getAnimatedValue();
                    overlay.showTopInfo = false;
                    overlay.invalidate();
                }
            });
            cursorAnim.start();
        }
    };

    private final class Overlay extends View {
        float cursorX = 960, cursorY = 540;
        float touchX = 960, touchY = 540;
        float cursorAlpha = 1f;
        boolean touchMode, touching;
        boolean showTopInfo;
        boolean hotspotVisible = true;
        boolean topInfoEnabled = true;
        float veil;
        String timeText = "";
        int batteryPct = -1;
        float dim;
        int tintColor;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Overlay(Context c) { super(c); setBackgroundColor(Color.TRANSPARENT); }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (veil > 0f) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (veil * 255), 0, 0, 0));
                c.drawRect(0, 0, w, h, p);
            }
            if (dim > 0f) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (dim * 180), 0, 0, 0));
                c.drawRect(0, 0, w, h, p);
            }
            if (tintColor != 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(tintColor);
                c.drawRect(0, 0, w, h, p);
            }
            if (showTopInfo && !touchMode) drawTopInfo(c, w);
        }

        private void drawHotspot(Canvas c, int w) {
            if (!hotspotVisible || touchMode) return;
            float left = w - 92, top = 58, right = w - 30, bottom = 120;
            boolean hot = cursorX >= left - 18 && cursorX <= right + 18
                    && cursorY >= top - 18 && cursorY <= bottom + 18;
            p.setStyle(Paint.Style.FILL);
            p.setColor(hot ? 0xE61C2A38 : 0x990B111A);
            c.drawRoundRect(left, top, right, bottom, 18, 18, p);
            if (hot) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f);
                p.setColor(0x887FE7E4);
                c.drawRoundRect(left - 1, top - 1, right + 1, bottom + 1, 19, 19, p);
                float lw = 196, lh = 46;
                float lx = left - lw - 14, ly = top + 5;
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xE60B111A);
                c.drawRoundRect(lx, ly, lx + lw, ly + lh, 20, 20, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f);
                p.setColor(0x33FFFFFF);
                c.drawRoundRect(lx, ly, lx + lw, ly + lh, 20, 20, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFF7F9FC);
                p.setTextSize(19);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                        android.graphics.Typeface.NORMAL));
                c.drawText("Control Center", lx + lw / 2f, ly + 29, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(hot ? 0xFFFFFFFF : 0xCCFFFFFF);
            for (int i = -1; i <= 1; i++) c.drawCircle(w - 61 + i * 15, 89, 3.6f, p);
        }

        private void drawTopInfo(Canvas c, int w) {
            if (!topInfoEnabled) return;
            String text = timeText.isEmpty() ? "--:--" : timeText;
            String battery = batteryPct >= 0 ? batteryPct + "%" : "";
            float width = 330;
            float left = (w - width) / 2f, top = 24, right = left + width, bottom = 116;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x88080D14);
            c.drawRoundRect(left, top, right, bottom, 26, 26, p);
            p.setColor(0xFFF4F8FC);
            p.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
            p.setTextSize(52);
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText(text, left + 30, 88, p);
            p.setTextSize(24);
            p.setColor(0xFF9FB3C4);
            p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(battery, right - 30, 84, p);
        }

        private void drawRing(Canvas c, float x, float y, int color) {
            drawRing(c, x, y, color, 1f);
        }

        private void drawRing(Canvas c, float x, float y, int color, float alpha) {
            p.setAlpha((int) (255 * Math.max(0f, Math.min(1f, alpha))));
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x99000000);
            c.drawCircle(x, y, 16, p);
            p.setColor(color);
            c.drawCircle(x, y, 5, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.5f);
            p.setColor(color);
            c.drawCircle(x, y, 13, p);
            p.setAlpha(255);
        }
    }

    @Override public void onServiceConnected() {
        instance = this;
        try {
            registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (Exception ignored) { }
        infoHandler.removeCallbacksAndMessages(null);
        infoHandler.post(topInfoTick);
    }

    private final Runnable topInfoTick = new Runnable() {
        @Override public void run() {
            updateTopInfo();
            infoHandler.postDelayed(this, 30_000);
        }
    };

    private void updateTopInfo() {
        if (overlay == null) return;
        overlay.timeText = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        try {
            BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
            overlay.batteryPct = bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        } catch (Exception ignored) { }
        overlay.invalidate();
    }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() {
        editableListener = null;
        infoHandler.removeCallbacksAndMessages(null);
        handler.removeCallbacks(hideCursor);
        if (cursorAnim != null) cursorAnim.cancel();
        try { unregisterReceiver(batteryReceiver); } catch (Exception ignored) { }
        hideOverlay();
        instance = null;
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getEventType() != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return;
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
            try {
                AccessibilityNodeInfo src = event.getSource();
                if (src != null && src.isEditable()) notifyEditable(src);
            } catch (Exception ignored) { }
        }
        CharSequence pkg = event.getPackageName();
        if (pkg != null && SECURITY.contentEquals(pkg)) {
            handler.postDelayed(this::approveChainStart, 250);
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            handler.postDelayed(() -> notifyEditable(findFocusedEditable()), 600);
        }
    }

    /** Clicks "Always allow" (or "Allow once") on HyperOS's chain-start dialog only. */
    private void approveChainStart() {
        try {
            SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
            for (int i = 0; i < all.size(); i++) {
                List<AccessibilityWindowInfo> windows = all.valueAt(i);
                if (windows == null) continue;
                for (AccessibilityWindowInfo window : windows) {
                    AccessibilityNodeInfo root = window.getRoot();
                    if (root == null) continue;
                    CharSequence pkg = root.getPackageName();
                    if (pkg == null || !SECURITY.contentEquals(pkg)) continue;
                    if (!contains(root, "Chain start") && !contains(root, "Allow Air Remote")) continue;
                    if (click(root, "Always allow") || click(root, "始终允许")
                            || click(root, "Allow once") || click(root, "仅允许一次")) return;
                }
            }
        } catch (Exception ignored) { }
    }

    private boolean contains(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        return nodes != null && !nodes.isEmpty();
    }

    private boolean click(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        if (nodes == null) return false;
        for (AccessibilityNodeInfo node : nodes) {
            AccessibilityNodeInfo clickable = node;
            while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
            if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            if (node.isClickable() && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        return false;
    }

    public String editableText() {
        AccessibilityNodeInfo n = findFocusedEditable();
        if (n == null || n.getText() == null) return null;
        return n.getText().toString();
    }

    public void setEditableText(String text) {
        AccessibilityNodeInfo n = findFocusedEditable();
        if (n == null) return;
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }

    public boolean sendEditableEnter() {
        AccessibilityNodeInfo n = findFocusedEditable();
        return n != null && n.performAction(
                AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
    }

    private boolean isOurs(AccessibilityNodeInfo node) {
        CharSequence pkg = node.getPackageName();
        return pkg != null && getPackageName().contentEquals(pkg);
    }

    public void resetEditableTracking() {
        lastEditableSignature = null;
    }

    private void notifyEditable(AccessibilityNodeInfo node) {
        if (node == null || !node.isEditable() || isOurs(node)) return;
        CharSequence pkg = node.getPackageName();
        if (targetPackage == null || pkg == null || !targetPackage.contentEquals(pkg)) return;
        String hint = node.getHintText() == null ? "" : node.getHintText().toString();
        String cls = node.getClassName() == null ? "" : node.getClassName().toString();
        String signature = node.getWindowId() + ":" + node.getViewIdResourceName() + ":" + cls + ":" + hint;
        if (signature.equals(lastEditableSignature)) return;
        lastEditableSignature = signature;
        editableNode = node;
        EditableListener listener = editableListener;
        if (listener != null) handler.post(listener::onEditableFocused);
    }

    private int glassesDisplayId() {
        int air = AirDisplayProvider.getDisplayId();
        if (air > 0) return air;
        int best = 0, bestWidth = 0;
        DisplayManager dm = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        for (Display d : dm.getDisplays()) {
            if (d.getDisplayId() == 0 || (d.getFlags() & Display.FLAG_PRIVATE) != 0 || !d.isValid()) continue;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            if (size.x >= 1920 && size.x > bestWidth) {
                best = d.getDisplayId();
                bestWidth = size.x;
            }
        }
        return best;
    }

    private AccessibilityNodeInfo findFocusedEditable() {
        try {
            SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
            int displayId = glassesDisplayId();
            List<AccessibilityWindowInfo> windows = displayId != 0 ? all.get(displayId) : null;
            if (windows == null) return null;
            for (AccessibilityWindowInfo window : windows) {
                AccessibilityNodeInfo root = window.getRoot();
                if (root == null) continue;
                AccessibilityNodeInfo focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if (focus != null && focus.isEditable() && isTarget(focus)) return focus;
                AccessibilityNodeInfo found = findEditable(root);
                if (found != null) return found;
            }
        } catch (Exception ignored) { }
        if (editableNode != null && editableNode.isEditable() && isTarget(editableNode)) return editableNode;
        return null;
    }

    private boolean isTarget(AccessibilityNodeInfo node) {
        if (node == null || isOurs(node)) return false;
        CharSequence pkg = node.getPackageName();
        return targetPackage != null && pkg != null && targetPackage.contentEquals(pkg);
    }

    private AccessibilityNodeInfo findEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isFocused() && isTarget(node)) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            AccessibilityNodeInfo found = findEditable(child);
            if (found != null) return found;
        }
        return null;
    }

    /** Clicks the "Exit" control in the RayNeo XR phone UI to leave 3D/VR mode. */
    public boolean clickXrExit() {
        try {
            SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
            for (int i = 0; i < all.size(); i++) {
                List<AccessibilityWindowInfo> windows = all.valueAt(i);
                if (windows == null) continue;
                for (AccessibilityWindowInfo window : windows) {
                    AccessibilityNodeInfo root = window.getRoot();
                    if (root == null) continue;
                    CharSequence pkg = root.getPackageName();
                    if (pkg == null || !pkg.toString().startsWith("com.tcl.xrmanager")) continue;
                    AccessibilityNodeInfo exit = findByDescription(root, "Exit");
                    if (exit == null) exit = findByText(root, "Exit");
                    if (exit == null) continue;
                    AccessibilityNodeInfo clickable = exit;
                    while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
                    if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                    if (exit.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                }
            }
        } catch (Exception ignored) { }
        return false;
    }

    private AccessibilityNodeInfo findByDescription(AccessibilityNodeInfo node, String text) {
        if (node == null) return null;
        CharSequence desc = node.getContentDescription();
        if (desc != null && text.contentEquals(desc)) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findByDescription(node.getChild(i), text);
            if (found != null) return found;
        }
        return null;
    }

    private AccessibilityNodeInfo findByText(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        return nodes == null || nodes.isEmpty() ? null : nodes.get(0);
    }

    private final class DragSession {
        int displayId;
        float x, y;
        GestureDescription.StrokeDescription stroke;
        boolean active;
    }

    public boolean startDrag(int displayId, float x, float y) {
        if (displayId <= 0) return false;
        if (drag != null && drag.active) endDrag();
        try {
            Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
            if (d == null) return false;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            x = Math.max(2, Math.min(size.x - 2, x));
            y = Math.max(2, Math.min(size.y - 2, y));
            Path p = new Path();
            p.moveTo(x, y);
            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 700, true);
            GestureDescription g = new GestureDescription.Builder().setDisplayId(displayId).addStroke(stroke).build();
            boolean ok = dispatchGesture(g, null, handler);
            android.util.Log.i("AirRemoteGesture", "startDrag display=" + displayId
                    + " x=" + x + " y=" + y + " ok=" + ok);
            if (!ok) return false;
            DragSession ds = new DragSession();
            ds.displayId = displayId; ds.x = x; ds.y = y; ds.stroke = stroke; ds.active = true;
            drag = ds;
            return true;
        } catch (Exception e) { return false; }
    }

    /** Starts a short continued stroke for live touch mode; the first move must follow within ~50 ms. */
    public boolean startTouch(int displayId, float x, float y) {
        if (displayId <= 0) return false;
        if (drag != null && drag.active) endDrag();
        try {
            Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
            if (d == null) return false;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            x = Math.max(2, Math.min(size.x - 2, x));
            y = Math.max(2, Math.min(size.y - 2, y));
            Path p = new Path();
            p.moveTo(x, y);
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(p, 0, 120, true);
            GestureDescription g = new GestureDescription.Builder()
                    .setDisplayId(displayId).addStroke(stroke).build();
            boolean ok = dispatchGesture(g, null, handler);
            android.util.Log.i("AirRemoteGesture", "startTouch display=" + displayId
                    + " x=" + x + " y=" + y + " ok=" + ok);
            if (!ok) return false;
            DragSession ds = new DragSession();
            ds.displayId = displayId; ds.x = x; ds.y = y; ds.stroke = stroke; ds.active = true;
            drag = ds;
            return true;
        } catch (Exception e) { return false; }
    }

    public boolean moveDrag(float x, float y) {
        DragSession ds = drag;
        if (ds == null || !ds.active) return false;
        try {
            Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(ds.displayId);
            if (d == null) return false;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            x = Math.max(2, Math.min(size.x - 2, x));
            y = Math.max(2, Math.min(size.y - 2, y));
            Path p = new Path();
            p.moveTo(ds.x, ds.y);
            p.lineTo(x, y);
            GestureDescription.StrokeDescription next = ds.stroke.continueStroke(p, 0, 50, true);
            GestureDescription g = new GestureDescription.Builder().setDisplayId(ds.displayId).addStroke(next).build();
            boolean ok = dispatchGesture(g, null, handler);
            android.util.Log.i("AirRemoteGesture", "moveDrag x=" + x + " y=" + y + " ok=" + ok);
            if (!ok) return false;
            ds.stroke = next; ds.x = x; ds.y = y;
            return true;
        } catch (Exception e) { return false; }
    }

    public boolean endDrag() {
        DragSession ds = drag;
        if (ds == null || !ds.active) return false;
        try {
            Path p = new Path();
            p.moveTo(ds.x, ds.y);
            p.lineTo(ds.x, ds.y);
            GestureDescription.StrokeDescription next = ds.stroke.continueStroke(p, 0, 50, false);
            GestureDescription g = new GestureDescription.Builder().setDisplayId(ds.displayId).addStroke(next).build();
            boolean ok = dispatchGesture(g, null, handler);
            android.util.Log.i("AirRemoteGesture", "endDrag ok=" + ok);
            ds.active = false; drag = null;
            return ok;
        } catch (Exception e) { drag = null; return false; }
    }

    private void ensureOverlay(int displayId) {
        if (overlay != null && overlayDisplay == displayId) return;
        hideOverlay();
        Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
        if (d == null) return;
        Context dc;
        try {
            dc = createWindowContext(d, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
        } catch (Throwable t) {
            dc = createDisplayContext(d);
        }
        wm = (WindowManager) dc.getSystemService(WINDOW_SERVICE);
        host = new FrameLayout(dc);
        host.setBackgroundColor(Color.TRANSPARENT);
        overlay = new Overlay(dc);
        overlay.cursorX = lastPointerX;
        overlay.cursorY = lastPointerY;
        overlay.hotspotVisible = chromeVisible;
        overlay.topInfoEnabled = topInfoEnabled;
        overlay.veil = veilAlpha;
        host.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT;
        try {
            wm.addView(host, lp);
            overlayDisplay = displayId;
            overlayRetries = 0;
            if (panel != null) {
                if (panel.getParent() instanceof android.view.ViewGroup) {
                    ((android.view.ViewGroup) panel.getParent()).removeView(panel);
                }
                host.addView(panel, 0, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                overlay.bringToFront();
            }
            updateTopInfo();
            showCursor();
        } catch (Exception e) {
            overlay = null;
            host = null;
            wm = null;
            overlayDisplay = -1;
            if (overlayRetries++ < 4) {
                final int retryDisplay = displayId;
                handler.postDelayed(() -> {
                    if (overlay == null) ensureOverlay(retryDisplay);
                }, 700);
            }
        }
    }

    public void hideOverlay() {
        if (host != null && wm != null) {
            try { wm.removeView(host); } catch (Exception ignored) { }
        }
        host = null;
        panel = null;
        overlay = null;
        wm = null;
        overlayDisplay = -1;
    }

    /** Adds an app-built control panel inside the accessibility overlay, below the cursor. */
    public boolean showPanel(int displayId, View view) {
        if (view == null) return false;
        ensureOverlay(displayId);
        if (host == null) return false;
        if (panel != null && panel != view) {
            try { host.removeView(panel); } catch (Exception ignored) { }
        }
        panel = view;
        if (panel.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) panel.getParent()).removeView(panel);
        }
        host.addView(panel, 0, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        return true;
    }

    public void removePanel() {
        if (host != null && panel != null) {
            try { host.removeView(panel); } catch (Exception ignored) { }
        }
        panel = null;
    }

    /** Removes the panel only if it is still the one the caller opened. */
    public void removePanelIf(View expected) {
        if (panel == null || panel != expected) return;
        if (host != null) {
            try { host.removeView(panel); } catch (Exception ignored) { }
        }
        panel = null;
    }

    public boolean isOverlayReady() { return overlay != null; }

    public void pointer(int displayId, float x, float y) {
        ensureOverlay(displayId);
        if (overlay == null) return;
        lastPointerX = x;
        lastPointerY = y;
        overlay.cursorX = x;
        overlay.cursorY = y;
        if (cursorAnim != null) cursorAnim.cancel();
        overlay.cursorAlpha = 1f;
        int h = overlay.getHeight();
        overlay.showTopInfo = overlay.topInfoEnabled && !overlay.touchMode && h > 0 && y < h * .11f;
        overlay.invalidate();
        handler.removeCallbacks(hideCursor);
        if (!overlay.touchMode) handler.postDelayed(hideCursor, 3500);
    }

    private void showCursor() {
        if (overlay == null) return;
        if (cursorAnim != null) cursorAnim.cancel();
        overlay.cursorAlpha = 1f;
        overlay.invalidate();
        handler.removeCallbacks(hideCursor);
        if (!overlay.touchMode) handler.postDelayed(hideCursor, 3500);
    }

    public void mode(int displayId, boolean touchMode) {
        ensureOverlay(displayId);
        if (overlay == null) return;
        overlay.touchMode = touchMode;
        overlay.touching = false;
        if (touchMode) {
            overlay.showTopInfo = false;
            overlay.cursorAlpha = 0f;
            handler.removeCallbacks(hideCursor);
        } else {
            showCursor();
        }
        overlay.invalidate();
    }

    public void setChromeVisible(boolean visible) {
        chromeVisible = visible;
        topInfoEnabled = visible;
        if (overlay == null) return;
        overlay.hotspotVisible = visible;
        overlay.topInfoEnabled = visible;
        if (!visible) overlay.showTopInfo = false;
        else showCursor();
        overlay.invalidate();
    }

    public void fadeVeil(float target, long duration) {
        float to = Math.max(0f, Math.min(.8f, target));
        if (veilAnim != null) veilAnim.cancel();
        veilAnim = android.animation.ValueAnimator.ofFloat(veilAlpha, to);
        veilAnim.setDuration(duration);
        veilAnim.addUpdateListener(a -> {
            veilAlpha = (float) a.getAnimatedValue();
            if (overlay != null) {
                overlay.veil = veilAlpha;
                overlay.invalidate();
            }
        });
        veilAnim.start();
    }

    public void setDim(float value) {
        if (overlay == null) return;
        overlay.dim = Math.max(0f, Math.min(.75f, value));
        overlay.invalidate();
    }

    public void setTint(int color) {
        if (overlay == null) return;
        overlay.tintColor = color;
        overlay.invalidate();
    }

    public float getDim() { return overlay == null ? 0f : overlay.dim; }

    public void touch(int displayId, float x, float y, boolean down) {
        ensureOverlay(displayId);
        if (overlay == null) return;
        overlay.touchX = x;
        overlay.touchY = y;
        overlay.touching = down;
        overlay.invalidate();
    }

    public boolean tap(int displayId, float x, float y) {
        return gesture(displayId, x, y, x, y, 60);
    }

    public boolean swipe(int displayId, float x, float y, float ex, float ey, long duration) {
        return gesture(displayId, x, y, ex, ey, duration);
    }

    /** Two parallel finger strokes, used by Moonlight's touchpad for scrolling. */
    public boolean twoFingerSwipe(int displayId, float x, float y, float dy, long duration) {
        return twoFingerSwipe(displayId, x, y, 0, dy, duration);
    }

    public boolean twoFingerSwipe(int displayId, float x, float y, float dx, float dy,
                                  long duration) {
        if (displayId <= 0) return false;
        try {
            Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
            if (d == null) return false;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            if (size.x <= 20 || size.y <= 20) return false;
            float gap = Math.max(30, Math.min(120, size.x * .04f));
            gap = Math.min(gap, (size.x - 20) / 2f);
            x = Math.max(10 + gap, Math.min(size.x - 10 - gap, x));
            float horizontalRoom = size.x - 20 - gap * 2f;
            dx = Math.max(-horizontalRoom, Math.min(horizontalRoom, dx));
            dy = Math.max(-(size.y - 20), Math.min(size.y - 20, dy));
            float startX = x - dx / 2f;
            float endX = x + dx / 2f;
            float shiftX = Math.max(0, 10 + gap - Math.min(startX, endX))
                    - Math.max(0, Math.max(startX, endX) - (size.x - 10 - gap));
            startX += shiftX;
            endX += shiftX;
            float start = y - dy / 2f;
            float end = y + dy / 2f;
            float shift = Math.max(0, 10 - Math.min(start, end))
                    - Math.max(0, Math.max(start, end) - (size.y - 10));
            start += shift;
            end += shift;
            Path p1 = new Path();
            p1.moveTo(startX - gap, start);
            p1.lineTo(endX - gap, end);
            Path p2 = new Path();
            p2.moveTo(startX + gap, start);
            p2.lineTo(endX + gap, end);
            GestureDescription g = new GestureDescription.Builder()
                    .setDisplayId(displayId)
                    .addStroke(new GestureDescription.StrokeDescription(p1, 0, duration))
                    .addStroke(new GestureDescription.StrokeDescription(p2, 0, duration))
                    .build();
            return dispatchGesture(g, null, handler);
        } catch (Exception e) {
            return false;
        }
    }

    /** Two fingers moving apart/together, used for pinch zoom in the stream. */
    public boolean pinch(int displayId, float cx, float cy, float startGap, float endGap, long duration) {
        if (displayId <= 0) return false;
        try {
            Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
            if (d == null) return false;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            if (size.x <= 20 || size.y <= 20) return false;
            startGap = Math.max(30, Math.min(size.x * .35f, startGap));
            endGap = Math.max(30, Math.min(size.x * .35f, endGap));
            float halfGap = Math.min(Math.max(startGap, endGap) / 2f, (size.x - 20) / 2f);
            startGap = Math.min(startGap, halfGap * 2f);
            endGap = Math.min(endGap, halfGap * 2f);
            cx = Math.max(10 + halfGap, Math.min(size.x - 10 - halfGap, cx));
            cy = Math.max(10, Math.min(size.y - 10, cy));
            Path p1 = new Path();
            p1.moveTo(Math.max(10, cx - startGap / 2f), cy);
            p1.lineTo(Math.max(10, cx - endGap / 2f), cy);
            Path p2 = new Path();
            p2.moveTo(Math.min(size.x - 10, cx + startGap / 2f), cy);
            p2.lineTo(Math.min(size.x - 10, cx + endGap / 2f), cy);
            GestureDescription g = new GestureDescription.Builder()
                    .setDisplayId(displayId)
                    .addStroke(new GestureDescription.StrokeDescription(p1, 0, duration))
                    .addStroke(new GestureDescription.StrokeDescription(p2, 0, duration))
                    .build();
            return dispatchGesture(g, null, handler);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean path(int displayId, float[] xs, float[] ys, long duration) {
        if (displayId <= 0 || xs == null || ys == null || xs.length == 0 || xs.length != ys.length) return false;
        if (xs.length == 1) return tap(displayId, xs[0], ys[0]);
        try {
            Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
            if (d == null) return false;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            Path p = new Path();
            for (int i = 0; i < xs.length; i++) {
                float x = Math.max(2, Math.min(size.x - 2, xs[i]));
                float y = Math.max(2, Math.min(size.y - 2, ys[i]));
                if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            GestureDescription g = new GestureDescription.Builder()
                    .setDisplayId(displayId)
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, Math.max(80, Math.min(2000, duration))))
                    .build();
            return dispatchGesture(g, null, handler);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean global(int action) {
        return performGlobalAction(action);
    }

    /** Back for the glasses display: click an in-app Back node, else use a left-edge gesture. */
    public boolean backOnDisplay(int displayId) {
        if (displayId <= 0) return false;
        try {
            android.util.SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
            List<AccessibilityWindowInfo> wins = all == null ? null : all.get(displayId);
            if (wins != null) {
                for (AccessibilityWindowInfo w : wins) {
                    AccessibilityNodeInfo root = w.getRoot();
                    if (root != null && clickBackNode(root, 0)) {
                        android.util.Log.i("AirRemoteBack", "clicked back node on display " + displayId);
                        return true;
                    }
                }
            }
        } catch (Throwable t) {
            android.util.Log.w("AirRemoteBack", "node back failed", t);
        }
        try {
            Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
            if (d == null) return false;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            Path p = new Path();
            p.moveTo(2, size.y * .5f);
            p.lineTo(size.x * .35f, size.y * .5f);
            GestureDescription g = new GestureDescription.Builder()
                    .setDisplayId(displayId)
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, 260))
                    .build();
            boolean ok = dispatchGesture(g, null, handler);
            android.util.Log.i("AirRemoteBack", "edge back ok=" + ok);
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean clickBackNode(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 14) return false;
        try {
            CharSequence desc = node.getContentDescription();
            CharSequence text = node.getText();
            if (node.isClickable() && (isBackLabel(desc) || isBackLabel(text))) {
                if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) {
                    boolean ok = clickBackNode(child, depth + 1);
                    child.recycle();
                    if (ok) return true;
                }
            }
        } catch (Throwable ignored) { }
        return false;
    }

    /** Match navigation labels, rather than content such as Playback or Feedback. */
    static boolean isBackLabel(CharSequence value) {
        if (value == null) return false;
        String label = value.toString().trim().replaceAll("\\s+", " ");
        return "Back".equalsIgnoreCase(label)
                || "Navigate up".equalsIgnoreCase(label)
                || "Go back".equalsIgnoreCase(label);
    }

    private boolean gesture(int displayId, float x, float y, float ex, float ey, long duration) {
        if (displayId <= 0) return false;
        try {
            Display d = ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
            if (d == null) return false;
            android.graphics.Point size = new android.graphics.Point();
            d.getRealSize(size);
            x = Math.max(2, Math.min(size.x - 2, x));
            ex = Math.max(2, Math.min(size.x - 2, ex));
            y = Math.max(2, Math.min(size.y - 2, y));
            ey = Math.max(2, Math.min(size.y - 2, ey));
            Path p = new Path();
            p.moveTo(x, y);
            if (x != ex || y != ey) p.lineTo(ex, ey);
            GestureDescription g = new GestureDescription.Builder()
                    .setDisplayId(displayId)
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, duration))
                    .build();
            boolean ok = dispatchGesture(g, null, handler);
            android.util.Log.i("AirRemoteGesture", "gesture display=" + displayId
                    + " from=" + x + "," + y + " to=" + ex + "," + ey + " ok=" + ok);
            return ok;
        } catch (Exception e) {
            android.util.Log.e("AirRemoteGesture", "gesture display=" + displayId, e);
            return false;
        }
    }
}
