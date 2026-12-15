package com.elytraed.airremote;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.view.Surface;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Runs as the shell user (started through Shizuku) and creates a public,
 * trusted, own-content virtual display backed by the SurfaceView surface that
 * Air Remote publishes through AirDisplayProvider.
 *
 * HyperOS 4 forces the HDMI glasses display into mirroring mode, which makes
 * canHostTasks false and blocks activity launches. A public own-content
 * virtual display has canHostTasks true and accepts normal app launches.
 */
public final class ShellDisplayHelper {
    private static final int FLAG_PUBLIC = 1;
    private static final int FLAG_PRESENTATION = 2;
    private static final int FLAG_OWN_CONTENT_ONLY = 8;
    private static final int FLAG_ROTATES_WITH_CONTENT = 128;
    private static final int FLAG_DESTROY_CONTENT_ON_REMOVAL = 256;
    private static final int FLAG_TRUSTED = 1024;

    private static volatile VirtualDisplay activeDisplay;
    private static volatile Provider activeProvider;
    private static volatile boolean shuttingDown;

    public static void main(String[] args) {
        VirtualDisplay display = null;
        Provider provider = null;
        String authority = args.length > 0 ? args[0] : AirDisplayProvider.AUTHORITY;
        try {
            long generation = args.length > 1 ? Long.parseLong(args[1]) : 0;
            if (generation <= 0) throw new IllegalArgumentException("Missing display session generation");
            if (Looper.myLooper() == null) Looper.prepareMainLooper();
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object thread = activityThread.getMethod("systemMain").invoke(null);
            Context system = (Context) activityThread.getMethod("getSystemContext").invoke(thread);
            Context shell = system.createPackageContext("com.android.shell", 0);
            provider = Provider.open(authority, generation);
            activeProvider = provider;

            Surface surface = waitForSurface(provider);
            if (surface == null) {
                System.out.println("NO_SURFACE");
                System.out.flush();
                return;
            }

            DisplayManager displays = (DisplayManager) shell.getSystemService(Context.DISPLAY_SERVICE);
            int flags = FLAG_PUBLIC | FLAG_PRESENTATION | FLAG_OWN_CONTENT_ONLY
                    | FLAG_ROTATES_WITH_CONTENT | FLAG_DESTROY_CONTENT_ON_REMOVAL | FLAG_TRUSTED;
            display = displays.createVirtualDisplay("Air Remote", 1920, 1080, 240,
                    surface, flags);
            if (display == null) {
                System.out.println("DISPLAY_NULL");
                System.out.flush();
                return;
            }
            int id = display.getDisplay().getDisplayId();
            activeDisplay = display;
            activeProvider = provider;
            Bundle result = new Bundle();
            result.putInt("id", id);
            Bundle accepted = provider.call("display", result);
            if (accepted == null || !accepted.getBoolean("ok", false)) return;
            System.out.println("READY " + id);
            System.out.flush();
            startWatchdog();

            // Keep the display alive while the app is alive. Shizuku gives us a
            // pipe on stdin; EOF (app process gone) ends the helper.
            BufferedReader input = new BufferedReader(new InputStreamReader(System.in));
            String line;
            while ((line = input.readLine()) != null) {
                String command = line.trim();
                if ("stop".equals(command)) break;
                if (command.startsWith("launchapp ")) {
                    String cmp = command.substring(10).trim();
                    if (cmp.matches("[A-Za-z0-9._/$]+") && activeDisplay != null) {
                        try {
                            int did = activeDisplay.getDisplay().getDisplayId();
                            Runtime.getRuntime().exec(new String[]{
                                    "am", "start", "--user", "0", "--display", String.valueOf(did),
                                    "-S", "--windowingMode", "1",
                                    "-a", "android.intent.action.MAIN",
                                    "-c", "android.intent.category.LAUNCHER",
                                    "-f", "0x10200000", "-n", cmp
                            });
                            System.out.println("LAUNCHED " + cmp + " display=" + did);
                            System.out.flush();
                        } catch (Throwable t) {
                            System.out.println("LAUNCH_ERR " + t);
                            System.out.flush();
                        }
                    }
                } else if (command.startsWith("stopapp ")) {
                    String pkg = command.substring(8).trim();
                    if (pkg.matches("[A-Za-z0-9._]+")) {
                        try {
                            Runtime.getRuntime().exec(new String[]{"am", "force-stop", "--user", "0", pkg});
                            System.out.println("STOPPED " + pkg);
                            System.out.flush();
                        } catch (Throwable t) {
                            System.out.println("STOP_ERR " + t);
                            System.out.flush();
                        }
                    }
                } else if ("surface".equals(command)) {
                    Surface next = waitForSurface(provider);
                    if (next != null && activeDisplay != null) {
                        try {
                            activeDisplay.setSurface(next);
                            System.out.println("SURFACE_SET");
                            System.out.flush();
                        } catch (Throwable t) {
                            System.out.println("SURFACE_SET_ERR " + t);
                            System.out.flush();
                        }
                    }
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
            System.out.println("HELPER_ERROR " + t);
            System.out.flush();
        } finally {
            shutdown();
        }
    }

    private static void startWatchdog() {
        Thread watchdog = new Thread(() -> {
            while (!shuttingDown) {
                try { Thread.sleep(2000); } catch (InterruptedException e) { break; }
                Provider provider = activeProvider;
                if (provider == null) break;
                try {
                    Bundle ping = provider.call("ping", null);
                    if (ping == null || !ping.getBoolean("alive", false)) break;
                } catch (Throwable t) {
                    break;
                }
            }
            shutdown();
            System.exit(0);
        }, "airremote-helper-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    private static synchronized void shutdown() {
        if (shuttingDown) return;
        shuttingDown = true;
        VirtualDisplay display = activeDisplay;
        activeDisplay = null;
        if (display != null) {
            try { display.release(); } catch (Throwable ignored) { }
        }
        Provider provider = activeProvider;
        activeProvider = null;
        if (provider != null) {
            try {
                Bundle clear = new Bundle();
                clear.putInt("id", 0);
                provider.call("display", clear);
            } catch (Throwable ignored) { }
            provider.close();
        }
    }

    private static Surface waitForSurface(Provider provider) {
        for (int i = 0; i < 50; i++) {
            try {
                Bundle bundle = provider.call("surface", null);
                if (bundle == null || !bundle.getBoolean("ok", false)) return null;
                if (bundle != null) {
                    Surface surface = (Surface) bundle.getParcelable("surface");
                    if (i == 0 || surface != null) {
                        System.out.println("SURFACE_TRY " + i + " bundle=" + (bundle != null)
                                + " surface=" + surface + " valid="
                                + (surface != null && surface.isValid()));
                        System.out.flush();
                    }
                    if (surface != null && surface.isValid()) return surface;
                }
            } catch (Throwable t) {
                System.out.println("SURFACE_ERR " + t);
                System.out.flush();
            }
            try { Thread.sleep(100); } catch (InterruptedException e) { return null; }
        }
        return null;
    }

    /** IContentProvider acquired the way the "content" shell command does it. */
    private static final class Provider {
        private final Object activityManager;
        private final IBinder token;
        private final Object contentProvider;
        private final Method callMethod;
        private final Object attributionSource;
        private final String authority;
        private final long generation;

        private Provider(Object activityManager, IBinder token, Object contentProvider,
                         Method callMethod, Object attributionSource, String authority,
                         long generation) {
            this.activityManager = activityManager;
            this.token = token;
            this.contentProvider = contentProvider;
            this.callMethod = callMethod;
            this.attributionSource = attributionSource;
            this.authority = authority;
            this.generation = generation;
        }

        static Provider open(String authority, long generation) throws Exception {
            Class<?> amClass = Class.forName("android.app.ActivityManager");
            Method getService = amClass.getDeclaredMethod("getService");
            getService.setAccessible(true);
            Object am = getService.invoke(null);

            Class<?> iam = Class.forName("android.app.IActivityManager");
            Method getProvider = null;
            for (Method m : iam.getMethods()) {
                if ("getContentProviderExternal".equals(m.getName())
                        && m.getParameterTypes().length == 4) {
                    getProvider = m;
                    break;
                }
            }
            if (getProvider == null) throw new NoSuchMethodException("getContentProviderExternal");

            IBinder token = new Binder();
            Object holder = getProvider.invoke(am, authority, 0, token, "*cmd*");
            if (holder == null) throw new IllegalStateException("No provider: " + authority);
            Field providerField = holder.getClass().getField("provider");
            Object provider = providerField.get(holder);

            Method call = null;
            for (Method m : provider.getClass().getMethods()) {
                if (!"call".equals(m.getName())) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 5 && p[0].getName().equals("android.content.AttributionSource")) {
                    call = m;
                    break;
                }
            }
            if (call == null) throw new NoSuchMethodException("IContentProvider.call");

            Class<?> asClass = Class.forName("android.content.AttributionSource");
            Constructor<?> ctor = null;
            for (Constructor<?> c : asClass.getDeclaredConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 4 && p[0] == int.class && p[1] == int.class
                        && p[2] == String.class) {
                    ctor = c;
                    break;
                }
                if (p.length == 3 && p[0] == int.class && p[1] == String.class) {
                    ctor = c;
                    break;
                }
            }
            if (ctor == null) throw new NoSuchMethodException("AttributionSource");
            ctor.setAccessible(true);
            Object attribution = ctor.getParameterTypes().length == 3
                    ? ctor.newInstance(2000, "com.android.shell", null)
                    : ctor.newInstance(2000, android.os.Process.myPid(), "com.android.shell", null);

            return new Provider(am, token, provider, call, attribution, authority, generation);
        }

        Bundle call(String method, Bundle extras) throws Exception {
            if (extras == null) extras = new Bundle();
            extras.putLong("generation", generation);
            return (Bundle) callMethod.invoke(contentProvider, attributionSource,
                    authority, method, null, extras);
        }

        void close() {
            try {
                Class<?> iam = Class.forName("android.app.IActivityManager");
                Method remove = iam.getMethod("removeContentProviderExternalAsUser",
                        String.class, IBinder.class, int.class);
                remove.invoke(activityManager, authority, token, 0);
            } catch (Throwable ignored) { }
        }
    }

    private ShellDisplayHelper() { }
}
