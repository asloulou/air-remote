package com.elytraed.airremote;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.ffalcon.xr.server.FFalconXRServer;
import com.ffalcon.xr.sdk.FxrApi;
import com.ffalcon.xr.sdk.typedef.FXRDeviceInfo;
import com.ffalcon.xr.sdk.typedef.FXRPoseInfo;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Direct RayNeo panel control through the vendor USB SDK, isolated behind try/catch. */
public final class HardwareController {
    private static final String TAG = "AirRemoteHW";
    private static final String ACTION_USB_PERMISSION = "com.elytraed.airremote.USB_PERMISSION";
    private static Context app;
    private static UsbManager usb;
    private static volatile UsbDeviceConnection connection;
    private static volatile UsbDevice device;
    private static volatile UsbDevice connectingDevice;
    private static long usbGeneration;
    private static boolean initialized;
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static int pendingBrightness = -1;
    private static int pendingColor = -1;
    private static volatile int lastBrightness = 70;
    private static volatile int lastColorTemp = 50;
    private static final Runnable applyBrightness = () -> {
        int percent = pendingBrightness;
        worker.execute(() -> applyBrightnessNow(percent));
    };
    private static final Runnable applyColor = () -> {
        int value = pendingColor;
        worker.execute(() -> applyColorNow(value));
    };

