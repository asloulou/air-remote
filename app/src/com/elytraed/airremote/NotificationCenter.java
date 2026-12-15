package com.elytraed.airremote;

import android.app.Notification;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

/** Small bridge from the notification listener to the glasses overlay. */
final class NotificationCenter {
    static final class Item {
        String key;
        String pkg;
        String app;
        String title;
        String text;
        long time;
        Bitmap icon;
    }

    interface Listener {
        void onPosted(Item item);
        void onRemoved(String key);
    }

    private static volatile Listener listener;

    static void setListener(Listener value) {
        listener = value;
    }

    static void post(Context context, StatusBarNotification sbn) {
        if (sbn == null) return;
        String pkg = sbn.getPackageName();
        if (pkg == null || pkg.equals(context.getPackageName())) return;
        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) return;
        if ((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        if (sbn.isOngoing()) return;
        long now = System.currentTimeMillis();
        if (now - sbn.getPostTime() > 20_000L) return;
        CharSequence title = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (TextUtils.isEmpty(text)) text = notification.extras.getCharSequence(Notification.EXTRA_TEXT);
        if (TextUtils.isEmpty(title) && TextUtils.isEmpty(text)) return;

        Item item = new Item();
        item.key = sbn.getKey();
        item.pkg = pkg;
        item.time = sbn.getPostTime();
        item.title = title == null ? "" : title.toString();
        item.text = text == null ? "" : text.toString();
        try {
            PackageManager pm = context.getPackageManager();
            item.app = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Throwable t) {
            item.app = pkg;
        }
        item.icon = TvIcons.appIcon(context, pkg);
        Listener l = listener;
        if (l != null) l.onPosted(item);
    }

    static void removed(String key) {
        Listener l = listener;
        if (l != null) l.onRemoved(key);
    }

    private NotificationCenter() { }
}
