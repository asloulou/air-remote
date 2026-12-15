package com.elytraed.airremote;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.InputStream;


/** Shared drawing helpers for the tvOS-style glasses UI. */
final class TvIcons {
    private static Bitmap ambient;

    static Bitmap ambient(Context context) {
        if (ambient != null) return ambient;
        try (InputStream in = context.getAssets().open("ambient.jpg")) {
            ambient = BitmapFactory.decodeStream(in);
        } catch (Throwable ignored) { }
        return ambient;
    }

    static Bitmap appIcon(Context context, String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        android.content.pm.PackageManager pm = context.getPackageManager();
        Drawable drawable = null;
        ApplicationInfo info = null;
        try { info = pm.getApplicationInfo(pkg, 0); } catch (Throwable ignored) { }
        if (info != null && info.icon != 0) {
            try {
                drawable = pm.getResourcesForApplication(info).getDrawable(info.icon, null);
            } catch (Throwable ignored) { }
        }
        if (drawable == null && info != null) {
            try { drawable = info.loadUnbadgedIcon(pm); } catch (Throwable ignored) { }
        }
        if (drawable == null) {
            try { drawable = pm.getApplicationIcon(pkg); } catch (Throwable ignored) { }
        }
        if (drawable == null) {
            try {
                android.content.Intent launch = pm.getLaunchIntentForPackage(pkg);
                if (launch != null) drawable = pm.getActivityIcon(launch);
            } catch (Throwable ignored) { }
        }
        if (drawable == null) return null;
        try {
            return bitmap(drawable, 256);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static Bitmap vector(Context context, int resId, int tint) {
        try {
            Drawable drawable = context.getDrawable(resId);
            if (drawable == null) return null;
            drawable = drawable.mutate();
            drawable.setTint(tint);
            return bitmap(drawable, 256);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap bitmap(Drawable drawable, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        drawable.setBounds(0, 0, size, size);
        drawable.draw(canvas);
        return out;
    }

    static int accent(Bitmap icon, String seed) {
        int fallback = palette(seed);
        if (icon == null) return fallback;
        long r = 0, g = 0, b = 0, n = 0;
        int step = Math.max(1, icon.getWidth() / 16);
        for (int y = 0; y < icon.getHeight(); y += step) {
            for (int x = 0; x < icon.getWidth(); x += step) {
                int c = icon.getPixel(x, y);
                int a = Color.alpha(c);
                if (a < 160) continue;
                r += Color.red(c);
                g += Color.green(c);
                b += Color.blue(c);
                n++;
            }
        }
        if (n == 0) return fallback;
        float[] hsv = new float[3];
        Color.RGBToHSV((int) (r / n), (int) (g / n), (int) (b / n), hsv);
        if (hsv[1] < 0.12f || hsv[2] < 0.10f) return fallback;
        hsv[1] = Math.max(0.45f, hsv[1]);
        hsv[2] = Math.max(0.45f, Math.min(0.92f, hsv[2]));
        return Color.HSVToColor(hsv);
    }

    private static int palette(String seed) {
        int h = seed == null ? 0 : seed.hashCode();
        int[] colors = {0xFF5B8DEF, 0xFF9B6BFF, 0xFF29B6A8, 0xFFE05A7A, 0xFFD8943A, 0xFF6A7C8F};
        return colors[Math.floorMod(h, colors.length)];
    }

    static void drawAppIcon(Canvas canvas, Bitmap icon, float cx, float cy, float r,
                            int accent, boolean hovered) {
        drawAppIcon(canvas, icon, cx, cy, r, accent, hovered ? 1f : 0f, null);
    }

    static void drawAppIcon(Canvas canvas, Bitmap icon, float cx, float cy, float r,
                            int accent, float hover) {
        drawAppIcon(canvas, icon, cx, cy, r, accent, hover, null);
    }

    static void drawAppIcon(Canvas canvas, Bitmap icon, float cx, float cy, float r,
                            int accent, float hover, String fallbackLabel) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float scale = 1f + .085f * hover;
        float rr = r * scale;
        float cr = rr * 0.48f;
        RectF dst = new RectF(cx - rr, cy - rr, cx + rr, cy + rr);

        // Ambient colored underglow on focus
        if (hover > .01f) {
            int glowAlpha = (int) (0x66 * hover);
            paint.setColor((glowAlpha << 24) | (accent & 0x00FFFFFF));
            paint.setShadowLayer(rr * 0.45f, 0, rr * 0.14f, (glowAlpha << 24) | (accent & 0x00FFFFFF));
            canvas.drawRoundRect(dst, cr, cr, paint);
            paint.clearShadowLayer();
        }

        // Soft drop shadow
        paint.setColor(0x55000000);
        paint.setShadowLayer(rr * 0.28f, 0, rr * 0.16f, 0xCC000000);
        canvas.drawRoundRect(new RectF(cx - rr * .95f, cy - rr * .92f, cx + rr * .95f, cy + rr * .98f),
                cr, cr, paint);
        paint.clearShadowLayer();

        if (icon == null) {
            paint.setShader(new LinearGradient(dst.left, dst.top, dst.right, dst.bottom,
                    lighten(accent, 0.28f), darken(accent, 0.38f), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(dst, cr, cr, paint);
            paint.setShader(null);
            if (fallbackLabel != null && !fallbackLabel.isEmpty()) {
                String ch = fallbackLabel.substring(0, 1).toUpperCase(java.util.Locale.US);
                text(canvas, ch, cx, cy + rr * 0.34f, rr * 0.92f, 0xFFF5F5F7, Paint.Align.CENTER, false);
            }
        } else {
            Path clip = new Path();
            clip.addRoundRect(dst, cr, cr, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            // Fill dark backing behind transparent icons
            paint.setColor(0xFF161A22);
            canvas.drawRoundRect(dst, cr, cr, paint);
            canvas.drawBitmap(icon, null, dst, new Paint(Paint.ANTI_ALIAS_FLAG
                    | Paint.FILTER_BITMAP_FLAG));
            // Subtle top glass specular sheen
            paint.setShader(new LinearGradient(dst.left, dst.top, dst.left, cy + rr * 0.15f,
                    0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(dst, cr, cr, paint);
            paint.setShader(null);
            canvas.restore();
        }

        // Specular hairline rim
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, rr * 0.022f));
        paint.setShader(new LinearGradient(dst.left, dst.top, dst.left, dst.bottom,
                hover > .5f ? 0xEEFFFFFF : 0x66FFFFFF,
                hover > .5f ? 0x55FFFFFF : 0x1AFFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(dst, cr, cr, paint);
        paint.setShader(null);
        if (hover > .01f) {
            paint.setStrokeWidth(Math.max(3.5f, rr * 0.032f));
            paint.setColor(((int) (0xDD * hover) << 24) | 0xFFFFFF);
            RectF ring = new RectF(dst.left - 8, dst.top - 8, dst.right + 8, dst.bottom + 8);
            canvas.drawRoundRect(ring, cr + 7, cr + 7, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    static void drawGlyphIcon(Canvas canvas, Bitmap glyph, float cx, float cy, float r,
                              int accent, boolean hovered) {
        drawGlyphIcon(canvas, glyph, cx, cy, r, accent, hovered ? 1f : 0f);
    }

    static void drawGlyphIcon(Canvas canvas, Bitmap glyph, float cx, float cy, float r,
                              int accent, float hover) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float scale = 1f + .085f * hover;
        float rr = r * scale;
        float cr = rr * 0.48f;
        RectF dst = new RectF(cx - rr, cy - rr, cx + rr, cy + rr);
        if (hover > .01f) {
            int glowAlpha = (int) (0x66 * hover);
            paint.setColor((glowAlpha << 24) | (accent & 0x00FFFFFF));
            paint.setShadowLayer(rr * 0.45f, 0, rr * 0.14f, (glowAlpha << 24) | (accent & 0x00FFFFFF));
            canvas.drawRoundRect(dst, cr, cr, paint);
            paint.clearShadowLayer();
        }
        paint.setColor(0x55000000);
        paint.setShadowLayer(rr * 0.28f, 0, rr * 0.16f, 0xCC000000);
        canvas.drawRoundRect(new RectF(cx - rr * .95f, cy - rr * .92f, cx + rr * .95f, cy + rr * .98f),
                cr, cr, paint);
        paint.clearShadowLayer();
        paint.setShader(new LinearGradient(dst.left, dst.top, dst.right, dst.bottom,
                lighten(accent, 0.26f), darken(accent, 0.36f), Shader.TileMode.CLAMP));
        canvas.drawRoundRect(dst, cr, cr, paint);
        paint.setShader(null);
        paint.setShader(new LinearGradient(dst.left, dst.top, dst.left, cy + rr * 0.2f,
                0x48FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(dst, cr, cr, paint);
        paint.setShader(null);
        if (glyph != null) {
            RectF gdst = new RectF(cx - rr * 0.48f, cy - rr * 0.48f,
                    cx + rr * 0.48f, cy + rr * 0.48f);
            canvas.drawBitmap(glyph, null, gdst, new Paint(Paint.ANTI_ALIAS_FLAG
                    | Paint.FILTER_BITMAP_FLAG));
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, rr * 0.022f));
        paint.setShader(new LinearGradient(dst.left, dst.top, dst.left, dst.bottom,
                hover > .5f ? 0xEEFFFFFF : 0x66FFFFFF,
                hover > .5f ? 0x55FFFFFF : 0x1AFFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(dst, cr, cr, paint);
        paint.setShader(null);
        if (hover > .01f) {
            paint.setStrokeWidth(Math.max(3.5f, rr * 0.032f));
            paint.setColor(((int) (0xDD * hover) << 24) | 0xFFFFFF);
            RectF ring = new RectF(dst.left - 8, dst.top - 8, dst.right + 8, dst.bottom + 8);
            canvas.drawRoundRect(ring, cr + 7, cr + 7, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    static void drawGlassPill(Canvas canvas, RectF r, float radius, boolean hovered, int activeAccent) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (activeAccent != 0) {
            int alpha = hovered ? 0xDD : 0xAA;
            p.setColor((alpha << 24) | (activeAccent & 0x00FFFFFF));
        } else {
            p.setColor(hovered ? 0x42FFFFFF : 0x221B202A);
        }
        canvas.drawRoundRect(r, radius, radius, p);
        p.setShader(new LinearGradient(r.left, r.top, r.left, r.top + r.height() * 0.55f,
                hovered ? 0x33FFFFFF : 0x1EFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, radius, radius, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(hovered ? 2.2f : 1.4f);
        p.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                hovered ? 0xDDFFFFFF : 0x55FFFFFF,
                hovered ? 0x44FFFFFF : 0x18FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, radius, radius, p);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    static void drawRailButton(Canvas canvas, Bitmap glyph, float cx, float cy, float r,
                               boolean hovered) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(hovered ? 0x55FFFFFF : 0x33FFFFFF);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(hovered ? 0xAAFFFFFF : 0x44FFFFFF);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        if (glyph != null) {
            RectF dst = new RectF(cx - r * 0.48f, cy - r * 0.48f,
                    cx + r * 0.48f, cy + r * 0.48f);
            canvas.drawBitmap(glyph, null, dst, new Paint(Paint.ANTI_ALIAS_FLAG
                    | Paint.FILTER_BITMAP_FLAG));
        }
    }

    static void label(Canvas canvas, String text, float cx, float cy, float size,
                      int color, Paint.Align align) {
        labelEllipsized(canvas, text, cx, cy, size, color, align, Float.MAX_VALUE);
    }

    static void labelEllipsized(Canvas canvas, String text, float cx, float cy, float size,
                               int color, Paint.Align align, float maxWidth) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(TvFonts.medium());
        paint.setTextSize(size);
        paint.setTextAlign(align);
        paint.setColor(color);
        paint.setShadowLayer(7, 0, 2, 0xCC000000);
        canvas.drawText(ellipsize(text, paint, maxWidth), cx, cy, paint);
    }

    static void text(Canvas canvas, String text, float x, float y, float size,
                     int color, Paint.Align align, boolean light) {
        textEllipsized(canvas, text, x, y, size, color, align, light, Float.MAX_VALUE);
    }

    static void textEllipsized(Canvas canvas, String text, float x, float y, float size,
                              int color, Paint.Align align, boolean light, float maxWidth) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(light ? TvFonts.light() : TvFonts.medium());
        paint.setTextSize(size);
        paint.setTextAlign(align);
        paint.setColor(color);
        paint.setShadowLayer(6, 0, 2, 0x99000000);
        canvas.drawText(ellipsize(text, paint, maxWidth), x, y, paint);
    }

    private static String ellipsize(String text, Paint paint, float maxWidth) {
        if (text == null || maxWidth <= 0f) return "";
        if (paint.measureText(text) <= maxWidth) return text;
        return TextUtils.ellipsize(text, new TextPaint(paint), maxWidth,
                TextUtils.TruncateAt.END).toString();
    }

    static int lighten(int color, float amount) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[2] = Math.min(1f, hsv[2] + amount);
        return Color.HSVToColor(hsv);
    }

    static int darken(int color, float amount) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[2] = Math.max(0f, hsv[2] - amount);
        return Color.HSVToColor(hsv);
    }

    /** Blank AR-style space: black OLED, faint blue horizon, perspective floor grid. */
    static void arBackdrop(Canvas canvas, int w, int h) {
        canvas.drawColor(0xFF000000);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new android.graphics.RadialGradient(w / 2f, h * 0.44f, h * 0.95f,
                new int[]{0x332C5F9E, 0x14122A44, 0x00000000}, new float[]{0f, .45f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        float horizon = h * 0.58f;
        paint.setShader(new LinearGradient(0, horizon - 3, 0, horizon + 3,
                0x003FA8E0, 0x553FA8E0, Shader.TileMode.CLAMP));
        canvas.drawRect(0, horizon - 3, w, horizon + 3, paint);
        paint.setShader(null);

        Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setColor(0x183FA8E0);
        grid.setStrokeWidth(1.5f);
        for (int i = -14; i <= 14; i++) {
            canvas.drawLine(w / 2f + i * 62f, horizon, w / 2f + i * 300f, h, grid);
        }
        for (int j = 1; j <= 7; j++) {
            float t = j / 7f;
            float y = horizon + (h - horizon) * t * t;
            canvas.drawLine(0, y, w, y, grid);
        }

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.5f);
        ring.setColor(0x1F6FC7FF);
        canvas.drawCircle(w / 2f, 520, 430, ring);
        ring.setColor(0x12FFFFFF);
        canvas.drawCircle(w / 2f, 520, 470, ring);

        paint.setShader(new LinearGradient(0, 0, 0, h, 0x66000000, 0x00000000,
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h * 0.28f, paint);
        paint.setShader(new LinearGradient(0, h * 0.62f, 0, h, 0x00000000, 0x99000000,
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, h * 0.62f, w, h, paint);
    }

    static void scrim(Canvas canvas, int w, int h, int top, int bottom) {
        Paint paint = new Paint();
        paint.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
    }

    static void drawBitmapFill(Canvas canvas, Bitmap bitmap, int w, int h) {
        if (bitmap == null) {
            canvas.drawColor(0xFF0E0C0A);
            return;
        }
        RectF dst = new RectF(0, 0, w, h);
        canvas.drawBitmap(bitmap, null, dst, new Paint(Paint.ANTI_ALIAS_FLAG
                | Paint.FILTER_BITMAP_FLAG));
    }

    private TvIcons() { }
}
