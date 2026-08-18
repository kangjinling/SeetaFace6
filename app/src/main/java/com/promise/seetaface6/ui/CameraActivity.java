package com.promise.seetaface6.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.hardware.Camera;
import java.io.File;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.seetaface.v6.SeetaUtils;

import com.promise.seetaface6.camera.CameraPreview2;
import com.promise.seetaface6.camera.CameraPreviewThread;
import com.promise.seetaface6.util.AppConfig;
import com.promise.seetaface6.util.DetectorEngine;
import com.promise.seetaface6.util.FaceFeatureStore;
import com.promise.seetaface6.view.FaceRectView;
import com.promise.seetaface6.R;


public class CameraActivity extends Activity {

    public static final String TAG = "CameraActivity";

    private static final int REQUEST_CAMERA_PERMISSION = 200;
    private CameraPreview2 mCameraPreview;
    private FaceRectView mFaceRectView;

    private Camera.Size mPreviewSize;
    private static int WIDTH = AppConfig.IMAGE_WIDTH;
    private static int HEIGHT = AppConfig.IMAGE_HEIGHT;

    private float mPreviewScaleX, mPreviewScaleY;

    private Bitmap currentBitmap, mirrorBitmap, scaledBitmap;
    public ImageView ivPreview;

    private AlertDialog mCameraUnavailableDialog;
    private CameraPreviewThread mCameraPreviewThread;

    // 识别结果 / 注册 UI
    private TextView mNameText;
    private EditText mEtName;
    private Button mBtnRegister;
    private TextView mDebugText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SeetaUtils.init(getApplicationContext());
        setContentView(R.layout.activity_camera);

        DetectorEngine.initEngine();

        initView();
        initData();

        // 接线上已有的注册 UI 元素
        mNameText = findViewById(R.id.txt_name);
        mEtName = findViewById(R.id.et_registername);
        mBtnRegister = findViewById(R.id.btn_register);

        // 调试信息条：初始化后展示模型目录与文件数（排查“检测不出”用）
        mDebugText = findViewById(R.id.tv_debug);
        updateDebug(false);

        // 每帧识别结果回显
        mCameraPreviewThread.setOnRecognitionListener(new CameraPreviewThread.OnRecognitionListener() {
            @Override
            public void onResult(final String name, final float score, final int age,
                                 final int gender, final Rect faceRect, final int frameWidth, final int frameHeight) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        String g = (gender == 0) ? "男" : "女";
                        if ("未注册".equals(name)) {
                            mNameText.setText("未注册  age=" + age + " " + g);
                        } else {
                            mNameText.setText(name + "  " + String.format("%.3f", score)
                                    + "  age=" + age + " " + g);
                        }
            // 画人脸框：有脸出框，无脸清框；传入预览旋转角做坐标映射
            if (faceRect != null) {
                int disp = mCameraPreview.getDisplayOrientation();
                mFaceRectView.setFace(faceRect, frameWidth, frameHeight, disp);
            } else {
                mFaceRectView.clear();
            }
            // 调试信息条刷新最近帧检测结果
            updateDebug(faceRect != null);
                    }
                });
            }
        });

        // 注册当前人脸到本地特征库
        mBtnRegister.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                float[] feat = mCameraPreviewThread.getLastFeature();
                if (feat == null) {
                    Toast.makeText(CameraActivity.this, "请正对摄像头，等检测到人脸后再注册", Toast.LENGTH_SHORT).show();
                    return;
                }
                String name = mEtName.getText().toString().trim();
                if (TextUtils.isEmpty(name)) {
                    Toast.makeText(CameraActivity.this, "请输入姓名/工号", Toast.LENGTH_SHORT).show();
                    return;
                }
                FaceFeatureStore.getInstance(CameraActivity.this).register(name, feat);
                int total = FaceFeatureStore.getInstance(CameraActivity.this).size();
                Toast.makeText(CameraActivity.this, "已注册：" + name + "，当前库 " + total + " 人", Toast.LENGTH_SHORT).show();
                mEtName.setText("");
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mCameraPreviewThread.stop();
        DetectorEngine.destroy();
    }

    private void initView() {
        mCameraPreview = findViewById(R.id.camera_preview);
        mFaceRectView = findViewById(R.id.face_rect_view);
        ivPreview = findViewById(R.id.iv_preview);
    }

    /** 调试信息条：展示模型目录、文件数、最近帧是否检测到人脸 */
    private void updateDebug(boolean detected) {
        if (mDebugText == null) return;
        String root = SeetaUtils.getModelRootPath();
        File dir = new File(root);
        String[] files = dir.list();
        int count = (files != null) ? files.length : 0;
        String modelLine = "模型目录: " + root + "\n模型文件数: " + count
                + (count == 0 ? " [未拷贝! 检测必失败]" : "");
        String detectLine = "\n最近帧: " + (detected ? "检测到人脸 ✓" : "无人脸");
        mDebugText.setText(modelLine + detectLine);
    }

    private void initData() {
        mCameraPreviewThread = new CameraPreviewThread(CameraActivity.this);
        mCameraPreview.setCameraCallbacks(mCameraPreviewThread.getPreviewCallback());
    }

    public void showCameraUnavailableDialog(int errorCode) {
        if (mCameraUnavailableDialog == null) {
            mCameraUnavailableDialog = new AlertDialog.Builder(this)
                    .setTitle("摄像头不可用")
                    .setMessage(getString(R.string.please_restart_device_or_app, errorCode))
                    .setPositiveButton("重试", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    recreate();
                                }
                            });
                        }
                    })
                    .setNegativeButton("退出", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    finish();
                                }
                            });
                        }
                    })
                    .create();
        }
        if (!mCameraUnavailableDialog.isShowing()) {
            mCameraUnavailableDialog.show();
        }
    }

}
