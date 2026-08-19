package com.promise.seetaface6;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.WindowManager;

import androidx.annotation.NonNull;

public class PermissionActivity extends Activity {

    public static final int PERMISSION_REQUEST_CODE = 0x123456;

    // Android 11+ 只需相机权限；Android 10 及以下还需读写公共存储目录。
    private static final String[] RUNTIME_PERMISSIONS_BELOW_R = new String[]{
            Manifest.permission.CAMERA,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
    };
    private static final String[] RUNTIME_PERMISSIONS_R_AND_ABOVE = new String[]{
            Manifest.permission.CAMERA
    };

    public boolean mAllPermissionsGranted = false;
    private boolean mNotified = false;
    private boolean mAllFilesAccessPrompted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        checkAndRequest();
    }

    @Override
    protected void onResume() {
        super.onResume();
        continueAfterPermissionCheck();
    }

    private String[] getRuntimePermissions() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? RUNTIME_PERMISSIONS_R_AND_ABOVE
                : RUNTIME_PERMISSIONS_BELOW_R;
    }

    private boolean allRuntimeGranted() {
        for (String permission : getRuntimePermissions()) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private boolean hasAllFilesAccess() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager();
    }

    private void checkAndRequest() {
        if (!allRuntimeGranted()) {
            requestPermissions(getRuntimePermissions(), PERMISSION_REQUEST_CODE);
        }
    }

    private void continueAfterPermissionCheck() {
        if (mNotified || !allRuntimeGranted()) {
            return;
        }
        if (!hasAllFilesAccess()) {
            requestAllFilesAccessOnce();
            return;
        }
        mNotified = true;
        mAllPermissionsGranted = true;
        notifyAllPermissionsRequested();
    }

    /**
     * Android 11+：优先跳转“本应用的所有文件访问权限”页。
     * 该 Action 支持 package: URI；设备未实现时再降级到全局设置页，且不携带 package 参数。
     */
    private void requestAllFilesAccessOnce() {
        if (mAllFilesAccessPrompted || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }
        mAllFilesAccessPrompted = true;

        Intent appSettingsIntent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
        appSettingsIntent.setData(Uri.parse("package:" + getPackageName()));
        if (appSettingsIntent.resolveActivity(getPackageManager()) != null) {
            startActivity(appSettingsIntent);
            return;
        }

        Intent globalSettingsIntent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
        if (globalSettingsIntent.resolveActivity(getPackageManager()) != null) {
            startActivity(globalSettingsIntent);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                            @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (allRuntimeGranted()) {
                continueAfterPermissionCheck();
            } else {
                checkAndRequest();
            }
        }
    }

    protected void notifyAllPermissionsRequested() {
    }
}
