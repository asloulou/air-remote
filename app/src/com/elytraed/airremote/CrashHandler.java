package com.elytraed.airremote;

import android.content.Context;
import android.content.Intent;

/** On an unexpected crash, ask the app to reopen its picker instead of leaving a mirror. */
public final class CrashHandler implements Thread.UncaughtExceptionHandler {
    private static boolean installed;
    private final Context context;
    private final Thread.UncaughtExceptionHandler previous;
    private CrashHandler(Context c, Thread.UncaughtExceptionHandler previous) {
        this.context = c.getApplicationContext();
        this.previous = previous;
    }
    public static synchronized void install(Context c) {
        if (installed) return;
        installed = true;
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(c, previous));
    }
    @Override public void uncaughtException(Thread thread, Throwable error) {
        try {
            Intent intent = new Intent(context, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            intent.putExtra("recover", true);
            context.startActivity(intent);
        } catch (Exception ignored) { }
        if (previous != null) previous.uncaughtException(thread, error);
        else android.os.Process.killProcess(android.os.Process.myPid());
    }
}
