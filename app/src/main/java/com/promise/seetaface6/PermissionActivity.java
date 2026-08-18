package com.promise.seetaface6;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.WindowManager;

import androidx.annotation.NonNull;

public class PermissionActivity extends Activity {

    public static final int PERMISSION_REQUEST_CODE = 0x123456;

    // 模型、特征库和识别日志都存放在 App 私有目录，仅需申请相机权限。
    private static final String[] RUNTIME_PERMISSIONS = new String[]{
            Manifest.permission.CAMERA
    };

    public boolean mAllPermissionsGranted = false;
    private boolean mNotified = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        checkAndRequest();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 相机权限齐全后放行模型拷贝与引擎初始化。
        if (!mNotified && allRuntimeGranted()) {
            mNotified = true;
            mAllPermissionsGranted = true;
            notifyAllPermissionsRequested();
        }
    }

    /** 校验当前运行所需的相机权限。 */
    private boolean allRuntimeGranted() {
        for (String p : RUNTIME_PERMISSIONS) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private void checkAndRequest() {
        if (allRuntimeGranted()) {
            // 不在此处回调：super.onCreate 早于子类的 setContentView/findViewById，
            // 子类 View 尚未初始化，直接 notify 会 NPE。真正的回调放到 onResume（View 已就绪）。
            return;
        }

        requestPermissions(RUNTIME_PERMISSIONS, PERMISSION_REQUEST_CODE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (allRuntimeGranted()) {
                if (!mNotified) {
                    mNotified = true;
                    mAllPermissionsGranted = true;
                    notifyAllPermissionsRequested();
                }
            } else {
                checkAndRequest();
            }
        }
    }

    protected void notifyAllPermissionsRequested() {}

}
