package com.elytraed.airremote;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Single presentation window on the glasses. It owns the virtual-display
 * output TextureView and a transparent UI layer used by the home, All apps
 * and control centre. Sharing one window avoids HyperOS rejecting a second
 * presentation on the mirrored HDMI display.
 */
public final class AirScreenPresentation extends Presentation {
    private FrameLayout root;
    private FrameLayout spatialStage;
    private FrameLayout uiLayer;
    private FrameLayout tintLayer;
    private FrameLayout hudLayer;
    private FrameLayout notificationLayer;
    private android.widget.LinearLayout notificationStack;
    private TextureView surfaceView;
    private SpatialCursorView appCursorView;
    private SpatialCursorView uiCursorView;
    private android.view.Surface surface;
    private final android.os.Handler cursorHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable fadeCursor = () -> {
        if (appCursorView != null) appCursorView.animate().alpha(0f).setDuration(240).start();
        if (uiCursorView != null) uiCursorView.animate().alpha(0f).setDuration(240).start();
    };

    public AirScreenPresentation(Context outer, Display display) {
        super(outer, display);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT);
        getWindow().setGravity(Gravity.TOP | Gravity.LEFT);

        root = new FrameLayout(getContext());
        root.setBackgroundColor(Color.BLACK);
        root.setClipChildren(false);

