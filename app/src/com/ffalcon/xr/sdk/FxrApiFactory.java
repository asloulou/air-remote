package com.ffalcon.xr.sdk;

import com.ffalcon.xr.server.FFalconXRServer;

/* JADX INFO: loaded from: classes.dex */
public final class FxrApiFactory {
    public static FxrApi obtain() {
        return FFalconXRServer.Get();
    }

    private FxrApiFactory() {
    }
}
