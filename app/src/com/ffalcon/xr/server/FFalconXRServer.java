package com.ffalcon.xr.server;

import android.content.Context;
import com.ffalcon.xr.sdk.FxrApi;

/** Minimal USB server for Air Remote; based on the vendor SDK. */
public final class FFalconXRServer extends FxrApi {
    private static final FFalconXRServer gServer;
    static {
        System.loadLibrary("FFalconXRServer");
        gServer = new FFalconXRServer();
    }
    public static FFalconXRServer Get() { return gServer; }
    public native int EstablishUsbConnection(int fd);
    public native void NotifyUsbDisconnected();
    private FFalconXRServer() { }
    @Override public void InitAndroid(Context context) { super.InitAndroid(context); }
    @Override public void UninitAndroid(Context context) { super.UninitAndroid(context); }
}
