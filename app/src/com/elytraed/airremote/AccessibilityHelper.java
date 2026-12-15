package com.elytraed.airremote;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

/** Keeps the accessibility service enabled after MIUI/HyperOS disables it. */
public final class AccessibilityHelper {
    private AccessibilityHelper() { }

    public static String component(Context c) {
        return new ComponentName(c, RemoteAccessibility.class).flattenToString();
    }

    public static boolean canWrite(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isEnabled(Context c) {
        String current = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return current != null && current.contains(component(c));
    }

    private static volatile boolean rebinding;

    /** Force the system to unbind and rebind the service when MIUI leaves it in a crashed state. */
    public static void rebind(Context c, Runnable done) {
        if (!canWrite(c)) {
            if (done != null) done.run();
            return;
        }
        rebinding = true;
        Handler handler = new Handler(Looper.getMainLooper());
        try {
            String current = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String comp = component(c);
            String next = current == null ? "" : current.replace(comp, "");
            next = next.replaceAll("::+", ":").replaceAll("^:+|:+$", "");
            Settings.Secure.putString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next);
            Settings.Secure.putInt(c.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED, 0);
        } catch (Exception ignored) { }
        handler.postDelayed(() -> {
            rebinding = false;
            ensure(c);
            if (done != null) handler.postDelayed(done, 900);
        }, 600);
    }

    /** Append this service to the secure accessibility list, then turn accessibility on. */
    public static boolean ensure(Context c) {
        if (rebinding) return false;
        boolean listed = isEnabled(c);
        int enabled = 0;
        try {
            enabled = Settings.Secure.getInt(c.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED);
        } catch (Exception ignored) { }
        if (listed && enabled == 1) return true;
        try {
            if (!listed) {
                String current = Settings.Secure.getString(c.getContentResolver(),
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
                String next = (current == null || current.trim().isEmpty())
                        ? component(c) : current + ":" + component(c);
                Settings.Secure.putString(c.getContentResolver(),
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next);
            }
            Settings.Secure.putInt(c.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }
}
