package com.promise.seetaface6.ui;

import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.promise.seetaface6.PermissionActivity;
import com.promise.seetaface6.R;
import com.promise.seetaface6.util.DetectorEngine;
import com.promise.seetaface6.util.FaceEngineThread;
import com.seetaface.v6.SeetaUtils;

import java.io.IOException;
import java.io.InputStream;

/** 主界面：模型初始化和图片推理均在独立线程，避免阻塞 UI。 */
public class MainActivity extends PermissionActivity implements View.OnClickListener {

    private static final String TAG = "MainActivity";

    private View mProgressLayout;
    private View mActionLayout;
    private ImageView mPicView;
    private Bitmap mPicBitmap;
    private TextView tvResult;

    private FaceEngineThread mFaceEngine;
    private boolean mEngineReady;
    private boolean mEngineLoading;
    private boolean mPermissionsReady;
    private boolean mOpeningCamera;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SeetaUtils.init(getApplicationContext());
        setContentView(R.layout.activity_main);

        mProgressLayout = findViewById(R.id.progress_layout);
        mActionLayout = findViewById(R.id.action_layout);
        mPicView = findViewById(R.id.pic_view);
        tvResult = findViewById(R.id.result_tv);

        mFaceEngine = FaceEngineThread.getInstance(getApplicationContext());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mEngineReady) {
            // 从注册/识别页返回时，引擎仍常驻；必须恢复首页按钮区，不能停留在启动遮罩。
            mOpeningCamera = false;
            mActionLayout.setVisibility(View.VISIBLE);
            mProgressLayout.setVisibility(View.GONE);
            tvResult.setText("引擎就绪");
        } else if (!mOpeningCamera) {
            startEngineIfNeeded();
        }
    }

    @Override
    protected void onDestroy() {
        recyclePicBitmap();
        // FaceEngineThread 属于应用进程，页面销毁或切换时不能销毁。
        super.onDestroy();
    }

    @Override
    protected void notifyAllPermissionsRequested() {
        mPermissionsReady = true;
        startEngineIfNeeded();
    }

    private void startEngineIfNeeded() {
        if (!mPermissionsReady || mEngineReady || mEngineLoading) {
            return;
        }
        mEngineLoading = true;
        mActionLayout.setVisibility(View.GONE);
        mProgressLayout.setVisibility(View.VISIBLE);
        tvResult.setText("正在加载人脸识别引擎…");

        mFaceEngine.ensureReady(new FaceEngineThread.ReadyCallback() {
            @Override
            public void onReady() {
                mEngineReady = true;
                mEngineLoading = false;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    showActionLayoutAndPicture();
                    tvResult.setText("引擎就绪");
                });
            }

            @Override
            public void onError(Exception error) {
                mEngineLoading = false;
                runOnUiThread(() -> tvResult.setText("引擎加载失败：" + error.getMessage()));
            }
        });
    }

    private void recyclePicBitmap() {
        if (mPicBitmap != null && !mPicBitmap.isRecycled()) {
            mPicBitmap.recycle();
            mPicBitmap = null;
        }
    }

    private void showActionLayoutAndPicture() {
        mActionLayout.setVisibility(View.VISIBLE);
        mProgressLayout.setVisibility(View.GONE);
        recyclePicBitmap();
        mPicBitmap = getAssetsPicture("pic.jpg");
        mPicView.setImageBitmap(mPicBitmap);
    }

    private Bitmap getAssetsPicture(String fileName) {
        AssetManager assetManager = getAssets();
        try (InputStream inputStream = assetManager.open(fileName)) {
            return BitmapFactory.decodeStream(inputStream);
        } catch (IOException e) {
            Log.e(TAG, "load asset picture failed: " + fileName, e);
            return null;
        }
    }

    @Override
    public void onClick(View view) {
        if (view.getId() == R.id.action_button) {
            if (!mEngineReady) {
                tvResult.setText("引擎仍在加载，请稍候");
                return;
            }
            if (mPicBitmap == null || mPicBitmap.isRecycled()) {
                tvResult.setText("示例图片加载失败");
                return;
            }
            tvResult.setText("正在检测示例图片…");
            mFaceEngine.execute(() -> {
                String result = DetectorEngine.test(mPicBitmap);
                runOnUiThread(() -> tvResult.setText(result.isEmpty() ? "未检测到人脸" : result));
            });
        } else if (view.getId() == R.id.register_camera_btn || view.getId() == R.id.camera_btn) {
            if (mOpeningCamera) {
                return;
            }
            mOpeningCamera = true;
            mActionLayout.setVisibility(View.GONE);
            mProgressLayout.setVisibility(View.VISIBLE);
            boolean registerMode = view.getId() == R.id.register_camera_btn;
            tvResult.setText(registerMode ? "正在启动采样注册…" : "正在启动实时识别…");
            // 注册页和识别页为独立 Activity，但共用常驻 FaceEngineThread，切页不重新初始化引擎。
            Intent intent = new Intent(MainActivity.this,
                    registerMode ? FaceRegisterActivity.class : FaceRecognizeActivity.class);
            startActivity(intent);
            mOpeningCamera = false;
        }
    }
}
