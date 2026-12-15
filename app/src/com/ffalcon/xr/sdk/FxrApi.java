package com.ffalcon.xr.sdk;

import android.content.Context;
import com.ffalcon.xr.sdk.listener.IMUEventListener;
import com.ffalcon.xr.sdk.listener.StateEventListener;
import com.ffalcon.xr.sdk.listener.VsyncEventListener;
import com.ffalcon.xr.sdk.listener.XRLifecycleListener;
import com.ffalcon.xr.sdk.typedef.FXRDeviceInfo;
import com.ffalcon.xr.sdk.typedef.FXRPoseInfo;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* JADX INFO: loaded from: classes.dex */
public abstract class FxrApi {
    private static FxrApi gApi;
    protected final List<XRLifecycleListener> mLifecycleListenerList = new ArrayList();
    private final List<IMUEventListener> mIMUEventListenerList = new ArrayList();
    private final List<StateEventListener> mStateEventListenerList = new ArrayList();
    private final List<VsyncEventListener> mVsyncEventListenerList = new ArrayList();

    private native void EnablePSensorDetect(byte b);

    private native boolean InitJNI(Context context);

    private native void RegisterCallback(int i);

    private native void UnRegisterCallback(int i);

    public native void AcquireDeviceInfo();

    public native FXRDeviceInfo AcquireDeviceInfoSync(int i);

    public native void AudioSetTubeMode(byte b);

    public native void CloseIMU();

    public native void DisableWheelKeySideBySide(byte b);

    public native void EnableAudio(byte b, byte b2);

    public native void EnableAudioPersistence(byte b);

    public native FXRDeviceInfo FetchDeviceInfo();

    public native Object GetConfiguration(String str);

    public native FXRPoseInfo GetHeadTrackerPose();

    public native FXRPoseInfo GetHeadTrackerPose9X();

    public native int GetHeadTrackerStatus();

    public native float GetMagFieldStrength();

    public native int GetMagSensorAccuracy();

    public native FXRPoseInfo GetMobileTrackerPose();

    public native float GetNineAxisAzimuth();

    public native void OpenIMU();

    public native void PanelColorParmsAdjust(int i, byte b, byte b2);

    public native void PanelFrameRateSet(byte b);

    public native void PanelLuminanceSave();

    public native void PanelLuminanceSet(byte b);

    public native void PanelPowerOff();

    public native void PanelPowerOn();

    public native void PanelPowerSwap();

    public native void PanelSetColorEnhance(byte b);

    public native void PanelSetDistance(byte b);

    public native void PanelSetHDRMode(byte b);

    public native void PanelSetHighDynamicMode(byte b);

    public native int QueryRuntimeState(int i);

    public native void RebootAndBootloader(int i);

    public native void RecenterHeadTracker();

    public native void ResetSettings();

    public native void SaveSettings();

    public native void SetAudioMode(byte b);

    public native void SetAudioVolume(byte b);

    public native void SetConfiguration(String str, Object obj);

    public native void SetScreenSize(byte b);

    public native void StartXR();

    public native void StopXR();

    public native void SwitchSideBySide();

    public native void SwitchTo2DMode();

    public native void SwitchTo3DMode();

    public static FxrApi Get() {
        if (gApi == null) {
            gApi = FxrApiFactory.obtain();
        }
        return gApi;
    }

    public boolean RegisterLifecycleListener(XRLifecycleListener xRLifecycleListener) {
        if (this.mLifecycleListenerList.contains(xRLifecycleListener)) {
            return false;
        }
        this.mLifecycleListenerList.add(xRLifecycleListener);
        return true;
    }

    public boolean UnRegisterLifecycleListener(XRLifecycleListener xRLifecycleListener) {
        if (!this.mLifecycleListenerList.contains(xRLifecycleListener)) {
            return false;
        }
        this.mLifecycleListenerList.remove(xRLifecycleListener);
        return true;
    }

    public synchronized boolean RegisterIMUEventListener(IMUEventListener iMUEventListener) {
        if (this.mIMUEventListenerList.contains(iMUEventListener)) {
            return false;
        }
        if (this.mIMUEventListenerList.isEmpty()) {
            RegisterCallback(0);
        }
        this.mIMUEventListenerList.add(iMUEventListener);
        return true;
    }

    public synchronized boolean UnRegisterIMUEventListener(IMUEventListener iMUEventListener) {
        if (!this.mIMUEventListenerList.contains(iMUEventListener)) {
            return false;
        }
        this.mIMUEventListenerList.remove(iMUEventListener);
        if (this.mIMUEventListenerList.isEmpty()) {
            UnRegisterCallback(0);
        }
        return true;
    }

    public synchronized boolean RegisterStateEventListener(StateEventListener stateEventListener) {
        if (this.mStateEventListenerList.contains(stateEventListener)) {
            return false;
        }
        if (this.mStateEventListenerList.isEmpty()) {
            RegisterCallback(1);
        }
        this.mStateEventListenerList.add(stateEventListener);
        return true;
    }

