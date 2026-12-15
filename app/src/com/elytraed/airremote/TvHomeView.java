package com.elytraed.airremote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Modern spatial-OS liquid-glass launcher drawn at 1920x1080. */
public final class TvHomeView extends View {
    public interface Listener {
        void onTvAction(String label, String action);
    }

    private static final class Item {
        String label;
        String action;
        Bitmap icon;
        int accent;
        float cx, cy, r;
        RectF rect;
        boolean glyph;
        boolean active;
    }

    private final List<Item> main = new ArrayList<>();
    private final List<Item> dock = new ArrayList<>();
    private final Listener listener;
    private final boolean ambient;
    private String spatialLabel;
    private boolean spatialActive;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            invalidate();
            ui.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000);
        }
    };
    private int hoveredIndex = -1;
    private long hoverChangedAt;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public TvHomeView(Context context, String[][] apps, boolean ambient, Listener listener) {
        this(context, apps, ambient, "Normal", false, listener);
    }

    public TvHomeView(Context context, String[][] apps, boolean ambient,
                      String spatialLabel, boolean spatialActive, Listener listener) {
        super(context);
        this.listener = listener;
        this.ambient = ambient;
        this.spatialLabel = spatialLabel == null ? "Normal" : spatialLabel;
        this.spatialActive = spatialActive;
        TvFonts.init(context);
        build(apps);
        setBackgroundColor(0xFF06080C);
    }

    public void setSpatialState(String label, boolean active) {
        this.spatialLabel = label == null ? "Normal" : label;
        this.spatialActive = active;
        for (Item item : dock) {
            if ("__spatial".equals(item.action)) {
                item.label = "Mode: " + this.spatialLabel;
                item.active = active;
            }
        }
        invalidate();
    }

    private void build(String[][] apps) {
        Context c = getContext();
        int count = Math.min(apps.length, 5);
        int totalMain = count + 1; // + PC Stream
        float spacing = totalMain >= 5 ? 290f : 310f;
        float startX = 960f - (totalMain - 1) * spacing / 2f;
        float shelfY = 515f;
        float iconR = 96f;

        for (int i = 0; i < count; i++) {
            Item item = new Item();
            item.label = apps[i][0];
            item.action = apps[i][1];
            item.icon = TvIcons.appIcon(c, apps[i][1]);
            item.accent = TvIcons.accent(item.icon, item.label);
            item.cx = startX + i * spacing;
            item.cy = shelfY;
            item.r = iconR;
            main.add(item);
        }

        Item pc = new Item();
        pc.label = "PC Stream";
        pc.action = "__pc";
        pc.icon = TvIcons.vector(c, R.drawable.ic_pc_stream, 0xFFFFFFFF);
        pc.glyph = true;
        pc.accent = 0xFF0A84FF;
        pc.cx = startX + count * spacing;
        pc.cy = shelfY;
        pc.r = iconR;
        main.add(pc);

        // Centered spatial bottom dock: All Apps | Spatial Mode | Control Center
        Item dockAll = new Item();
        dockAll.label = "All Apps";
        dockAll.action = "__all";
        dockAll.icon = TvIcons.vector(c, R.drawable.ic_all_apps, 0xFFFFFFFF);
        dockAll.glyph = true;
        dockAll.rect = new RectF(346f, 874f, 718f, 972f);
        dock.add(dockAll);

        Item dockSpatial = new Item();
        dockSpatial.label = "Mode: " + spatialLabel;
        dockSpatial.action = "__spatial";
        dockSpatial.icon = TvIcons.vector(c, R.drawable.ic_head, 0xFFFFFFFF);
        dockSpatial.glyph = true;
        dockSpatial.active = spatialActive;
        dockSpatial.rect = new RectF(742f, 874f, 1178f, 972f);
        dock.add(dockSpatial);

        Item dockControl = new Item();
        dockControl.label = "Control Center";
        dockControl.action = "__cc";
        dockControl.icon = TvIcons.vector(c, R.drawable.ic_sliders, 0xFFFFFFFF);
        dockControl.glyph = true;
        dockControl.rect = new RectF(1202f, 874f, 1574f, 972f);
        dock.add(dockControl);
    }

    private int batteryPct() {
        try {
            BatteryManager bm = (BatteryManager) getContext().getSystemService(Context.BATTERY_SERVICE);
            return bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ui.postDelayed(tick, 60_000 - System.currentTimeMillis() % 60_000);
    }

    @Override
    protected void onDetachedFromWindow() {
        ui.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        canvas.drawColor(0xFF05070B);
        float scale = Math.min(getWidth() / 1920f, getHeight() / 1080f);
        int save = canvas.save();
        canvas.translate((getWidth() - 1920f * scale) / 2f,
                (getHeight() - 1080f * scale) / 2f);
        canvas.scale(scale, scale);
        int w = 1920, h = 1080;
        long now = android.os.SystemClock.uptimeMillis();
        float hoverT = Math.max(0f, Math.min(1f, (now - hoverChangedAt) / 160f));
        if (hoverT < 1f) postInvalidateOnAnimation();

        if (ambient) {
            TvIcons.drawBitmapFill(canvas, TvIcons.ambient(getContext()), w, h);
            TvIcons.scrim(canvas, w, h, 0x5506080E, 0xDD05070B);
        } else {
            TvIcons.arBackdrop(canvas, w, h);
            TvIcons.scrim(canvas, w, h, 0x22000000, 0x9905070B);
        }

        // Subtle ambient top horizon bloom
        paint.setShader(new LinearGradient(0, 0, 0, 320,
                0x1A0A84FF, 0x00000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, 320, paint);
        paint.setShader(null);

        // Top-left spatial clock
        String time = new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
        String date = new SimpleDateFormat("EEEE, d MMM", Locale.US).format(new Date());
        TvIcons.text(canvas, time, 92, 162, 86f, 0xFFF5F5F7, Paint.Align.LEFT, true);
        TvIcons.text(canvas, date, 96, 206, 25f, 0xB3E8ECF4, Paint.Align.LEFT, false);

        // Top-right spatial status pill (battery + active spatial mode)
        int bat = batteryPct();
        String statusStr = (spatialActive ? "● " : "○ ") + spatialLabel
                + (bat >= 0 ? "   ·   " + bat + "%" : "");
        RectF statusPill = new RectF(1460f, 86f, 1828f, 152f);
        TvIcons.drawGlassPill(canvas, statusPill, 33f, false, 0);
        TvIcons.text(canvas, statusStr, statusPill.centerX(), statusPill.centerY() + 9f,
                24f, spatialActive ? 0xFF64D2FF : 0xE6F5F5F7, Paint.Align.CENTER, false);

        // Subtle glass shelf plate behind favorite apps
        RectF shelfPlate = new RectF(176f, 344f, 1744f, 728f);
        paint.setColor(0x1810141D);
        canvas.drawRoundRect(shelfPlate, 52f, 52f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setShader(new LinearGradient(shelfPlate.left, shelfPlate.top,
                shelfPlate.left, shelfPlate.bottom, 0x40FFFFFF, 0x10FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(shelfPlate, 52f, 52f, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);

        // Hero favorite apps
        for (Item item : main) {
            float hover = isHovered(item) ? hoverT : 0f;
            if (item.glyph) {
                TvIcons.drawGlyphIcon(canvas, item.icon, item.cx, item.cy, item.r,
                        item.accent, hover);
            } else {
                TvIcons.drawAppIcon(canvas, item.icon, item.cx, item.cy, item.r,
                        item.accent, hover, item.label);
            }
            TvIcons.labelEllipsized(canvas, item.label, item.cx, item.cy + item.r + 56f,
                    29f, hover > .4f ? 0xFFFFFFFF : 0xE6F5F5F7, Paint.Align.CENTER, 260f);
        }

        // Floating liquid-glass bottom dock
        RectF dockFrame = new RectF(320f, 852f, 1600f, 994f);
        paint.setColor(0x360C1018);
        canvas.drawRoundRect(dockFrame, 54f, 54f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setShader(new LinearGradient(dockFrame.left, dockFrame.top,
                dockFrame.left, dockFrame.bottom, 0x4DFFFFFF, 0x16FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(dockFrame, 54f, 54f, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);

        for (Item item : dock) {
            boolean hovered = isHovered(item);
            RectF r = item.rect;
            TvIcons.drawGlassPill(canvas, r, 40f, hovered, item.active ? 0xFF0A84FF : 0);
            Bitmap glyph = item.icon;
            if (glyph != null) {
                canvas.drawBitmap(glyph, null, new RectF(r.left + 30f, r.centerY() - 21f,
                        r.left + 72f, r.centerY() + 21f), new Paint(Paint.ANTI_ALIAS_FLAG
                        | Paint.FILTER_BITMAP_FLAG));
            }
            TvIcons.textEllipsized(canvas, item.label, r.left + 90f, r.centerY() + 10f, 27f,
                    0xFFF5F5F7, Paint.Align.LEFT, false, r.width() - 108f);
        }

        TvIcons.text(canvas, "2-finger tap: Controls   ·   Hold 2 fingers: Home   ·   Hold 3 fingers: Recenter",
                960, 1044, 20f, 0x80F5F5F7, Paint.Align.CENTER, false);
        canvas.restoreToCount(save);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP) {
            Item item = itemAt(event.getX(), event.getY());
            if (item != null && listener != null) {
                listener.onTvAction(item.label, item.action);
                return true;
            }
        }
        return true;
    }

    public String[] actionAt(float x, float y) {
        Item item = itemAt(x, y);
        return item == null ? null : new String[]{item.label, item.action};
    }

    public void setPointer(float x, float y) {
        Item item = itemAt(x, y);
        int index = item == null ? -1 : indexOf(item);
        if (index != hoveredIndex) {
            hoveredIndex = index;
            hoverChangedAt = android.os.SystemClock.uptimeMillis();
            invalidate();
        }
    }

    private int indexOf(Item item) {
        int i = main.indexOf(item);
        if (i >= 0) return i;
        i = dock.indexOf(item);
        return i >= 0 ? 200 + i : -1;
    }

    private boolean isHovered(Item item) {
        return hoveredIndex == indexOf(item);
    }

    private Item itemAt(float x, float y) {
        float scale = Math.min(getWidth() / 1920f, getHeight() / 1080f);
        if (scale <= 0) return null;
        x = (x - (getWidth() - 1920f * scale) / 2f) / scale;
        y = (y - (getHeight() - 1080f * scale) / 2f) / scale;
        for (Item item : dock) {
            if (item.rect != null && item.rect.contains(x, y)) return item;
        }
        for (Item item : main) {
            if (Math.abs(x - item.cx) <= item.r * 1.18f
                    && y >= item.cy - item.r * 1.15f
                    && y <= item.cy + item.r + 74f) return item;
        }
        return null;
    }
}
