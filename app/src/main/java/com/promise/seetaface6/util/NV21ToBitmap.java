package com.promise.seetaface6.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.renderscript.Allocation;
import android.renderscript.Element;
import android.renderscript.RenderScript;
import android.renderscript.ScriptIntrinsicYuvToRGB;
import android.renderscript.Type;

/**
 * NV21 转 Bitmap 的可复用转换器。
 * RenderScript、输入/输出 Allocation 均按预览尺寸复用；相机退出时必须调用 release()。
 */
public class NV21ToBitmap {

    private RenderScript rs;
    private ScriptIntrinsicYuvToRGB yuvToRgbIntrinsic;
    private Allocation inputAllocation;
    private Allocation outputAllocation;
    private int inputLength;
    private int outputWidth;
    private int outputHeight;

    public NV21ToBitmap(Context context) {
        rs = RenderScript.create(context.getApplicationContext());
        yuvToRgbIntrinsic = ScriptIntrinsicYuvToRGB.create(rs, Element.U8_4(rs));
    }

    public Bitmap nv21ToBitmap(byte[] nv21, int width, int height) {
        if (rs == null || yuvToRgbIntrinsic == null) {
            throw new IllegalStateException("NV21ToBitmap has been released");
        }
        ensureAllocations(nv21.length, width, height);
        inputAllocation.copyFrom(nv21);
        yuvToRgbIntrinsic.setInput(inputAllocation);
        yuvToRgbIntrinsic.forEach(outputAllocation);

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        outputAllocation.copyTo(bitmap);
        return bitmap;
    }

    private void ensureAllocations(int nv21Length, int width, int height) {
        if (inputAllocation == null || inputLength != nv21Length) {
            destroyInputAllocation();
            Type inputType = new Type.Builder(rs, Element.U8(rs)).setX(nv21Length).create();
            inputAllocation = Allocation.createTyped(rs, inputType, Allocation.USAGE_SCRIPT);
            inputLength = nv21Length;
        }
        if (outputAllocation == null || outputWidth != width || outputHeight != height) {
            destroyOutputAllocation();
            Type outputType = new Type.Builder(rs, Element.RGBA_8888(rs))
                    .setX(width)
                    .setY(height)
                    .create();
            outputAllocation = Allocation.createTyped(rs, outputType, Allocation.USAGE_SCRIPT);
            outputWidth = width;
            outputHeight = height;
        }
    }

    public void release() {
        destroyInputAllocation();
        destroyOutputAllocation();
        if (yuvToRgbIntrinsic != null) {
            yuvToRgbIntrinsic.destroy();
            yuvToRgbIntrinsic = null;
        }
        if (rs != null) {
            rs.destroy();
            rs = null;
        }
    }

    private void destroyInputAllocation() {
        if (inputAllocation != null) {
            inputAllocation.destroy();
            inputAllocation = null;
        }
        inputLength = 0;
    }

    private void destroyOutputAllocation() {
        if (outputAllocation != null) {
            outputAllocation.destroy();
            outputAllocation = null;
        }
        outputWidth = 0;
        outputHeight = 0;
    }
}
