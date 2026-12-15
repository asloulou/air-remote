package com.ffalcon.xr.sdk.listener;

/* JADX INFO: loaded from: classes.dex */
public interface XRLifecycleListener {
    void onReady();

    void onStart();

    void onStop();

    void onSuspend();
}