        spatialStage = new FrameLayout(getContext());
        spatialStage.setBackgroundColor(Color.TRANSPARENT);
        spatialStage.setCameraDistance(16000f * getContext().getResources().getDisplayMetrics().density);
        root.addView(spatialStage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        surfaceView = new TextureView(getContext());
        surfaceView.setOpaque(true);
        surfaceView.setFocusable(false);
        surfaceView.setClickable(false);
        surfaceView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        surfaceView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
                surface = new android.view.Surface(texture);
                AirDisplayProvider.setSurface(surface);
                AirDisplayManager.refreshSurface();
            }

            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
                AirDisplayProvider.setSurface(surface);
                AirDisplayManager.refreshSurface();
            }

            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                AirDisplayProvider.clearSurface(surface);
                if (surface != null) {
                    try { surface.release(); } catch (Throwable ignored) { }
                    surface = null;
                }
                return true;
            }

            @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) { }
        });
        spatialStage.addView(surfaceView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        tintLayer = new FrameLayout(getContext());
        tintLayer.setBackgroundColor(Color.TRANSPARENT);
        tintLayer.setVisibility(View.GONE);
        tintLayer.setClickable(false);
        tintLayer.setFocusable(false);
        spatialStage.addView(tintLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        appCursorView = new SpatialCursorView(getContext(), true);
        appCursorView.setVisibility(View.GONE);
        spatialStage.addView(appCursorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        uiLayer = new FrameLayout(getContext());
        uiLayer.setBackgroundColor(Color.TRANSPARENT);
        uiLayer.setVisibility(View.GONE);
        root.addView(uiLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        uiLayer.bringToFront();

        hudLayer = new FrameLayout(getContext());
        hudLayer.setBackgroundColor(Color.TRANSPARENT);
        hudLayer.setVisibility(View.GONE);
        hudLayer.setClickable(false);
        hudLayer.setFocusable(false);
        root.addView(hudLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        hudLayer.bringToFront();

        notificationLayer = new FrameLayout(getContext());
        notificationLayer.setBackgroundColor(Color.TRANSPARENT);
        notificationLayer.setVisibility(View.GONE);
        notificationLayer.setClickable(false);
        notificationLayer.setFocusable(false);
        notificationStack = new android.widget.LinearLayout(getContext());
        notificationStack.setOrientation(android.widget.LinearLayout.VERTICAL);
        notificationStack.setGravity(android.view.Gravity.END);
        FrameLayout.LayoutParams stackLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP | android.view.Gravity.RIGHT);
        stackLp.setMargins(0, 24, 24, 0);
        notificationLayer.addView(notificationStack, stackLp);
        root.addView(notificationLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        notificationLayer.bringToFront();

        uiCursorView = new SpatialCursorView(getContext(), false);
        root.addView(uiCursorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        uiCursorView.bringToFront();

        setContentView(root);
    }

    /** Updates the modern pointer cursor inside the app stage (when an app is active) or UI layer. */
    public void setPointer(float x, float y, boolean appActive) {
        if (appCursorView == null || uiCursorView == null) return;
        cursorHandler.removeCallbacks(fadeCursor);
        if (appActive) {
            uiCursorView.setVisibility(View.GONE);
            appCursorView.setVisibility(View.VISIBLE);
            appCursorView.animate().cancel();
            appCursorView.setAlpha(1f);
            appCursorView.setPos(x, y);
            appCursorView.bringToFront();
        } else {
            appCursorView.setVisibility(View.GONE);
            uiCursorView.setVisibility(View.VISIBLE);
            uiCursorView.animate().cancel();
            uiCursorView.setAlpha(1f);
            uiCursorView.setPos(x, y);
            uiCursorView.bringToFront();
        }
        cursorHandler.postDelayed(fadeCursor, 3500);
    }

    /** Applies 3DoF spatial screen transform (Fixed / Follow modes) to the virtual display stage. */
    public void setSpatialTransform(float tx, float ty, float rotX, float rotY, float rotZ, float scale) {
        setSpatialTransform(tx, ty, rotX, rotY, rotZ, scale, true);
    }

    public void setSpatialTransform(float tx, float ty, float rotX, float rotY, float rotZ,
                                    float scale, boolean visible) {
        if (spatialStage == null) return;
        spatialStage.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        if (!visible) return;
        spatialStage.setPivotX(spatialStage.getWidth() / 2f);
        spatialStage.setPivotY(spatialStage.getHeight() / 2f);
        spatialStage.setTranslationX(tx);
        spatialStage.setTranslationY(ty);
        spatialStage.setRotationX(rotX);
        spatialStage.setRotationY(rotY);
        spatialStage.setRotation(rotZ);
        spatialStage.setScaleX(scale);
        spatialStage.setScaleY(scale);
    }

    /** Resets spatial transform back to Normal 0DoF full-screen. */
    public void resetSpatialTransform() {
        setSpatialTransform(0f, 0f, 0f, 0f, 0f, 1f, true);
    }

    /** Sleek modern angled pointer arrow + proximity-only bottom-left Control Center button. */
    private static final class SpatialCursorView extends View {
        private final boolean showBottomLeftCc;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path arrow = new android.graphics.Path();
        private float cx = 960f, cy = 540f;

        SpatialCursorView(Context context, boolean showBottomLeftCc) {
            super(context);
            this.showBottomLeftCc = showBottomLeftCc;
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            // Crisp modern macOS / visionOS style pointer arrow with tip at (0, 0)
            arrow.moveTo(0f, 0f);
            arrow.lineTo(0f, 34f);
            arrow.lineTo(8.5f, 26.5f);
            arrow.lineTo(14.5f, 39.5f);
            arrow.lineTo(19.5f, 37.2f);
            arrow.lineTo(13.5f, 24.2f);
            arrow.lineTo(24.5f, 24.2f);
            arrow.close();
        }

        void setPos(float x, float y) {
            cx = x;
            cy = y;
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float sx = w / 1920f, sy = h / 1080f;
            float px = cx * sx, py = cy * sy;

            // Proximity-only bottom-left Control Center button (appears smoothly when cursor approaches)
            if (showBottomLeftCc && cx < 380f && cy > 740f) {
                float dist = (float) Math.hypot(Math.max(0f, cx - 120f), Math.max(0f, 960f - cy));
                float prox = Math.max(0f, Math.min(1f, 1f - dist / 280f));
                if (prox > 0.02f) {
                    boolean hot = cx < 280f && cy > 860f;
                    int bgAlpha = (int) ((hot ? 0xEC : 0xC4) * prox);
                    int strokeAlpha = (int) ((hot ? 0xCC : 0x66) * prox);
                    int fgAlpha = (int) (0xFF * prox);
                    float left = 32f * sx, bottom = h - 32f * sy;
                    float bw = (hot ? 236f : 84f) * sx, bh = 72f * sy;
                    android.graphics.RectF rect = new android.graphics.RectF(left, bottom - bh, left + bw, bottom);
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    paint.setColor((bgAlpha << 24) | (hot ? 0x1A283B : 0x0E121A));
                    canvas.drawRoundRect(rect, 36f * sx, 36f * sy, paint);
                    paint.setStyle(android.graphics.Paint.Style.STROKE);
                    paint.setStrokeWidth(2.0f * sx);
                    paint.setColor((strokeAlpha << 24) | (hot ? 0x64D2FF : 0xFFFFFF));
                    canvas.drawRoundRect(rect, 36f * sx, 36f * sy, paint);
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    paint.setColor((fgAlpha << 24) | 0xF5F5F7);
                    float dotY = rect.centerY();
                    for (int i = 0; i < 3; i++) {
                        canvas.drawCircle(left + (26f + i * 16f) * sx, dotY, 4.0f * sx, paint);
                    }
                    if (hot) {
                        paint.setTextSize(22f * sx);
                        paint.setTypeface(TvFonts.medium());
                        paint.setTextAlign(android.graphics.Paint.Align.LEFT);
                        canvas.drawText("Controls", left + 84f * sx, dotY + 8f * sy, paint);
                    }
                }
            }

            // Modern crisp pointer arrow with tip at exact (px, py)
            canvas.save();
            canvas.translate(px, py);
            float scale = Math.max(0.85f, sx);
            canvas.scale(scale, scale);

            // Soft dark outer shadow/stroke for crisp contrast on bright & dark content
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeWidth(4.2f);
            paint.setColor(0xD9000000);
            canvas.drawPath(arrow, paint);

            // Luminous white fill
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(0xFFF8FAFC);
            canvas.drawPath(arrow, paint);
            canvas.restore();
        }
    }

    /** Screen tint above the app and below the Air Remote UI. */
    public void setTint(int argb) {
        if (tintLayer == null) return;
        tintLayer.setBackgroundColor(argb);
        tintLayer.setVisibility(Color.alpha(argb) == 0 ? View.GONE : View.VISIBLE);
    }

    /** Snapshot of the live virtual-display TextureView for the control-center preview. */
    public android.graphics.Bitmap preview(int width, int height) {
        try {
            if (surfaceView != null && surfaceView.isAvailable()) {
                return surfaceView.getBitmap(width, height);
            }
        } catch (Throwable ignored) { }
        return null;
    }

    public void showUi(View view) {
        if (uiLayer == null || view == null) return;
        view.animate().cancel();
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
        uiLayer.removeAllViews();
        uiLayer.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        uiLayer.setVisibility(View.VISIBLE);
        uiLayer.bringToFront();
        if (uiCursorView != null) uiCursorView.bringToFront();
        view.setAlpha(0f);
        view.setTranslationY(18f);
        view.setScaleX(.996f);
        view.setScaleY(.996f);
        view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(260)
                .setInterpolator(new android.view.animation.PathInterpolator(.16f, 1f, .3f, 1f))
                .start();
    }

    public void showHud(View view) {
        if (hudLayer == null || view == null) return;
        hudLayer.removeAllViews();
        hudLayer.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        hudLayer.setVisibility(View.VISIBLE);
        hudLayer.bringToFront();
        if (uiCursorView != null) uiCursorView.bringToFront();
        view.setAlpha(0f);
        view.setTranslationY(-24f);
        view.animate().alpha(1f).translationY(0f).setDuration(260)
                .setInterpolator(new android.view.animation.PathInterpolator(.16f, 1f, .3f, 1f))
                .start();
    }

    public void hideHud() {
        if (hudLayer == null) return;
        hudLayer.removeAllViews();
        hudLayer.setVisibility(View.GONE);
    }

    public void hideHudAnimated() {
        View view = hudLayer == null || hudLayer.getChildCount() == 0
                ? null : hudLayer.getChildAt(0);
        if (view == null) {
            hideHud();
            return;
        }
        view.animate().alpha(0f).translationY(-16f).setDuration(220)
                .withEndAction(this::hideHud).start();
    }

    public void showNotification(String key, View view) {
        if (notificationLayer == null || notificationStack == null || view == null) return;
        view.setTag(key);
        view.setClickable(false);
        view.setFocusable(false);
        android.widget.LinearLayout.LayoutParams lp =
                new android.widget.LinearLayout.LayoutParams(600,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, 10);
        notificationStack.addView(view, lp);
        while (notificationStack.getChildCount() > 3) {
            notificationStack.removeViewAt(0);
        }
        notificationLayer.setVisibility(View.VISIBLE);
        notificationLayer.bringToFront();
        if (uiCursorView != null) uiCursorView.bringToFront();
        view.setAlpha(0f);
        view.setTranslationX(70f);
        view.setScaleX(.97f);
        view.setScaleY(.97f);
        view.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                .setDuration(320)
                .setInterpolator(new android.view.animation.PathInterpolator(.16f, 1f, .3f, 1f))
                .start();
    }

    public void removeNotification(String key) {
        if (notificationStack == null) return;
        for (int i = notificationStack.getChildCount() - 1; i >= 0; i--) {
            View child = notificationStack.getChildAt(i);
            if (key != null && key.equals(child.getTag())) {
                child.animate().alpha(0f).translationX(60f).scaleX(.97f).scaleY(.97f)
                        .setDuration(220)
                        .withEndAction(() -> {
                            notificationStack.removeView(child);
                            if (notificationStack.getChildCount() == 0
                                    && notificationLayer != null) {
                                notificationLayer.setVisibility(View.GONE);
                            }
                        }).start();
                return;
            }
        }
    }

    public void clearNotifications() {
        if (notificationStack == null) return;
        notificationStack.removeAllViews();
        if (notificationLayer != null) notificationLayer.setVisibility(View.GONE);
    }

    public void hideUi() {
        if (uiLayer == null) return;
        uiLayer.removeAllViews();
        uiLayer.setVisibility(View.GONE);
    }

    public void hideUiAnimated() {
        View view = getUi();
        if (view == null) {
            hideUi();
            return;
        }
        view.animate().alpha(0f).translationY(12f).scaleX(.99f).scaleY(.99f)
                .setDuration(180)
                .withEndAction(() -> {
                    if (getUi() == view) hideUi();
                }).start();
    }

    public View getUi() {
        return uiLayer == null || uiLayer.getChildCount() == 0 ? null : uiLayer.getChildAt(0);
    }
}
