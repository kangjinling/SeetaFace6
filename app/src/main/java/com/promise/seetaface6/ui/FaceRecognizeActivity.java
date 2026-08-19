package com.promise.seetaface6.ui;

/** 独立的实时人脸识别页，复用 CameraActivity 的相机与全局 FaceEngineThread。 */
public class FaceRecognizeActivity extends CameraActivity {
    @Override
    protected String resolveMode() {
        return MODE_RECOGNIZE;
    }
}
