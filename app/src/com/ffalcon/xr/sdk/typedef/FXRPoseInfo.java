package com.ffalcon.xr.sdk.typedef;

/* JADX INFO: loaded from: classes.dex */
public class FXRPoseInfo {
    private float[] position;
    private float[] rotation;

    private FXRPoseInfo() {
    }

    public float[] GetQuaternion() {
        float[] fArr = this.rotation;
        return new float[]{fArr[0], fArr[1], fArr[2], fArr[3]};
    }

    public float[] GetRotationMatrix() {
        float[] fArr = this.rotation;
        float f = fArr[0];
        float f2 = fArr[1];
        float f3 = fArr[2];
        float f4 = f2 * 2.0f;
        float f5 = f4 * f2;
        float f6 = f3 * 2.0f * f3;
        float f7 = f * 2.0f;
        float f8 = f7 * f2;
        float f9 = fArr[3] * 2.0f;
        float f10 = f9 * f3;
        float f11 = f7 * f3;
        float f12 = f2 * f9;
        float f13 = 1.0f - (f7 * f);
        float f14 = f4 * f3;
        float f15 = f9 * f;
        return new float[]{(1.0f - f5) - f6, f8 + f10, f11 - f12, 0.0f, f8 - f10, f13 - f6, f14 + f15, 0.0f, f11 + f12, f14 - f15, f13 - f5, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f};
    }

    public float[] GetQuaternionLeftHand() {
        float[] fArr = this.rotation;
        return new float[]{-fArr[0], -fArr[1], fArr[2], fArr[3]};
    }

    public float[] GetRotationMatirxLeftHand() {
        float[] fArr = this.rotation;
        float f = -fArr[0];
        float f2 = -fArr[1];
        float f3 = fArr[2];
        float f4 = f2 * 2.0f;
        float f5 = f4 * f2;
        float f6 = f3 * 2.0f * f3;
        float f7 = f * 2.0f;
        float f8 = f7 * f2;
        float f9 = fArr[3] * 2.0f;
        float f10 = f9 * f3;
        float f11 = f7 * f3;
        float f12 = f2 * f9;
        float f13 = 1.0f - (f7 * f);
        float f14 = f4 * f3;
        float f15 = f9 * f;
        return new float[]{(1.0f - f5) - f6, f8 + f10, f11 - f12, 0.0f, f8 - f10, f13 - f6, f14 + f15, 0.0f, f11 + f12, f14 - f15, f13 - f5, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f};
    }
}
