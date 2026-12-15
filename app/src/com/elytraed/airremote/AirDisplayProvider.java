package com.elytraed.airremote;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;
import android.view.Surface;

/**
 * Shares the glasses SurfaceView surface with the shell helper that creates the
 * secondary virtual display, and receives the created display id back.
 */
public final class AirDisplayProvider extends ContentProvider {
    public static final String AUTHORITY = "com.elytraed.airremote.airdisplay";
    public static final String URI = "content://" + AUTHORITY;

    private static volatile Surface surface;
    private static volatile int displayId;
    private static long sessionGeneration;
    private static volatile int width = 1920;
    private static volatile int height = 1080;
    private static volatile int density = 240;
    private static volatile Runnable displayListener;

    public static synchronized void setSurface(Surface value) {
        surface = value;
    }

    public static synchronized void clearSurface(Surface expected) {
        if (surface == expected) surface = null;
    }

    public static synchronized void beginSession(long generation) {
        sessionGeneration = generation;
        displayId = 0;
    }

    public static synchronized void endSession() {
        sessionGeneration = 0;
        displayId = 0;
    }

    public static Surface getSurface() {
        return surface;
    }

    public static int getDisplayId() {
        return displayId;
    }

    public static void setDisplayListener(Runnable listener) {
        displayListener = listener;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        checkCaller();
        android.util.Log.i("AirDisplayProvider", "call " + method + " caller=" + Binder.getCallingUid());
        Bundle out = new Bundle();
        Runnable ready = null;
        synchronized (AirDisplayProvider.class) {
            long generation = extras == null ? 0 : extras.getLong("generation", 0);
            if (generation <= 0 || generation != sessionGeneration) {
                out.putBoolean("ok", false);
                out.putBoolean("alive", false);
                return out;
            }
            out.putBoolean("ok", true);
            if ("surface".equals(method)) {
                out.putParcelable("surface", surface);
                out.putInt("width", width);
                out.putInt("height", height);
                out.putInt("density", density);
            } else if ("display".equals(method)) {
                displayId = Math.max(0, extras.getInt("id", 0));
                if (displayId > 0) ready = displayListener;
            } else if ("ping".equals(method)) {
                out.putBoolean("alive", true);
            }
        }
        if (ready != null) ready.run();
        return out;
    }

    private static void checkCaller() {
        int uid = Binder.getCallingUid();
        if (uid != 0 && uid != Process.SYSTEM_UID && uid != 2000 && uid != Process.myUid()) {
            throw new SecurityException("AirDisplayProvider caller denied: " + uid);
        }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
