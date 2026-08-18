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
import android.util.Log;
import android.view.WindowManager;

import androidx.annotation.NonNull;

import java.util.ArrayList;

public class PermissionActivity extends Activity {

    private static final String TAG = "PermissionActivity";

    public static int PERMISSION_REQUEST_CODE = 0x123456;

    // 普通运行时权限：相机 + 旧版存储权限（模型走 App 私有 SD 目录，其实已不需要存储权限，保留兼容）
    private final String[] RUNTIME_PERMISSIONS = new String[]{
            Manifest.permission.CAMERA,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE
    };

    public boolean mAllPermissionsGranted = false;
    private boolean mNotified = false;
    private boolean mManagePrompted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        checkAndRequest();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 运行时权限齐全后放行模型拷贝/初始化；顺便一次性引导“所有文件访问权限”（不阻塞）
        if (!mNotified && allRuntimeGranted()) {
            mNotified = true;
            mAllPermissionsGranted = true;
            maybeRequestAllFilesAccess();
            notifyAllPermissionsRequested();
        }
    }

    /** 仅校验普通运行时权限（模型拷贝不依赖 MANAGE_EXTERNAL_STORAGE，避免被卡死） */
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

        ArrayList<String> need = new ArrayList<>();
        for (String p : RUNTIME_PERMISSIONS) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                need.add(p);
            }
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), PERMISSION_REQUEST_CODE);
        }
        // 所有文件访问权限仅作“尽力引导”，不作为模型拷贝的前置条件
        maybeRequestAllFilesAccess();
    }

    /** 一次性引导用户授予 Android 11+ 的“所有文件访问权限”（MANAGE_EXTERNAL_STORAGE）。
     *  注意：模型现在走 App 私有外部目录，本来就不需要该权限；此跳转仅作“尽力引导”，失败也不影响功能。 */
    private void maybeRequestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.i(TAG, "系统 < Android 11，无需“所有文件访问权限”（模型走 App 私有目录），不跳转");
            return;
        }
        if (mManagePrompted || Environment.isExternalStorageManager()) {
            return;
        }
        mManagePrompted = true;
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            Log.i(TAG, "已跳转“所有文件访问权限”设置页（请手动开启）");
        } catch (Exception e) {
            Log.w(TAG, "跳转“所有文件访问权限”页失败（设备可能不支持该页），改跳应用详情页", e);
            try {
                Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e2) {
                Log.w(TAG, "应用详情页也跳转失败", e2);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (allRuntimeGranted()) {
                if (!mNotified) {
                    mNotified = true;
                    mAllPermissionsGranted = true;
                    maybeRequestAllFilesAccess();
                    notifyAllPermissionsRequested();
                }
            } else {
                checkAndRequest();
            }
        }
    }

    protected void notifyAllPermissionsRequested() {}

}
