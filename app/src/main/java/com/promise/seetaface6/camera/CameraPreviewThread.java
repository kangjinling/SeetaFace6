package com.promise.seetaface6.camera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.hardware.Camera;
import android.util.Log;

import com.promise.seetaface6.bean.SeetaFacePreviewInfo;
import com.promise.seetaface6.util.AppConfig;
import com.promise.seetaface6.util.DetectorEngine;
import com.promise.seetaface6.util.FaceEngineThread;
import com.promise.seetaface6.util.FaceFeatureStore;
import com.promise.seetaface6.util.NV21ToBitmap;
import com.promise.seetaface6.util.ResultLogger;
import com.seetaface.v6.FaceAntiSpoofing;
import com.seetaface.v6.SeetaRect;

import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 实时识别工作线程。
 *
 * 参考商用实时 SDK 的处理方式：每次仅允许一个分析任务在途、先通过人脸尺寸和稳定性门控，
 * 再做 1:N 比对；注册时融合多帧特征，而不是把偶然的一帧直接写入库。
 */
public class CameraPreviewThread {
    public static final String TAG = "CameraPreviewThread";

    private final Context mContext;
    private final FaceEngineThread mFaceEngine;
    private final Camera.PreviewCallback mPreviewCallback;

    private NV21ToBitmap mNv21ToBitmap;
    private Camera.Size mPreviewSize;
    private long mLastAnalyzeAt = 0L;
    private volatile boolean mAnalyzing = false;
    private boolean mStopped = false;
    /** 传感器原始 NV21 到竖屏预览的顺时针旋转；默认前置相机按 90° 处理。 */
    private volatile int mDetectionRotation = 90;

    private volatile float[] mLastStableFeature = null;
    private volatile int mStableFrameCount = 0;
    private volatile String mRecognitionHint = "请正对摄像头并将完整脸部置于画面中央";
    private OnRecognitionListener mListener;

    private int mLastPid = Integer.MIN_VALUE;
    private Rect mLastFaceRect;
    private String mLastCandidateName;
    private int mCandidateMatchCount;
    private long mLastConfirmedAt;
    /** 识别页的已确认展示结果；缓存特征帧期间继续保持，直到人脸离开或新结论确认。 */
    private String mDisplayedName;
    private float mDisplayedScore;
    private int mDisplayedAge;
    private int mDisplayedGender;
    private long mDisplayedAt;
    private int mUnknownFeatureCount;
    private final ArrayDeque<float[]> mRegisterSamples = new ArrayDeque<>();
    /** 与最近一帧新鲜注册特征配对的人脸头像，仅在用户确认注册时写盘。 */
    private Bitmap mRegisterPortrait;

    public interface OnRecognitionListener {
        void onResult(String name, float score, int age, int gender, Rect faceRect,
                      int frameWidth, int frameHeight, String hint, boolean stable);
    }

    public void setOnRecognitionListener(OnRecognitionListener listener) {
        mListener = listener;
    }

    /** 设置检测输入旋转角：必须与竖屏预览显示方向相同。 */
    public void setDetectionRotation(int rotation) {
        mDetectionRotation = ((rotation % 360) + 360) % 360;
        Log.i("FaceTrace", "CONFIG detectionRotation=" + mDetectionRotation);
    }

    /** 仅在已满足尺寸与稳定性门控后返回；注册端应该使用此特征。 */
    public float[] getLastFeature() {
        float[] feature = mLastStableFeature;
        return feature == null ? null : feature.clone();
    }

    public String getRecognitionHint() {
        return mRecognitionHint;
    }

    /** 当前检测图相对原始相机帧的顺时针旋转角，供画框层换算到预览坐标。 */
    public int getDetectionRotation() {
        return mDetectionRotation;
    }

    public CameraPreviewThread(Context context) {
        mContext = context.getApplicationContext();
        mFaceEngine = FaceEngineThread.getInstance(mContext);
        // Native 引擎、RenderScript 和逐帧推理统一运行在应用级 FaceEngineThread。
        mFaceEngine.ensureReady(new FaceEngineThread.ReadyCallback() {
            @Override
            public void onReady() {
                mNv21ToBitmap = new NV21ToBitmap(mContext);
            }

            @Override
            public void onError(Exception error) {
                Log.e(TAG, "face engine initialization failed", error);
            }
        });

        mPreviewCallback = new Camera.PreviewCallback() {
            @Override
            public void onPreviewFrame(byte[] data, Camera camera) {
                if (mStopped) {
                    return;
                }
                if (mPreviewSize == null) {
                    mPreviewSize = camera.getParameters().getPreviewSize();
                    Log.i("FaceTrace", "CAMERA frame=" + mPreviewSize.width + "x" + mPreviewSize.height
                            + ", bytes=" + data.length);
                }
                long now = System.currentTimeMillis();
                // 单帧在途：处理未结束直接丢帧，绝不让识别任务排队造成显示滞后。
                if (mAnalyzing || now - mLastAnalyzeAt < AppConfig.CAMERA_ANALYZE_INTERVAL_MS) {
                    return;
                }
                mAnalyzing = true;
                mLastAnalyzeAt = now;
                final byte[] frame = data.clone();
                final int width = mPreviewSize.width;
                final int height = mPreviewSize.height;
                mFaceEngine.execute(() -> {
                    try {
                        if (!mStopped) {
                            processPreviewFrame(frame, width, height);
                        }
                    } finally {
                        mAnalyzing = false;
                    }
                });
            }
        };
    }

