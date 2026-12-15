package com.elytraed.airremote;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

/** Starts and tracks the shell helper that owns the virtual glasses display. */
public final class AirDisplayManager {
    private static final String TAG = "AirRemoteDisplay";
    private static Context context;
    private static Process helper;
    private static boolean starting;
    private static Runnable pendingLaunch;
    private static long generation = System.nanoTime() & Long.MAX_VALUE;
    private static final Handler main = new Handler(Looper.getMainLooper());

    public static synchronized void init(Context ctx) {
        if (context != null) return;
        context = ctx.getApplicationContext();
        Log.i(TAG, "init");
        AirDisplayProvider.setDisplayListener(() -> main.post(() -> {
            Log.i(TAG, "display ready id=" + AirDisplayProvider.getDisplayId());
            deliverReady();
        }));
        Shizuku.addBinderReceivedListenerSticky(() -> {
            Log.i(TAG, "shizuku binder received");
            ensureStarted(null);
        });
        Shizuku.addBinderDeadListener(() -> {
            Log.w(TAG, "shizuku binder dead");
            invalidateHelper(false);
        });
        Shizuku.addRequestPermissionResultListener((requestCode, grantResult) -> {
            Log.i(TAG, "shizuku permission result " + grantResult);
            if (grantResult == PackageManager.PERMISSION_GRANTED) ensureStarted(null);
        });
    }

    public static synchronized int displayId() {
        return isAlive(helper) ? AirDisplayProvider.getDisplayId() : 0;
    }

    public static boolean isReady() {
        return displayId() > 0;
    }

    public static boolean hasPermission() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void requestPermission() {
        try {
            if (Shizuku.pingBinder()) Shizuku.requestPermission(0);
        } catch (Throwable t) {
            Log.w(TAG, "requestPermission", t);
        }
    }

    /** Launches an app component directly on the virtual display as shell (bypasses HyperOS chain-start). */
    public static synchronized boolean launchApp(String component) {
        if (component == null || component.isEmpty()) return false;
        if (isAlive(helper) && AirDisplayProvider.getDisplayId() > 0) {
            try {
                helper.getOutputStream().write(("launchapp " + component + "\n").getBytes());
                helper.getOutputStream().flush();
                Log.i(TAG, "launchApp " + component);
                return true;
            } catch (Throwable t) {
                Log.w(TAG, "launchApp write failed", t);
            }
        }
        return false;
    }

