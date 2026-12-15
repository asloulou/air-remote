package com.ffalcon.xr.sdk.typedef;

/* JADX INFO: loaded from: classes.dex */
public class FXRDeviceInfo {
    public static final byte DEVICE_ARIES = 33;
    public static final byte DEVICE_ARIES1p5_SEEYA = 34;
    public static final byte DEVICE_ARIES1p5_SONY = 35;
    public static final byte DEVICE_ARIES1p8 = 36;
    public static final byte DEVICE_Gemini1p0 = 64;
    public static final byte DEVICE_Gemini2p0 = 65;
    public static final byte DEVICE_NEXTVIEWPRO = 32;
    public static final byte DEVICE_TAURUS = 48;
    public static final byte DEVICE_TAURUS1p5 = 49;
    public static final byte DEVICE_TAURUS2p0 = 53;
    public static final byte DEVICE_TAURUS2p0PRO = 56;
    public static final byte DEVICE_TAURUS3p0 = 54;
    public static final byte DEVICE_TAURUS3p0PRO = 55;
    private int audioMode;
    private int audioTubeMode;
    private byte cuType;
    private DEVICEFUNCSUPPORT deviceFuncSupport;
    private byte deviceType;
    private boolean dpStatus;
    private int firmwareVersion;
    private FOV fov;
    private int frameRate;
    private String glassesId;
    private boolean gsensorValid;
    private boolean lsensorValid;
    private int luminance;
    private String manufacturer;
    private int maxLuminance;
    private int maxVolume;
    private boolean msensorValid;
    private boolean muteMode;
    private PANELCOLORPARAMS panelColorParams;
    private int panelDistance;
    private int panelEnhance;
    private int panelHDREnabled;
    private int panelHDRMode;
    private int panelHighDynamic;
    private boolean psensorState;
    private boolean psensorValid;
    private int screenSize;
    private boolean sideBySide;
    private boolean supportPanelColorAdjust;
    private TIME time;
    private int volume;
    private boolean wakeUp;

    public int GetAudioMode() {
        return this.audioMode;
    }

    public boolean GetAudioTubeMode() {
        return this.audioTubeMode == 1;
    }

    public byte GetCuType() {
        return this.cuType;
    }

    public int GetCurLuminance() {
        return this.luminance;
    }

    public int GetCurVolume() {
        return this.volume;
    }

    public DEVICEFUNCSUPPORT GetDeviceFuncSupport() {
        return this.deviceFuncSupport;
    }

    public String GetDeviceID() {
        return this.glassesId;
    }

    public byte GetDeviceType() {
        return this.deviceType;
    }

    public boolean GetDisplayMode() {
        return this.sideBySide;
    }

    public boolean GetDpStatus() {
        return this.dpStatus;
    }

    public int GetFirmwareVersion() {
        return this.firmwareVersion;
    }

    public FOV GetFov() {
        return this.fov;
    }

    public int GetMaxLuminance() {
        return this.maxLuminance;
    }

    public int GetMaxVolume() {
        return this.maxVolume;
    }

    public boolean GetMuteModeState() {
        return this.muteMode;
    }

    public boolean GetPSensorState() {
        return this.psensorState;
    }

    public boolean GetPanelColorEnhance() {
        return this.panelEnhance == 1;
    }

    public PANELCOLORPARAMS GetPanelColorParams() {
        return this.panelColorParams;
    }

    public int GetPanelDistance() {
        return this.panelDistance;
    }

    public int GetPanelFrameRate() {
        return this.frameRate;
    }

    public boolean GetPanelHDREnabled() {
        return this.panelHDREnabled == 1;
    }

    public int GetPanelHDRMode() {
        return this.panelHDRMode;
    }

    public boolean GetPanelHighDynamic() {
        return this.panelHighDynamic == 1;
    }

    public int GetScreenSize() {
        return this.screenSize;
    }

    public TIME GetTime() {
        return this.time;
    }

    public boolean GetWakeup() {
        return this.wakeUp;
    }

    public boolean GetWhisper() {
        return this.audioMode == 1;
    }

    public boolean SupportPanelColorAdjust() {
        return this.supportPanelColorAdjust;
    }

    public static class TIME {
        public int day;
        public int month;
        public int year;

        TIME() {
        }
    }

    public static class FOV {
        public float horizontalLeft;
        public float horizontalRight;
        public float verticalDown;
        public float verticalUp;

        FOV() {
        }
    }

    public static class PANELCOLORPARAMS {
        public int colorEnhancementB;
        public int colorEnhancementG;
        public int colorEnhancementR;
        public int colorGainB;
        public int colorGainG;
        public int colorGainR;
        public int colorMode;
        public int colorTemperature;
        public int contrast;
        public int hue;
        public int whiteBalanceWx;
        public int whiteBalanceWy;

        PANELCOLORPARAMS() {
        }
    }

    public static class DEVICEFUNCSUPPORT {
        public boolean isSupportAccumaster;
        public boolean isSupportAccumasterModeChange;
        public boolean isSupportAccumasterModeEye;
        public boolean isSupportAudioDisable;
        public boolean isSupportAudioQuietMode;
        public boolean isSupportAudioSpatialMode;
        public boolean isSupportAudioTubeMode;
        public boolean isSupportAudioVolumeChange;
        public boolean isSupportFovGet;
        public boolean isSupportFps120;
        public boolean isSupportGetOrbit;
        public boolean isSupportGryoTempBias;
        public boolean isSupportGsensorAngelCorrect;
        public boolean isSupportGsensorRAW;
        public boolean isSupportLumChange;
        public boolean isSupportPanelColorEnhance;
        public boolean isSupportPanelDistanceAdjust;
        public boolean isSupportPanelDolbyLLDV;
        public boolean isSupportPanelHDR;
        public boolean isSupportPanelHighDynamic;
        public boolean isSupportPanelScreenSize;
        public boolean isSupportSideBySide;
        public boolean isSupportTimeSyncMsg;
        public boolean isSupportUserOrbit;

        DEVICEFUNCSUPPORT() {
        }
    }

    private FXRDeviceInfo() {
    }
}
