package com.ffalcon.xr.sdk.listener;

import com.ffalcon.xr.sdk.typedef.FXRDeviceInfo;

/* JADX INFO: loaded from: classes.dex */
public interface StateEventListener {
    void onAudioModeChanged();

    void onDeviceInfoResponseArrived(FXRDeviceInfo fXRDeviceInfo);

    void onGlassPlug();

    void onGlassSleep();

    void onGlassUnplug();

    void onGlassWakeup();

    void onLuminanceChanged();

    void onRightButtonClicked();

    void onRightButtonDoubleClicked();

    void onRightButtonLongClicked();

    void onScreenSizeChanged();

    void onVolumeChanged();
}
