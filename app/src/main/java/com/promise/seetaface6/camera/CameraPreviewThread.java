package com.promise.seetaface6.camera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.hardware.Camera;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import com.promise.seetaface6.bean.SeetaFacePreviewInfo;
import com.promise.seetaface6.util.DetectorEngine;
import com.promise.seetaface6.util.FaceFeatureStore;
import com.promise.seetaface6.util.NV21ToBitmap;
import com.promise.seetaface6.util.ResultLogger;

import com.seetaface.v6.SeetaRect;

import java.util.concurrent.ConcurrentHashMap;

public class CameraPreviewThread {
    public static final String TAG = "CameraPreviewThread";
    /** 余弦相似度阈值：同人一般 >= 0.62，可按现场误识率在此调整 */
    private static final float THRESHOLD = 0.62f;

    private final Context mContext;
    private HandlerThread mHandlerThread;
    private Handler mHandler;
    private Camera.PreviewCallback mPreviewCallback;
    private Bitmap scaledBitmap;
    private long tempTime = 0;
    private Camera.Size mPreviewSize;

    /** 最近一帧提取到的人脸特征，供“注册”按钮使用 */
    private volatile float[] mLastFeature = null;
    private OnRecognitionListener mListener;

    public interface OnRecognitionListener {
        /** 每帧识别结果回调（运行在子线程，更新 UI 需切主线程）。
         *  faceRect 为图像坐标系下最大人脸矩形（与预览帧同尺寸），无人脸时为 null。 */
        void onResult(String name, float score, int age, int gender, Rect faceRect, int frameWidth, int frameHeight);
    }

    public void setOnRecognitionListener(OnRecognitionListener l) {
        mListener = l;
    }

    public float[] getLastFeature() {
        return mLastFeature;
    }

    public CameraPreviewThread(Context mContext) {
        this.mContext = mContext;
        // 创建并启动一个新的 HandlerThread
        mHandlerThread = new HandlerThread("CameraPreviewThread");
        mHandlerThread.start();

        // 创建一个 Handler，将任务放入 HandlerThread 处理
        mHandler = new Handler(mHandlerThread.getLooper());

        // 设置预览回调
        mPreviewCallback = new Camera.PreviewCallback() {
            @Override
            public void onPreviewFrame(byte[] data, Camera camera) {
                if (mPreviewSize == null) {
                    mPreviewSize = camera.getParameters().getPreviewSize();
                }
                if (System.currentTimeMillis() - tempTime > 300) {
                    // 使用 Handler 让数据处理在子线程中执行（每 300ms 处理一帧）
                    mHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            processPreviewFrame(data, mPreviewSize.width, mPreviewSize.height);
                        }
                    });
                    tempTime = System.currentTimeMillis();
                }
            }
        };
    }

    // 处理预览帧数据的逻辑：检测 -> 提特征 -> 1:N 检索 -> 写文件 -> 回调 UI（含人脸框）
    private void processPreviewFrame(byte[] data, int width, int height) {
        Log.d("CameraPreviewThread", "Processing frame data");
        scaledBitmap = new NV21ToBitmap(this.mContext).nv21ToBitmap(data, width, height);
        SeetaFacePreviewInfo info = DetectorEngine.detectBitmap(scaledBitmap, new ConcurrentHashMap<Integer, Integer>());

        // 人脸框（图像坐标系），无论是否提特征都画，保证有脸就出框
        Rect faceRect = null;
        if (info != null && info.getFaceInfo() != null && info.getFaceInfo().rect != null) {
            SeetaRect sr = info.getFaceInfo().rect;
            faceRect = new Rect(sr.x, sr.y, sr.x + sr.width, sr.y + sr.height);
        }

        String name = "未注册";
        float score = 0f;
        int age = 0;
        int gender = 0;

        if (info != null && info.getFeat() != null) {
            mLastFeature = info.getFeat();

            // 1:N 检索（人脸库常驻内存，4000 人线性扫描毫秒级）
            FaceFeatureStore.SearchResult res =
                    FaceFeatureStore.getInstance(mContext).search(info.getFeat(), THRESHOLD);

            if (res != null) {
                name = res.name;
                score = res.score;
                // 仅在匹配到已知人脸时写文件（同一人 3 秒内不重复）
                ResultLogger.getInstance(mContext).logMatch(name, score, info.getAge(), info.getGender());
            }
            age = info.getAge();
            gender = info.getGender();
        }

        if (mListener != null) {
            mListener.onResult(name, score, age, gender, faceRect, width, height);
        }
        recycleBitmap();
    }

    public void stop() {
        recycleBitmap();
        // 停止线程和 Handler
        mHandlerThread.quitSafely();
        try {
            mHandlerThread.join();
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }

    private void recycleBitmap() {
        if (scaledBitmap != null && !scaledBitmap.isRecycled()) {
            scaledBitmap.recycle();
            scaledBitmap = null;
        }
    }

    public Camera.PreviewCallback getPreviewCallback() {
        return mPreviewCallback;
    }
}
