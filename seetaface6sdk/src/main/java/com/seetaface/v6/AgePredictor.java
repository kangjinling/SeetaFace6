package com.seetaface.v6;

import android.util.Log;

public class AgePredictor {

    public static final String TAG = "AgePredictor";

    public static final int PROPERTY_NUMBER_THREADS = 4;
    public static final int PROPERTY_ARM_CPU_MODE = 5;

    public static final String MODEL_AGE_PREDICTOR = "age_predictor.csta";

    static {
        System.loadLibrary("AgePredictor");
    }

    public AgePredictor() {
        String agePredictorModel = SeetaUtils.getSeetaFaceModelPath(MODEL_AGE_PREDICTOR);
        int result = nativeCreateEngine(agePredictorModel);
        Log.d(TAG, "createEngine result:" + result);

        nativeSetProperty(PROPERTY_NUMBER_THREADS, 1);
    }

    public void destroy() {
        int result = nativeDestroyEngine();
        Log.d(TAG, "destroyEngine result:" + result);
    }

    public native int nativeCreateEngine(String agePredictorModel);
    public native int nativeDestroyEngine();

    public native int nativeGetCropFaceWidth();
    public native int nativeGetCropFaceHeight();
    public native int nativeGetCropFaceChannels();
    public native boolean nativeCropFace(SeetaImageData image, SeetaPointF[] pointFs, SeetaImageData crop);

    public native int nativePredictAge(SeetaImageData image);
    public native int nativePredictAgeWithCrop(SeetaImageData image, SeetaPointF[] pointFs);

    public native void nativeSetProperty(int type, double value);
    public native double nativeGetProperty(int type);
}
