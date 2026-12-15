package com.elytraed.airremote;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

/** System notification listener used by the glasses notification panel. */
public final class NotificationRelay extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            NotificationCenter.post(this, sbn);
        } catch (Throwable t) {
            Log.w("AirRemoteNotify", "post failed", t);
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        try {
            if (sbn != null) NotificationCenter.removed(sbn.getKey());
        } catch (Throwable ignored) { }
    }

    @Override
    public void onListenerConnected() {
        Log.i("AirRemoteNotify", "listener connected");
    }
}