    public synchronized boolean UnRegisterStateEventListener(StateEventListener stateEventListener) {
        if (!this.mStateEventListenerList.contains(stateEventListener)) {
            return false;
        }
        this.mStateEventListenerList.remove(stateEventListener);
        if (this.mStateEventListenerList.isEmpty()) {
            UnRegisterCallback(1);
        }
        return true;
    }

    public boolean RegisterVsyncEventListener(VsyncEventListener vsyncEventListener) {
        if (this.mVsyncEventListenerList.contains(vsyncEventListener)) {
            return false;
        }
        if (this.mVsyncEventListenerList.isEmpty()) {
            RegisterCallback(2);
        }
        this.mVsyncEventListenerList.add(vsyncEventListener);
        return true;
    }

    public boolean UnRegisterVsyncEventListener(VsyncEventListener vsyncEventListener) {
        if (!this.mVsyncEventListenerList.contains(vsyncEventListener)) {
            return false;
        }
        this.mVsyncEventListenerList.remove(vsyncEventListener);
        if (!this.mVsyncEventListenerList.isEmpty()) {
            return true;
        }
        UnRegisterCallback(2);
        return true;
    }

    private void IMUEventCallback(float[] fArr, float[] fArr2, float[] fArr3, long j) {
        Iterator<IMUEventListener> it = this.mIMUEventListenerList.iterator();
        while (it.hasNext()) {
            it.next().onSensorChanged(fArr, fArr2, fArr3, j);
        }
    }

    private void StateEventCallback(int i, long j, Object obj) {
        for (StateEventListener stateEventListener : this.mStateEventListenerList) {
            if (i != 1) {
                if (i != 2) {
                    if (i != 5) {
                        if (i != 6) {
                            if (i != 7) {
                                if (i != 8) {
                                    if (i == 16384) {
                                        stateEventListener.onDeviceInfoResponseArrived((FXRDeviceInfo) obj);
                                    } else {
                                        switch (i) {
                                            case 12:
                                                stateEventListener.onLuminanceChanged();
                                                break;
                                            case 13:
                                                stateEventListener.onAudioModeChanged();
                                                break;
                                            case 14:
                                                stateEventListener.onGlassSleep();
                                                break;
                                            case 15:
                                                stateEventListener.onGlassWakeup();
                                                break;
                                            case 16:
                                                stateEventListener.onScreenSizeChanged();
                                                break;
                                        }
                                    }
                                } else {
                                    stateEventListener.onRightButtonDoubleClicked();
                                }
                            } else {
                                stateEventListener.onRightButtonLongClicked();
                            }
                        } else {
                            stateEventListener.onRightButtonClicked();
                        }
                    } else {
                        stateEventListener.onVolumeChanged();
                    }
                } else {
                    stateEventListener.onGlassUnplug();
                }
            } else {
                stateEventListener.onGlassPlug();
            }
        }
    }

    private void VsyncEventCallback(long j, long j2) {
        Iterator<VsyncEventListener> it = this.mVsyncEventListenerList.iterator();
        while (it.hasNext()) {
            it.next().onVsyncChanged();
        }
    }

