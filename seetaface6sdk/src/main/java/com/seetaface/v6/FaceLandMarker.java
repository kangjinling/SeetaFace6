package com.seetaface.v6;

import android.util.Log;

public class FaceLandMarker {

    public static final String TAG = "FaceLandMarker";

    public static final String MODEL_LAND_MARKER_PTS5 = "face_landmarker_pts5.csta";
    public static final String MODEL_LAND_MARKER_PTS68 = "face_landmarker_pts68.csta";
    public static final String MODEL_LAND_MARKER_MASK_PTS5 = "face_landmarker_mask_pts5.csta";

    static {
        System.loadLibrary("FaceLandMarker");
    }

    public FaceLandMarker(String model) {
        String landMarksModel = SeetaUtils.getSeetaFaceModelPath(model);
        int result = nativeCreateEngine(landMarksModel);
        Log.d(TAG, "createEngine result:" + result);
    }

    public void destroy() {
        int result = nativeDestroyEngine();
        Log.d(TAG, "destroyEngine result:" + result);
    }

    public native int nativeCreateEngine(String landMarksModel);
    public native int nativeDestroyEngine();
    public native int nativeGetPointsLength();
    public native SeetaPointF[] nativeGetFacePoints(SeetaImageData image, SeetaRect rect);
    public native void nativeGetFacePoints(SeetaImageData image, SeetaRect rect, SeetaPointF[] pointFS);
    public native SeetaPointsWithMask[] nativeGetFacePointsWithMask(SeetaImageData image, SeetaRect rect);
    public native void nativeGetFacePointsWithMask(SeetaImageData image, SeetaRect rect, SeetaPointsWithMask[] pointWithMask);
}
