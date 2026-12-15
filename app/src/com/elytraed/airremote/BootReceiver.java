package com.elytraed.airremote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-enables the remote after a reboot when HyperOS cleared the accessibility setting. */
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            AccessibilityHelper.ensure(context);
        }
    }
}