    public boolean SupportWhisper() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        byte bGetDeviceType = fXRDeviceInfoFetchDeviceInfo.GetDeviceType();
        if (bGetDeviceType == 34 || bGetDeviceType == 35 || bGetDeviceType == 36) {
            return true;
        }
        if (bGetDeviceType >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportAudioQuietMode;
        }
        return false;
    }

    public boolean SupportLuminanceAdjustment() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        byte bGetDeviceType = fXRDeviceInfoFetchDeviceInfo.GetDeviceType();
        if (bGetDeviceType == 34 || bGetDeviceType == 35 || bGetDeviceType == 36) {
            return true;
        }
        if (bGetDeviceType >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportLumChange;
        }
        return false;
    }

    public boolean SupportAudioAdjustment() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        byte bGetDeviceType = fXRDeviceInfoFetchDeviceInfo.GetDeviceType();
        if (bGetDeviceType == 34 || bGetDeviceType == 35 || bGetDeviceType == 36) {
            return true;
        }
        if (bGetDeviceType >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportAudioVolumeChange;
        }
        return false;
    }

    public boolean SupportMuteMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            byte bGetDeviceType = fXRDeviceInfoFetchDeviceInfo.GetDeviceType();
            if (bGetDeviceType == 33) {
                return fXRDeviceInfoFetchDeviceInfo.GetFirmwareVersion() >= 20230331;
            }
            if (bGetDeviceType >= 48) {
                return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportAudioDisable;
            }
        }
        return false;
    }

    public boolean Support3DMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        if (fXRDeviceInfoFetchDeviceInfo.GetDeviceType() >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportSideBySide;
        }
        return true;
    }

    public boolean SupportGSensorRawData() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        if (fXRDeviceInfoFetchDeviceInfo.GetDeviceType() >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportGsensorRAW;
        }
        return true;
    }

    public boolean SupportGSensorAngelCorrect() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        if (fXRDeviceInfoFetchDeviceInfo.GetDeviceType() >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportGsensorAngelCorrect;
        }
        return true;
    }

    public boolean SupportGryoTempBias() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        if (fXRDeviceInfoFetchDeviceInfo.GetDeviceType() >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportGryoTempBias;
        }
        return true;
    }

    public boolean PromptMuteMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        return fXRDeviceInfoFetchDeviceInfo != null && fXRDeviceInfoFetchDeviceInfo.GetDeviceType() == 33;
    }

    public boolean GetMuteModeState() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetMuteModeState();
        }
        return false;
    }

    public boolean Support120fps() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        byte bGetDeviceType = fXRDeviceInfoFetchDeviceInfo.GetDeviceType();
        if (bGetDeviceType == 36) {
            return true;
        }
        if (bGetDeviceType >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportFps120;
        }
        return false;
    }

    public boolean isWhisperMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetWhisper();
        }
        return false;
    }

    public int getAudioMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetAudioMode();
        }
        return -1;
    }

    public boolean isWakeup() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetWakeup();
        }
        return false;
    }

    public int GetAudioMaxVolume() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetMaxVolume();
        }
        return -1;
    }

    public int GetAudioVolume() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetCurVolume();
        }
        return -1;
    }

    public int GetMaxLuminance() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetMaxLuminance();
        }
        return -1;
    }

    public int GetLuminance() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetCurLuminance();
        }
        return -1;
    }

    public boolean GetPSensorState() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetPSensorState();
        }
        return false;
    }

    public boolean SetPSensorState(boolean z) {
        EnablePSensorDetect(z ? (byte) 1 : (byte) 0);
        return true;
    }

    public int GetPanelFrameRate() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetPanelFrameRate();
        }
        return -1;
    }

    public boolean GetDisplayMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetDisplayMode();
        }
        return false;
    }

    public int GetPanelDistance() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetPanelDistance();
        }
        return -1;
    }

    public boolean GetPanelHighDynamic() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetPanelHighDynamic();
        }
        return false;
    }

    public int GetPaneHDRMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetPanelHDRMode();
        }
        return 0;
    }

    public boolean GetPaneHDREnabled() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetPanelHDREnabled();
        }
        return false;
    }

    public boolean GetPanelColorEnhance() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetPanelColorEnhance();
        }
        return false;
    }

    public boolean GetAudioTubeMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetAudioTubeMode();
        }
        return false;
    }

    public int GetScreenSize() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo != null) {
            return fXRDeviceInfoFetchDeviceInfo.GetScreenSize();
        }
        return 0;
    }

    public boolean SupportPanelColorAdjust() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null) {
            return false;
        }
        if (fXRDeviceInfoFetchDeviceInfo.GetDeviceType() >= 48) {
            return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportAccumaster;
        }
        return fXRDeviceInfoFetchDeviceInfo.SupportPanelColorAdjust();
    }

    public boolean SupportPanelColorModeAdjust() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportAccumasterModeChange;
    }

    public boolean SupportPanelColorModeEyeProtection() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportAccumasterModeEye;
    }

    public boolean SupportPanelDistanceAdjust() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportPanelDistanceAdjust;
    }

    public boolean SupportPanelHighDynamic() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportPanelHighDynamic;
    }

    public boolean SupportAudioSpatialMode() {
        byte bGetDeviceType;
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || (bGetDeviceType = fXRDeviceInfoFetchDeviceInfo.GetDeviceType()) < 55) {
            return false;
        }
        if (bGetDeviceType == 55) {
            return true;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportAudioSpatialMode;
    }

    public boolean SupportPanelHDR() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportPanelHDR;
    }

    public boolean SupportPanelColorEnhance() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportPanelColorEnhance;
    }

    public boolean SupportAudioTubeMode() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportAudioTubeMode;
    }

    public boolean SupportScreenSizeChange() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportPanelScreenSize;
    }

    public boolean SupportTimeSyncMsg() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportTimeSyncMsg;
    }

    @Deprecated
    public boolean SupportGetOrbit() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportGetOrbit;
    }

    @Deprecated
    public boolean SupportUserSetOrbit() {
        FXRDeviceInfo fXRDeviceInfoFetchDeviceInfo = FetchDeviceInfo();
        if (fXRDeviceInfoFetchDeviceInfo == null || fXRDeviceInfoFetchDeviceInfo.GetDeviceType() < 48) {
            return false;
        }
        return fXRDeviceInfoFetchDeviceInfo.GetDeviceFuncSupport().isSupportUserOrbit;
    }

    public void InitAndroid(Context context) {
        InitJNI(context);
    }

    public void UninitAndroid(Context context) {
        StopXR();
    }
}
