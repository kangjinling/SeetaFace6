package com.seetaface.v6;

import android.util.Log;

public class FaceTracker {

    public static final String TAG = "FaceTracker";

    public static final String MODEL_TRACKER = "face_detector.csta";

    static {
        System.loadLibrary("FaceTracker");
    }

    public FaceTracker(int width, int height) {
        String trackerModel = SeetaUtils.getSeetaFaceModelPath(MODEL_TRACKER);
        int result = nativeCreateEngine(trackerModel, width, height);
        Log.d(TAG, "createEngine result:" + result);
    }

    public void destroy() {
        int result = nativeDestroyEngine();
        Log.d(TAG, "destroyEngine result:" + result);
    }

    public native int nativeCreateEngine(String trackerModel, int width, int height);
    public native int nativeDestroyEngine();

    public native void nativeSetSingleCalculationThreads(int num);
    public native void nativeSetMinFaceSize(int size);
    public native int nativeGetMinFaceSize();
    public native void nativeSetThreshold(float thresh);
    public native float nativeGetScoreThreshold();
    public native void nativeSetVideoStable(boolean stable);
    public native boolean nativeGetVideoStable();

    public native SeetaTrackingFaceInfo[] nativeTrack(SeetaImageData image);
    public native SeetaTrackingFaceInfo[] nativeTrack(SeetaImageData image, int frameIndex);
}