    /** Force-stops a launch target through the shell helper (stops its audio too). */
    public static synchronized void forceStop(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        if (isAlive(helper)) {
            try {
                helper.getOutputStream().write(("stopapp " + pkg + "\n").getBytes());
                helper.getOutputStream().flush();
                Log.i(TAG, "forceStop " + pkg);
                return;
            } catch (Throwable t) {
                Log.w(TAG, "forceStop write failed", t);
            }
        }
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)
                    context.getSystemService(android.content.Context.ACTIVITY_SERVICE);
            if (am != null) am.killBackgroundProcesses(pkg);
        } catch (Throwable ignored) { }
    }

    /** Re-points an existing virtual display at a new TextureView surface. */
    public static synchronized void refreshSurface() {
        if (isAlive(helper)) {
            try {
                helper.getOutputStream().write("surface\n".getBytes());
                helper.getOutputStream().flush();
                return;
            } catch (Throwable t) {
                Log.w(TAG, "refreshSurface write failed", t);
            }
        }
        ensureStarted(null);
    }

    /** Starts the helper if needed. The callback fires once the display exists. */
    public static synchronized void ensureStarted(Runnable onReady) {
        if (onReady != null) pendingLaunch = onReady;
        if (isReady() && isAlive(helper)) {
            deliverReady();
            return;
        }
        if (starting || isAlive(helper)) return;
        if (!hasPermission()) {
            Log.i(TAG, "no shizuku permission");
            requestPermission();
            return;
        }
        Surface surface = AirDisplayProvider.getSurface();
        if (surface == null || !surface.isValid()) {
            Log.i(TAG, "no surface yet");
            return;
        }
        starting = true;
        long session = ++generation;
        AirDisplayProvider.beginSession(session);
        Log.i(TAG, "starting helper surface=" + surface + " valid=" + surface.isValid());
        new Thread(() -> startHelper(session), "air-display-start").start();
    }

    private static void startHelper(long session) {
        Process started = null;
        try {
            synchronized (AirDisplayManager.class) {
                if (session != generation || !starting) return;
            }
            String apk = context.getPackageManager()
                    .getApplicationInfo(context.getPackageName(), 0).sourceDir;
            String cmd = "CLASSPATH=" + apk
                    + " app_process /system/bin com.elytraed.airremote.ShellDisplayHelper "
                    + AirDisplayProvider.AUTHORITY + " " + session;
            Method newProcess = Shizuku.class.getDeclaredMethod("newProcess",
                    String[].class, String[].class, String.class);
            newProcess.setAccessible(true);
            Process p = (Process) newProcess.invoke(null,
                    new String[]{"sh", "-c", cmd}, null, null);
            started = p;
            if (p == null) throw new IllegalStateException("Shizuku newProcess returned null");
            synchronized (AirDisplayManager.class) {
                if (session != generation || !starting) {
                    p.destroy();
                    return;
                }
                helper = p;
                starting = false;
            }
            Log.i(TAG, "helper started");
            Thread out = new Thread(() -> read("helper", p.getInputStream()), "air-display-out");
            out.setDaemon(true);
            out.start();
            Thread err = new Thread(() -> read("helper-err", p.getErrorStream()), "air-display-err");
            err.setDaemon(true);
            err.start();
            main.post(AirDisplayManager::deliverReady);
            Thread monitor = new Thread(() -> {
                try { p.waitFor(); } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
                synchronized (AirDisplayManager.class) {
                    if (session == generation && helper == p) {
                        helper = null;
                        AirDisplayProvider.endSession();
                    }
                }
            }, "air-display-exit");
            monitor.setDaemon(true);
            monitor.start();
        } catch (Throwable t) {
            if (started != null) {
                try { started.destroy(); } catch (Throwable ignored) { }
            }
            synchronized (AirDisplayManager.class) {
                if (session == generation) {
                    starting = false;
                    helper = null;
                    AirDisplayProvider.endSession();
                }
            }
            Log.e(TAG, "helper start failed", t);
        }
    }

    private static boolean isAlive(Process process) {
        if (process == null) return false;
        try {
            process.exitValue();
            return false;
        } catch (IllegalThreadStateException running) {
            return true;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static void read(String tag, java.io.InputStream stream) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if ("helper".equals(tag)) Log.i(TAG, tag + ": " + line);
                else Log.w(TAG, tag + ": " + line);
            }
        } catch (Throwable ignored) { }
    }

    private static void deliverReady() {
        final Runnable ready;
        final long session;
        synchronized (AirDisplayManager.class) {
            if (!isReady()) return;
            ready = pendingLaunch;
            pendingLaunch = null;
            session = generation;
        }
        if (ready != null) main.post(() -> {
            synchronized (AirDisplayManager.class) {
                if (session != generation || !isReady()) return;
            }
            ready.run();
        });
    }

    public static void stop() {
        invalidateHelper(true);
    }

    private static void invalidateHelper(boolean clearSurface) {
        final Process previous;
        synchronized (AirDisplayManager.class) {
            ++generation;
            starting = false;
            pendingLaunch = null;
            previous = helper;
            helper = null;
            AirDisplayProvider.endSession();
            if (clearSurface) AirDisplayProvider.setSurface(null);
        }
        try {
            if (previous != null) {
                previous.getOutputStream().write("stop\n".getBytes());
                previous.getOutputStream().flush();
            }
        } catch (Throwable ignored) { }
        try {
            if (previous != null) previous.destroy();
        } catch (Throwable ignored) { }
    }

    private AirDisplayManager() { }
}
