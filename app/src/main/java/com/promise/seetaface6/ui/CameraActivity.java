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
import com.promise.seetaface6.util.FaceFeatureStore;
import com.promise.seetaface6.util.FacePortraitStore;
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
    public static final String EXTRA_MODE = "camera_mode";
    public static final String MODE_REGISTER = "register";
    public static final String MODE_RECOGNIZE = "recognize";

    private TextView mNameText;
    private EditText mEtName;
    private Button mBtnRegister;
    private TextView mDebugText;
    private ImageView mRecognizedPortrait;
    private String mPortraitName;
    private android.view.View mRegisterPanel;
    private boolean mRegisterMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SeetaUtils.init(getApplicationContext());
        setContentView(R.layout.activity_camera);
        mRegisterMode = MODE_REGISTER.equals(resolveMode());

        initView();
        // 引擎由应用级 FaceEngineThread 常驻管理，页面切换时不再销毁或重建。
        initData();

        // 接线上已有的注册 UI 元素
        mNameText = findViewById(R.id.txt_name);
        mEtName = findViewById(R.id.et_registername);
        mBtnRegister = findViewById(R.id.btn_register);
        mRecognizedPortrait = findViewById(R.id.iv_recognized_portrait);
        mRegisterPanel = findViewById(R.id.register_panel);
        mRegisterPanel.setVisibility(mRegisterMode ? android.view.View.VISIBLE : android.view.View.GONE);

        // 调试信息条：初始化后展示模型目录与文件数（排查“检测不出”用）
        mDebugText = findViewById(R.id.tv_debug);
        updateDebug(false);

        // 每帧识别结果回显
        mCameraPreviewThread.setOnRecognitionListener(new CameraPreviewThread.OnRecognitionListener() {
            @Override
            public void onResult(final String name, final float score, final int age,
                                 final int gender, final Rect faceRect, final int frameWidth, final int frameHeight,
                                 final String hint, final boolean stable) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        String g = (gender == 0) ? "男" : "女";
                        if (faceRect == null) {
                            mNameText.setText(hint);
                        } else if (mRegisterMode && "未注册".equals(name)) {
                            mNameText.setText(hint + "  age=" + age + " " + g);
                        } else if (!mRegisterMode && "未注册".equals(name)) {
                            mNameText.setText("未识别到已注册人员  age=" + age + " " + g);
                        } else {
                            mNameText.setText(hint + "\n" + name + "  " + String.format("%.3f", score)
                                    + "  age=" + age + " " + g);
                        }
                        updateRecognizedPortrait(!mRegisterMode && !"未注册".equals(name) ? name : null);
            // 画人脸框：有脸出框，无脸清框；传入预览旋转角做坐标映射
                        if (faceRect != null) {
                            // 检测输入已按竖屏方向旋正，矩形坐标无需再次旋转。
                            int disp = 0;
                            boolean mirrorX = mCameraPreview.isPreviewMirrored();
                            android.util.Log.i("FaceTrace", "UI setFace rect=" + faceRect
                                    + ", frame=" + frameWidth + "x" + frameHeight
                                    + ", orientation=" + disp + ", mirrorX=" + mirrorX
                                    + ", preview=" + mCameraPreview.getWidth() + "x" + mCameraPreview.getHeight()
                                    + ", overlay=" + mFaceRectView.getWidth() + "x" + mFaceRectView.getHeight());
                            mFaceRectView.setFace(faceRect, frameWidth, frameHeight, disp, mirrorX);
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
                if (!mRegisterMode) {
                    return;
                }
                float[] feat = mCameraPreviewThread.getRegisterFeature();
                if (feat == null) {
                    int count = mCameraPreviewThread.getRegisterSampleCount();
                    Toast.makeText(CameraActivity.this,
                            "请正对摄像头保持稳定，正在采样 " + count + "/" + AppConfig.REGISTER_FEATURE_SAMPLE_COUNT,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                String name = mEtName.getText().toString().trim();
                if (TextUtils.isEmpty(name)) {
                    Toast.makeText(CameraActivity.this, "请输入姓名/工号", Toast.LENGTH_SHORT).show();
                    return;
                }
                Bitmap portrait = mCameraPreviewThread.getRegisterPortrait();
                if (portrait == null) {
                    Toast.makeText(CameraActivity.this, "头像尚未准备好，请保持正对摄像头后重试", Toast.LENGTH_SHORT).show();
                    return;
                }
                FaceFeatureStore.getInstance(CameraActivity.this).register(name, feat);
                boolean portraitSaved = new FacePortraitStore(CameraActivity.this).save(name, portrait);
                portrait.recycle();
                int total = FaceFeatureStore.getInstance(CameraActivity.this).size();
                String result = portraitSaved ? "已注册并保存头像：" : "特征已注册，但头像保存失败：";
                Toast.makeText(CameraActivity.this, result + name + "，当前库 " + total + " 人", Toast.LENGTH_SHORT).show();
                mCameraPreviewThread.clearRegisterSamples();
                mEtName.setText("");
            }
        });
    }

    /** 识别命中后显示注册时保存的头像；无命中、无头像或注册页均隐藏。 */
    private void updateRecognizedPortrait(String name) {
        if (mRecognizedPortrait == null) {
            return;
        }
        if (TextUtils.isEmpty(name)) {
            mPortraitName = null;
            mRecognizedPortrait.setImageDrawable(null);
            mRecognizedPortrait.setVisibility(android.view.View.GONE);
            return;
        }
        if (!name.equals(mPortraitName)) {
            mPortraitName = name;
            Bitmap portrait = new FacePortraitStore(this).load(name);
            if (portrait == null) {
                mRecognizedPortrait.setImageDrawable(null);
                mRecognizedPortrait.setVisibility(android.view.View.GONE);
                return;
            }
            mRecognizedPortrait.setImageBitmap(portrait);
        }
        mRecognizedPortrait.setVisibility(android.view.View.VISIBLE);
    }

    /** 子页面可覆写此方法指定固定模式；基类仍兼容 EXTRA_MODE 方式启动。 */
    protected String resolveMode() {
        return getIntent().getStringExtra(EXTRA_MODE);
    }

    @Override
    protected void onDestroy() {
        // Engine 在 CameraPreviewThread 中创建和使用，先停工作线程并在其线程内释放。
        mCameraPreviewThread.stop();
        super.onDestroy();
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