    private void processPreviewFrame(byte[] data, int width, int height) {
        Bitmap bitmap = null;
        Bitmap detectionBitmap = null;
        try {
            if (mNv21ToBitmap == null) {
                return;
            }
            bitmap = mNv21ToBitmap.nv21ToBitmap(data, width, height);
            int usedRotation = mDetectionRotation;
            detectionBitmap = rotateBitmap(bitmap, usedRotation);
            Log.d("FaceTrace", "DETECT input=" + detectionBitmap.getWidth() + "x" + detectionBitmap.getHeight()
                    + ", rotation=" + usedRotation);
            SeetaFacePreviewInfo info = DetectorEngine.detectBitmap(detectionBitmap, new ConcurrentHashMap<Integer, Integer>());

            // 平板前置摄像头安装方向可能相反：90° 未检测到时尝试 270°，自动适配设备。
            if (info == null && (usedRotation == 90 || usedRotation == 270)) {
                if (detectionBitmap != bitmap && !detectionBitmap.isRecycled()) {
                    detectionBitmap.recycle();
                }
                usedRotation = usedRotation == 90 ? 270 : 90;
                detectionBitmap = rotateBitmap(bitmap, usedRotation);
                Log.d("FaceTrace", "DETECT retry input=" + detectionBitmap.getWidth() + "x"
                        + detectionBitmap.getHeight() + ", rotation=" + usedRotation);
                info = DetectorEngine.detectBitmap(detectionBitmap, new ConcurrentHashMap<Integer, Integer>());
                if (info != null) {
                    mDetectionRotation = usedRotation;
                    Log.i("FaceTrace", "DETECT rotation locked=" + usedRotation);
                }
            }
            int detectionWidth = detectionBitmap.getWidth();
            int detectionHeight = detectionBitmap.getHeight();

            Rect faceRect = getFaceRect(info);
            if (faceRect == null) {
                Log.d("FaceTrace", "DETECT no face, frame=" + detectionWidth + "x" + detectionHeight);
            } else {
                Log.i("FaceTrace", "DETECT pid=" + info.getPid() + ", rect=" + faceRect
                        + ", feature=" + (info.getFeat() != null));
            }
            String name = "未注册";
            float score = 0f;
            int age = info == null ? 0 : info.getAge();
            int gender = info == null ? 0 : info.getGender();
            boolean stable = false;
            String hint;
            long now = System.currentTimeMillis();

            if (info == null || faceRect == null) {
                resetTrackingState();
                clearDisplayedResult();
                hint = "请正对摄像头并将完整脸部置于画面中央";
            } else if (faceRect.width() < AppConfig.MIN_FACE_SIZE || faceRect.height() < AppConfig.MIN_FACE_SIZE) {
                resetStableState();
                clearDisplayedResult();
                hint = "请靠近摄像头";
            } else if (!isStable(info.getPid(), faceRect)) {
                hint = "请保持面部稳定";
            } else if (AppConfig.ENABLE_SILENT_LIVENESS
                    && info.getLivenessStatus() == FaceAntiSpoofing.STATUS_DETECTING) {
                // 保持稳定计数，Video 活体需要连续帧，不能在检测中反复重置状态机。
                hint = "正在进行活体检测";
            } else if (AppConfig.ENABLE_SILENT_LIVENESS
                    && info.getLivenessStatus() == FaceAntiSpoofing.STATUS_SPOOF) {
                clearRegisterSamples();
                clearDisplayedResult();
                hint = "活体检测未通过，请勿使用照片或屏幕翻拍";
            } else if (AppConfig.ENABLE_SILENT_LIVENESS
                    && info.getLivenessStatus() == FaceAntiSpoofing.STATUS_FUZZY) {
                clearRegisterSamples();
                hint = "活体检测不清晰，请靠近并正对摄像头";
            } else if (AppConfig.ENABLE_SILENT_LIVENESS
                    && info.getLivenessStatus() != FaceAntiSpoofing.STATUS_REAL) {
                hint = "正在进行活体检测";
            } else if (info.getFeat() == null) {
                resetStableState();
                hint = "正在提取人脸特征";
            } else {
                stable = true;
                // 只在 SDK 刚产出新特征时采样和检索；缓存特征帧沿用已确认展示结果。
                if (info.isFeatureFresh()) {
                    mLastStableFeature = info.getFeat().clone();
                    collectRegisterSample(mLastStableFeature);
                    updateRegisterPortrait(detectionBitmap, faceRect);

                    FaceFeatureStore.SearchResult result = FaceFeatureStore.getInstance(mContext)
                            .search(mLastStableFeature, AppConfig.FACE_MATCH_THRESHOLD);
                    if (result == null) {
                        resetMatchCandidate();
                        mUnknownFeatureCount++;
                        if (mUnknownFeatureCount >= AppConfig.UNKNOWN_CONFIRM_FRAME_COUNT) {
                            clearDisplayedResult();
                            hint = "未识别到已注册人员";
                        } else {
                            hint = hasDisplayedResult(now) ? "识别结果保持中" : "正在确认身份";
                        }
                    } else {
                        mUnknownFeatureCount = 0;
                        name = result.name;
                        score = result.score;
                        boolean confirmed = confirmMatch(result.name);
                        if (confirmed) {
                            cacheDisplayedResult(name, score, age, gender, now);
                            hint = "识别通过";
                            if (now - mLastConfirmedAt >= AppConfig.MATCH_COOLDOWN_MS) {
                                ResultLogger.getInstance(mContext).logMatch(name, score, age, gender);
                                mLastConfirmedAt = now;
                            }
                        } else {
                            hint = hasDisplayedResult(now) ? "识别结果保持中" : "正在确认 " + name + " ("
                                    + mCandidateMatchCount + "/" + AppConfig.MATCH_CONFIRM_FRAME_COUNT + ")";
                        }
                    }
                } else if (hasDisplayedResult(now)) {
                    name = mDisplayedName;
                    score = mDisplayedScore;
                    age = mDisplayedAge;
                    gender = mDisplayedGender;
                    hint = "识别通过";
                } else {
                    hint = "正在提取人脸特征";
                }
            }

            mRecognitionHint = hint;
            OnRecognitionListener listener = mListener;
            if (listener != null) {
                Log.d("FaceTrace", "CALLBACK rect=" + faceRect + ", hint=" + hint + ", stable=" + stable);
                // faceRect 已在旋正后的 detectionBitmap 坐标系，UI 不再对它二次旋转。
                listener.onResult(name, score, age, gender, faceRect, detectionWidth, detectionHeight, hint, stable);
            } else {
                Log.w("FaceTrace", "CALLBACK listener is null");
            }
        } catch (Exception e) {
            Log.e(TAG, "processPreviewFrame failed", e);
            mRecognitionHint = "识别处理异常";
        } finally {
            if (detectionBitmap != null && detectionBitmap != bitmap && !detectionBitmap.isRecycled()) {
                detectionBitmap.recycle();
            }
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
    }

    private Bitmap rotateBitmap(Bitmap source, int rotation) {
        if (rotation == 0) {
            return source;
        }
        Matrix matrix = new Matrix();
        matrix.postRotate(rotation);
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
    }

    private Rect getFaceRect(SeetaFacePreviewInfo info) {
        if (info == null || info.getFaceInfo() == null || info.getFaceInfo().rect == null) {
            return null;
        }
        SeetaRect rect = info.getFaceInfo().rect;
        return new Rect(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height);
    }

    private boolean isStable(int pid, Rect currentRect) {
        if (pid != mLastPid) {
            mLastPid = pid;
            mLastFaceRect = new Rect(currentRect);
            mStableFrameCount = 1;
            return false;
        }
        if (mLastFaceRect == null || centerDistance(mLastFaceRect, currentRect) > AppConfig.MAX_FACE_MOVE_PIXELS) {
            mLastFaceRect = new Rect(currentRect);
            mStableFrameCount = 1;
            return false;
        }
        mLastFaceRect.set(currentRect);
        mStableFrameCount++;
        return mStableFrameCount >= AppConfig.STABLE_FRAME_COUNT;
    }

    private float centerDistance(Rect first, Rect second) {
        float dx = first.centerX() - second.centerX();
        float dy = first.centerY() - second.centerY();
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private void collectRegisterSample(float[] feature) {
        if (mRegisterSamples.size() == AppConfig.REGISTER_FEATURE_SAMPLE_COUNT) {
            mRegisterSamples.removeFirst();
        }
        mRegisterSamples.addLast(feature.clone());
    }

    /** 返回可直接持久化的多帧平均特征；样本不足时返回 null。 */
    public float[] getRegisterFeature() {
        if (mRegisterSamples.size() < AppConfig.REGISTER_FEATURE_SAMPLE_COUNT) {
            return null;
        }
        int dimension = FaceFeatureStore.FEAT_DIM;
        float[] average = new float[dimension];
        for (float[] feature : mRegisterSamples) {
            for (int i = 0; i < dimension; i++) {
                average[i] += feature[i];
            }
        }
        float squareSum = 0f;
        for (int i = 0; i < dimension; i++) {
            average[i] /= mRegisterSamples.size();
            squareSum += average[i] * average[i];
        }
        if (squareSum <= 0f) {
            return null;
        }
        float norm = (float) Math.sqrt(squareSum);
        for (int i = 0; i < dimension; i++) {
            average[i] /= norm;
        }
        return average;
    }

    public int getRegisterSampleCount() {
        return mRegisterSamples.size();
    }

    /** 返回当前稳定人脸的注册头像副本；由调用方负责 recycle。 */
    public synchronized Bitmap getRegisterPortrait() {
        if (mRegisterPortrait == null || mRegisterPortrait.isRecycled()) {
            return null;
        }
        return mRegisterPortrait.copy(Bitmap.Config.ARGB_8888, false);
    }

    public synchronized void clearRegisterSamples() {
        mRegisterSamples.clear();
        recycleRegisterPortrait();
    }

    /** 从原始相机图裁出人脸并规范为正方形头像，留少量边距避免截断额头和下巴。 */
    private synchronized void updateRegisterPortrait(Bitmap source, Rect faceRect) {
        if (source == null || source.isRecycled() || faceRect == null) {
            return;
        }
        int faceSize = Math.max(faceRect.width(), faceRect.height());
        int padding = Math.round(faceSize * 0.35f);
        int left = Math.max(0, faceRect.left - padding);
        int top = Math.max(0, faceRect.top - padding);
        int right = Math.min(source.getWidth(), faceRect.right + padding);
        int bottom = Math.min(source.getHeight(), faceRect.bottom + padding);
        int width = right - left;
        int height = bottom - top;
        if (width <= 0 || height <= 0) {
            return;
        }
        Bitmap cropped = Bitmap.createBitmap(source, left, top, width, height);
        Bitmap scaled = Bitmap.createScaledBitmap(cropped, 256, 256, true);
        if (cropped != scaled && !cropped.isRecycled()) {
            cropped.recycle();
        }
        recycleRegisterPortrait();
        mRegisterPortrait = scaled;
    }

    private synchronized void recycleRegisterPortrait() {
        if (mRegisterPortrait != null && !mRegisterPortrait.isRecycled()) {
            mRegisterPortrait.recycle();
        }
        mRegisterPortrait = null;
    }

    private boolean confirmMatch(String name) {
        if (name.equals(mLastCandidateName)) {
            mCandidateMatchCount++;
        } else {
            mLastCandidateName = name;
            mCandidateMatchCount = 1;
        }
        return mCandidateMatchCount >= AppConfig.MATCH_CONFIRM_FRAME_COUNT;
    }

    private void resetMatchCandidate() {
        mLastCandidateName = null;
        mCandidateMatchCount = 0;
    }

    private void cacheDisplayedResult(String name, float score, int age, int gender, long now) {
        mDisplayedName = name;
        mDisplayedScore = score;
        mDisplayedAge = age;
        mDisplayedGender = gender;
        mDisplayedAt = now;
    }

    private boolean hasDisplayedResult(long now) {
        return mDisplayedName != null && now - mDisplayedAt <= AppConfig.RECOGNITION_RESULT_HOLD_MS;
    }

    private void clearDisplayedResult() {
        mDisplayedName = null;
        mDisplayedScore = 0f;
        mDisplayedAge = 0;
        mDisplayedGender = 0;
        mDisplayedAt = 0L;
        mUnknownFeatureCount = 0;
    }

    private void resetStableState() {
        mStableFrameCount = 0;
        mLastStableFeature = null;
        mRegisterSamples.clear();
        resetMatchCandidate();
    }

    private void resetTrackingState() {
        mLastPid = Integer.MIN_VALUE;
        mLastFaceRect = null;
        resetStableState();
    }

    public void stop() {
        recycleRegisterPortrait();
        if (mStopped) {
            return;
        }
        mStopped = true;
        // 页面退出只释放本页的图像转换器；全局人脸引擎保持常驻，供注册页和识别页复用。
        mFaceEngine.execute(() -> {
            if (mNv21ToBitmap != null) {
                mNv21ToBitmap.release();
                mNv21ToBitmap = null;
            }
        });
    }

    public Camera.PreviewCallback getPreviewCallback() {
        return mPreviewCallback;
    }
}
