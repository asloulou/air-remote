package com.ffalcon.xr.sdk;

/* JADX INFO: loaded from: classes.dex */
public interface FxrConstant {
    public static final String ACTION_USB_PERMISSION = "com.ffalcon.xr.action.USB_PERMISSION";
    public static final String LOG_TAG = "FFalconXR";

    public interface EventCallbackType {
        public static final int IMUEvent = 0;
        public static final int StateEvent = 1;
        public static final int VsyncEvent = 2;
    }

    public interface FXRRuntimeStateType {
        public static final int kDevice = 0;
        public static final int kImu = 1;
    }

    public interface PanelColorAdjustOp {
        public static final int opColorEnhancementB = 8;
        public static final int opColorEnhancementG = 7;
        public static final int opColorEnhancementR = 6;
        public static final int opColorGainB = 5;
        public static final int opColorGainG = 4;
        public static final int opColorGainR = 3;
        public static final int opColorModePreview = 12;
        public static final int opColorTemperature = 10;
        public static final int opContrast = 9;
        public static final int opHue = 11;
        public static final int opLoad = 240;
        public static final int opLoad2 = 13;
        public static final int opReset = 254;
        public static final int opSave = 255;
        public static final int opSave2 = 15;
        public static final int opWhiteBalanceWx = 1;
        public static final int opWhiteBalanceWy = 2;
    }

    public interface PanelColorModeOp {
        public static final int colorModeEyeProtection = 3;
        public static final int colorModeSoft = 2;
        public static final int colorModeSplendid = 1;
        public static final int colorModeStandard = 0;
    }
}
