package com.elytraed.airremote;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/** Full-screen blank AR backdrop used behind the glass panels. */
public final class ArBackdropView extends View {
    public ArBackdropView(Context context) {
        super(context);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        TvIcons.arBackdrop(canvas, getWidth(), getHeight());
    }
}
