package com.seetaface.v6;

import android.util.Log;

public class GenderPredictor {

    public static final String TAG = "GenderPredictor";

    public static final int GENDER_MALE = 0;
    public static final int GENDER_FEMALE = 1;

    public static final int PROPERTY_NUMBER_THREADS = 4;
    public static final int PROPERTY_ARM_CPU_MODE = 5;

    public static final String MODEL_GENDER_PREDICTOR = "gender_predictor.csta";

    static {
        System.loadLibrary("GenderPredictor");
    }

    public GenderPredictor() {
        String genderPredictorModel = SeetaUtils.getSeetaFaceModelPath(MODEL_GENDER_PREDICTOR);
        int result = nativeCreateEngine(genderPredictorModel);
        Log.d(TAG, "createEngine result:" + result);
        nativeSetProperty(PROPERTY_NUMBER_THREADS, 1);
    }

    public void destroy() {
        int result = nativeDestroyEngine();
        Log.d(TAG, "destroyEngine result:" + result);
    }

    public native int nativeCreateEngine(String genderPredictorModel);
    public native int nativeDestroyEngine();

    public native int nativeGetCropFaceWidth();
    public native int nativeGetCropFaceHeight();
    public native int nativeGetCropFaceChannels();
    public native boolean nativeCropFace(SeetaImageData image, SeetaPointF[] pointFs, SeetaImageData crop);

    public native int nativePredictGender(SeetaImageData image);
    public native int nativePredictGenderWithCrop(SeetaImageData image, SeetaPointF[] pointFs);

    public native void nativeSetProperty(int type, double value);
    public native double nativeGetProperty(int type);
}
