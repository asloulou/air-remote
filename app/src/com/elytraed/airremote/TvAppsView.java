package com.elytraed.airremote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** tvOS-style paginated All Apps grid. */
public final class TvAppsView extends View {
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
        boolean enabled = true;
    }

    private static final int COLS = 5;
    private static final float DESIGN_WIDTH = 1920f;
    private static final float DESIGN_HEIGHT = 1080f;
    private final List<Item> items = new ArrayList<>();
    private final List<Item> footer = new ArrayList<>();
    private final Listener listener;
    private final boolean ambient;
    private final int page;
    private final int pages;
    private final int total;
    private int hoveredIndex = -1;
    private long hoverChangedAt;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public TvAppsView(Context context, String[][] apps, int page, int pages, int total,
                      boolean ambient, Listener listener) {
        super(context);
        this.ambient = ambient;
        TvFonts.init(context);
        this.page = page;
        this.pages = pages;
        this.total = total;
        this.listener = listener;
        build(apps);
        setBackgroundColor(0xFF0D0B09);
    }

    private void build(String[][] apps) {
        Context c = getContext();
        for (int i = 0; i < apps.length; i++) {
            Item item = new Item();
            item.label = apps[i][0];
            item.action = apps[i][1];
            item.icon = TvIcons.appIcon(c, apps[i][1]);
            item.accent = TvIcons.accent(item.icon, item.label);
            int col = i % COLS;
            int row = i / COLS;
            item.cx = 220f + col * 340f;
            item.cy = 280f + row * 210f;
            item.r = 68f;
            items.add(item);
        }
        footer.add(footerItem(c, "❮  Prev", "__prev", 200f, 620f));
        footer.add(footerItem(c, "App picker", "__back", 740f, 1180f));
        footer.add(footerItem(c, "Next  ❯", "__next", 1300f, 1720f));
        footer.get(0).enabled = page > 0;
        footer.get(2).enabled = page < pages - 1;
    }

    private Item footerItem(Context c, String label, String action, float left, float right) {
        Item item = new Item();
        item.label = label;
        item.action = action;
        item.rect = new RectF(left, 890f, right, 990f);
        return item;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        long now = android.os.SystemClock.uptimeMillis();
        float hoverT = Math.max(0f, Math.min(1f, (now - hoverChangedAt) / 160f));
        if (hoverT < 1f) postInvalidateOnAnimation();
        if (ambient) {
            TvIcons.drawBitmapFill(canvas, TvIcons.ambient(getContext()), w, h);
            TvIcons.scrim(canvas, w, h, 0x99000000, 0xE6000000);
        } else {
            TvIcons.arBackdrop(canvas, w, h);
            canvas.drawColor(0x55000000);
        }

        int save = canvas.save();
        float scale = layoutScale();
        canvas.translate((w - DESIGN_WIDTH * scale) / 2f,
                (h - DESIGN_HEIGHT * scale) / 2f);
        canvas.scale(scale, scale);

        TvIcons.text(canvas, "All Apps", 100, 130, 58f, 0xFFFBF7F0, Paint.Align.LEFT, true);
        TvIcons.text(canvas, "Page " + (page + 1) + " / " + pages + "   ·   " + total + " apps",
                100, 180, 24f, 0xCCE8E0D4, Paint.Align.LEFT, false);

        if (items.isEmpty()) {
            paint.setColor(0x1FFFFFFF);
            canvas.drawRoundRect(new RectF(480, 330, 1440, 680), 44, 44, paint);
            TvIcons.text(canvas, "No apps to show", 960, 475, 42f,
                    0xFFF5F5F7, Paint.Align.CENTER, false);
            TvIcons.text(canvas, "Return to the app picker to choose an app.", 960, 535, 24f,
                    0xB3F5F5F7, Paint.Align.CENTER, false);
        }

        for (Item item : items) {
            float hover = isHovered(item) ? hoverT : 0f;
            if (item.glyph) {
                TvIcons.drawGlyphIcon(canvas, item.icon, item.cx, item.cy, item.r,
                        item.accent, hover);
            } else {
                TvIcons.drawAppIcon(canvas, item.icon, item.cx, item.cy, item.r,
                        item.accent, hover, item.label);
            }
            TvIcons.labelEllipsized(canvas, item.label, item.cx, item.cy + item.r + 40,
                    24f, hover > .4f ? 0xFFFFFFFF : 0xE6F5F5F7, Paint.Align.CENTER, 300f);
        }

        for (Item item : footer) {
            boolean hovered = item.enabled && isHovered(item);
            RectF r = item.rect;
            TvIcons.drawGlassPill(canvas, r, 40f, hovered, 0);
            TvIcons.text(canvas, item.label, r.centerX(), r.centerY() + 10, 28f,
                    item.enabled ? 0xFFF5F5F7 : 0x4DF5F5F7, Paint.Align.CENTER, false);
        }
        TvIcons.text(canvas, "Swipe with two fingers to change page · Tap an app to open",
                960, 1044, 20f, 0x99F5F5F7, Paint.Align.CENTER, false);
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
        int i = items.indexOf(item);
        if (i >= 0) return i;
        i = footer.indexOf(item);
        return i >= 0 ? 100 + i : -1;
    }

    private boolean isHovered(Item item) {
        return hoveredIndex == indexOf(item);
    }

    private Item itemAt(float x, float y) {
        float scale = layoutScale();
        x = (x - (getWidth() - DESIGN_WIDTH * scale) / 2f) / scale;
        y = (y - (getHeight() - DESIGN_HEIGHT * scale) / 2f) / scale;
        if (x < 0 || x > DESIGN_WIDTH || y < 0 || y > DESIGN_HEIGHT) return null;
        for (Item item : footer) {
            if (item.enabled && item.rect.contains(x, y)) return item;
        }
        for (Item item : items) {
            float dx = x - item.cx;
            float dy = y - item.cy;
            if (dx * dx + dy * dy <= item.r * item.r * 1.45f * 1.45f
                    || (Math.abs(dx) <= 150f && dy >= item.r && dy <= item.r + 60f)) return item;
        }
        return null;
    }

    private float layoutScale() {
        return Math.max(.001f, Math.min(getWidth() / DESIGN_WIDTH,
                getHeight() / DESIGN_HEIGHT));
    }
}
