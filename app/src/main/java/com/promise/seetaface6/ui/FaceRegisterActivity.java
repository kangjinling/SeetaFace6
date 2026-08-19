package com.promise.seetaface6.ui;

/** 独立的人脸采样注册页，复用 CameraActivity 的相机与全局 FaceEngineThread。 */
public class FaceRegisterActivity extends CameraActivity {
    @Override
    protected String resolveMode() {
        return MODE_REGISTER;
    }
}
