package com.elytraed.airremote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.widget.LinearLayout;

/** LinearLayout that adds the Allo/tvOS hairline gradient border and inner highlight. */
public final class GlassCardLayout extends LinearLayout {
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    public GlassCardLayout(Context context) {
        super(context);
        setWillNotDraw(false);
        setOrientation(VERTICAL);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1.5f);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rect.set(0, 0, w, h);
        path.reset();
        path.addRoundRect(rect, 44, 44, Path.Direction.CW);
        border.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0x66FFFFFF, 0x0FFFFFFF, 0x26FFFFFF},
                new float[]{0f, .3f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        canvas.drawPath(path, border);
        Paint highlight = new Paint(Paint.ANTI_ALIAS_FLAG);
        highlight.setStyle(Paint.Style.STROKE);
        highlight.setStrokeWidth(1f);
        highlight.setShader(new LinearGradient(0, 0, 0, 22,
                0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(14, 1.5f, getWidth() - 14, 22), 22, 22, highlight);
    }
}