    private static final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            try {
                String action = intent.getAction();
                if (ACTION_USB_PERMISSION.equals(action)) {
                    UsbDevice d = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                    boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                    if (granted && d != null) open(d);
                    else Log.w(TAG, "USB permission denied");
                } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                    findAndConnect();
                } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
                    UsbDevice detached = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                    synchronized (HardwareController.class) {
                        if ((device != null && device.equals(detached))
                                || (connectingDevice != null && connectingDevice.equals(detached))) {
                            disconnect();
                        }
                    }
                }
            } catch (Throwable t) {
                Log.e(TAG, "USB receiver failed", t);
            }
        }
    };

    private HardwareController() { }

    public static void init(Context context) {
        if (app != null) return;
        app = context.getApplicationContext();
        usb = (UsbManager) app.getSystemService(Context.USB_SERVICE);
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(ACTION_USB_PERMISSION);
            filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
            filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            Log.e(TAG, "USB receiver registration failed", t);
        }
        findAndConnect();
    }

    private static UsbDevice find() {
        if (usb == null) return null;
        for (UsbDevice d : usb.getDeviceList().values()) {
            int v = d.getVendorId(), p = d.getProductId();
            if ((v == 7099 || v == 14657) && p == 44880) return d;
        }
        return null;
    }

    private static synchronized void findAndConnect() {
        UsbDevice d = find();
        if (d == null) {
            Log.i(TAG, "RayNeo USB device not present");
            return;
        }
        if (!usb.hasPermission(d)) {
            PendingIntent pi = PendingIntent.getBroadcast(app, 0,
                    new Intent(ACTION_USB_PERMISSION).setPackage(app.getPackageName()),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            usb.requestPermission(d, pi);
            Log.i(TAG, "Requested USB permission");
            return;
        }
        open(d);
    }

    private static synchronized void open(UsbDevice d) {
        if (connection != null && device != null && device.equals(d)) return;
        if (d.equals(connectingDevice)) return;
        disconnect();
        connectingDevice = d;
        final long generation = usbGeneration;
        worker.execute(() -> {
            UsbDeviceConnection conn = null;
            boolean established = false;
            boolean adopted = false;
            try {
                synchronized (HardwareController.class) {
                    if (generation != usbGeneration) return;
                }
                conn = usb.openDevice(d);
                if (conn == null) {
                    Log.e(TAG, "openDevice returned null");
                    return;
                }
                synchronized (HardwareController.class) {
                    if (generation != usbGeneration) return;
                }
                if (!initialized) {
                    FFalconXRServer.Get().InitAndroid(app);
                    initialized = true;
                }
                int rc = FFalconXRServer.Get().EstablishUsbConnection(conn.getFileDescriptor());
                Log.i(TAG, "EstablishUsbConnection rc=" + rc);
                established = rc == 0;
                if (!established) return;
                synchronized (HardwareController.class) {
                    if (generation != usbGeneration) return;
                    connection = conn;
                    device = d;
                    connectingDevice = null;
                    adopted = true;
                }
                try {
                    FFalconXRServer.Get().AcquireDeviceInfo();
                    Thread.sleep(150);
                    FXRDeviceInfo info = FFalconXRServer.Get().FetchDeviceInfo();
                    if (info != null) {
                        int max = info.GetMaxLuminance();
                        if (max > 0) lastBrightness = Math.round(info.GetCurLuminance() * 100f / max);
                        if (info.GetPanelColorParams() != null
                                && info.GetPanelColorParams().colorTemperature > 0)
                            lastColorTemp = info.GetPanelColorParams().colorTemperature;
                        Log.i(TAG, "device info maxLum=" + max
                                + " curLum=" + info.GetCurLuminance()
                                + " colorTemp=" + lastColorTemp);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "device info read failed", t);
                }
            } catch (Throwable t) {
                Log.e(TAG, "USB connect failed", t);
            } finally {
                synchronized (HardwareController.class) {
                    if (generation == usbGeneration && d.equals(connectingDevice)) {
                        connectingDevice = null;
                    }
                }
                if (!adopted && conn != null) {
                    if (established) {
                        try { FFalconXRServer.Get().NotifyUsbDisconnected(); } catch (Throwable ignored) { }
                    }
                    try { conn.close(); } catch (Throwable ignored) { }
                }
            }
        });
    }

    private static synchronized void disconnect() {
        ++usbGeneration;
        connectingDevice = null;
        stopImu();
        UsbDeviceConnection previous = connection;
        connection = null;
        device = null;
        if (previous != null) {
            try { FFalconXRServer.Get().NotifyUsbDisconnected(); }
            catch (Throwable t) { Log.e(TAG, "USB disconnect failed", t); }
            try { previous.close(); }
            catch (Throwable t) { Log.e(TAG, "USB close failed", t); }
        }
    }

    public static boolean isConnected() { return connection != null; }

    public static int getBrightnessPercent() {
        return Math.max(10, Math.min(100, lastBrightness));
    }

    public static int getColorTemperature() {
        return Math.max(0, Math.min(100, lastColorTemp));
    }

    public static void setBrightness(int percent) {
        pendingBrightness = Math.max(0, Math.min(100, percent));
        main.removeCallbacks(applyBrightness);
        main.postDelayed(applyBrightness, 80);
    }

    private static void applyBrightnessNow(int percent) {
        {
            try {
                FxrApi api = FxrApi.Get();
                FXRDeviceInfo info = api.FetchDeviceInfo();
                int max = 100;
                if (info != null && info.GetMaxLuminance() > 0) max = info.GetMaxLuminance();
                int v = Math.max(0, Math.min(max, Math.round(percent / 100f * max)));
                api.PanelLuminanceSet((byte) v);
                api.PanelLuminanceSave();
                api.AcquireDeviceInfo();
                Thread.sleep(120);
                FXRDeviceInfo after = api.FetchDeviceInfo();
                lastBrightness = percent;
                Log.i(TAG, "brightness requested=" + percent + " max=" + max + " value=" + v
                        + " read=" + (after == null ? "null" : after.GetCurLuminance()));
            } catch (Throwable t) {
                Log.e(TAG, "setBrightness failed", t);
            }
        }
    }

    public static void setColorTemperature(int percent) {
        pendingColor = Math.max(0, Math.min(100, percent));
        main.removeCallbacks(applyColor);
        main.postDelayed(applyColor, 80);
    }

    private static void applyColorNow(int percent) {
        {
            try {
                FxrApi api = FxrApi.Get();
                int v = Math.max(0, Math.min(100, percent));
                api.PanelColorParmsAdjust(10, (byte) v, (byte) 0);
                api.PanelColorParmsAdjust(15, (byte) 1, (byte) 0);
                api.AcquireDeviceInfo();
                Thread.sleep(120);
                FXRDeviceInfo after = api.FetchDeviceInfo();
                lastColorTemp = v;
                Log.i(TAG, "color temperature requested=" + v + " read="
                        + (after == null || after.GetPanelColorParams() == null ? "null" : after.GetPanelColorParams().colorTemperature));
            } catch (Throwable t) {
                Log.e(TAG, "setColorTemperature failed", t);
            }
        }
    }

    public static void setPanelPower(boolean on) {
        worker.execute(() -> {
            try {
                FxrApi api = FxrApi.Get();
                if (on) api.PanelPowerOn();
                else api.PanelPowerOff();
                Log.i(TAG, "panel power=" + on);
            } catch (Throwable t) {
                Log.e(TAG, "panel power failed", t);
            }
        });
    }

    public static void setPanelFrameRate(int hz) {
        worker.execute(() -> {
            try {
                FxrApi.Get().PanelFrameRateSet((byte) hz);
                Log.i(TAG, "panel frame rate=" + hz);
            } catch (Throwable t) {
                Log.e(TAG, "panel frame rate failed", t);
            }
        });
    }

    public static void setPanelHdr(boolean on) {
        worker.execute(() -> {
            try {
                FxrApi api = FxrApi.Get();
                api.PanelSetHDRMode((byte) (on ? 1 : 0));
                api.PanelSetHighDynamicMode((byte) (on ? 1 : 0));
                Log.i(TAG, "panel hdr=" + on);
            } catch (Throwable t) {
                Log.e(TAG, "panel hdr failed", t);
            }
        });
    }

    public static void setPanelDistance(int value) {
        worker.execute(() -> {
            try {
                FxrApi.Get().PanelSetDistance((byte) value);
                Log.i(TAG, "panel distance=" + value);
            } catch (Throwable t) {
                Log.e(TAG, "panel distance failed", t);
            }
        });
    }

    public interface ImuListener {
        void onHead(float yawDegrees, float pitchDegrees, float rollDegrees);
    }

    private static volatile boolean imuRunning;

    /**
     * Samples the freshest fused head quaternion [x, y, z, w] directly from the
     * RayNeo SDK on the VSYNC thread (eliminates background-thread sleep jitter).
     */
    public static boolean sampleQuaternionNow(float[] outQuat4) {
        if (!imuRunning || connection == null || outQuat4 == null || outQuat4.length < 4) return false;
        try {
            FXRPoseInfo pose = FxrApi.Get().GetHeadTrackerPose();
            if (pose == null) return false;
            float[] q = pose.GetQuaternion();
            if (q == null || q.length < 4) return false;
            outQuat4[0] = q[0];
            outQuat4[1] = q[1];
            outQuat4[2] = q[2];
            outQuat4[3] = q[3];
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Opens the RayNeo SDK IMU for direct VSYNC-locked sampling. */
    public static synchronized boolean startImu(ImuListener listener) {
        if (connection == null) return false;
        if (imuRunning) return true;
        try {
            FxrApi api = FxrApi.Get();
            api.OpenIMU();
            api.RecenterHeadTracker();
            imuRunning = true;
            Log.i(TAG, "IMU opened (direct VSYNC mode)");
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "OpenIMU failed", t);
            imuRunning = false;
            return false;
        }
    }

    public static synchronized void stopImu() {
        if (!imuRunning) return;
        imuRunning = false;
        try { FxrApi.Get().CloseIMU(); } catch (Throwable ignored) { }
        Log.i(TAG, "IMU closed");
    }

    public static void recenterHead() {
        try { FxrApi.Get().RecenterHeadTracker(); } catch (Throwable ignored) { }
    }

    /**
     * The SDK fills its 4x4 matrix in column-major order; column 3 (m[8..10]) is +Z
     * (backward in right-handed camera space) and column 2 (m[4..6]) is +Y (up).
     */
    private static float[] matrixYawPitchRoll(float[] m) {
        float fx = m[8], fy = m[9], fz = m[10];
        float yaw = (float) -Math.toDegrees(Math.atan2(fx, fz));
        float pitch = (float) Math.toDegrees(Math.asin(Math.max(-1f, Math.min(1f, fy))));
        float roll = (float) Math.toDegrees(Math.atan2(m[4], m[5]));
        return new float[]{yaw, pitch, roll};
    }
}
