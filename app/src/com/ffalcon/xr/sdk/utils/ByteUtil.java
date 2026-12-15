package com.ffalcon.xr.sdk.utils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/* JADX INFO: loaded from: classes.dex */
public class ByteUtil {
    public static byte[] float2ByteArray(float... fArr) {
        ByteBuffer byteBufferAllocate = ByteBuffer.allocate(fArr.length * 4);
        byteBufferAllocate.order(ByteOrder.LITTLE_ENDIAN);
        byteBufferAllocate.asFloatBuffer().put(fArr);
        return byteBufferAllocate.array();
    }

    public static byte[] long2ByteArray(long... jArr) {
        ByteBuffer byteBufferAllocate = ByteBuffer.allocate(jArr.length * 8);
        byteBufferAllocate.order(ByteOrder.LITTLE_ENDIAN);
        byteBufferAllocate.asLongBuffer().put(jArr);
        return byteBufferAllocate.array();
    }

    public static byte[] combineByteArray(byte[]... bArr) {
        int length = 0;
        for (byte[] bArr2 : bArr) {
            length += bArr2.length;
        }
        byte[] bArr3 = new byte[length];
        int length2 = 0;
        for (byte[] bArr4 : bArr) {
            System.arraycopy(bArr4, 0, bArr3, length2, bArr4.length);
            length2 += bArr4.length;
        }
        return bArr3;
    }
}
