package com.seetaface.v6;

public class FaceRecognizer {

    public static final int PROPERTY_NUMBER_THREADS = 4;
    public static final int PROPERTY_ARM_CPU_MODE = 5;

    public static final String MODEL_RECOGNIZER = "face_recognizer.csta";
    public static final String MODEL_RECOGNIZER_LIGHT = "face_recognizer_light.csta";
    public static final String MODEL_RECOGNIZER_MASK = "face_recognizer_mask.csta";

    static {
        System.loadLibrary("FaceRecognizer");
    }

    public FaceRecognizer(String model) {
        String recognizerModel = SeetaUtils.getSeetaFaceModelPath(model);
        nativeCreateEngine(recognizerModel);

        nativeSetProperty(PROPERTY_NUMBER_THREADS, 1);
    }

    public void destroy() {
        nativeDestroyEngine();
    }

    public native int nativeCreateEngine(String recognizeModel);
    public native int nativeDestroyEngine();

    public native int nativeGetCropFaceWidth();
    public native int nativeGetCropFaceHeight();
    public native int nativeGetCropFaceChannels();
    public native boolean nativeCropFace(SeetaImageData image, SeetaPointF[] pointF, SeetaImageData crop);
    public native SeetaImageData nativeCropFace(SeetaImageData image, SeetaPointF[] pointF);

    public native int nativeGetCropFaceWidthV2();
    public native int nativeGetCropFaceHeightV2();
    public native int nativeGetCropFaceChannelsV2();
    public native boolean nativeCropFaceV2(SeetaImageData image, SeetaPointF[] pointF, SeetaImageData croppedImage);
    public native SeetaImageData nativeCropFaceV2(SeetaImageData image, SeetaPointF[] pointF);

    public native int nativeGetExtractFeatureSize();
    public native boolean nativeExtractFace(SeetaImageData image, SeetaPointF[] pointF, float[] features);
    public native boolean nativeExtractCropFace(SeetaImageData croppedImage, float[] features);

    public native float nativeCompareFace(float[] features1, float[] features2);

    public native void nativeSetProperty(int type, double value);
    public native double nativeGetProperty(int type);
}
