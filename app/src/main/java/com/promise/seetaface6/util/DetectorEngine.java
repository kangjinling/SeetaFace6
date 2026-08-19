package com.promise.seetaface6.util;

import android.graphics.Bitmap;
import android.util.Log;

import com.promise.seetaface6.bean.DetectInfo;
import com.promise.seetaface6.bean.SeetaFaceCompareResult;
import com.promise.seetaface6.bean.SeetaFacePreviewInfo;
import com.promise.seetaface6.bean.SeetaFaceRegisterInfo;
import com.seetaface.v6.AgePredictor;
import com.seetaface.v6.FaceAntiSpoofing;
import com.seetaface.v6.FaceDetector;
import com.seetaface.v6.FaceImagePreprocessor;
import com.seetaface.v6.FaceLandMarker;
import com.seetaface.v6.FaceRecognizer;
import com.seetaface.v6.FaceTracker;
import com.seetaface.v6.GenderPredictor;
import com.seetaface.v6.SeetaFaceInfo;
import com.seetaface.v6.SeetaImageData;
import com.seetaface.v6.SeetaPointF;
import com.seetaface.v6.SeetaTrackingFaceInfo;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class DetectorEngine {
    private static String TAG = "DetectorEngine";
    private static FaceImagePreprocessor faceImagePreprocessor;
    private static FaceLandMarker faceLandMarker;
    private static FaceDetector faceDetector;
    private static AgePredictor agePredictor;
    private static GenderPredictor genderPredictor;
    /** 双模型 Video 静默活体；与其他 native 引擎一样，仅由 FaceEngineThread 调用。 */
    private static FaceAntiSpoofing faceAntiSpoofing;
    private static int livenessPid = Integer.MIN_VALUE;

    private static Bitmap scaledBitmap;
    private static FaceRecognizer faceRecognizer;
    /** FaceTracker 必须以实际送入 nativeTrack 的图像尺寸创建，不能固定为相机原始横屏尺寸。 */
    private static FaceTracker faceTracker;
    private static int trackerWidth;
    private static int trackerHeight;
    private static long lastAttributeAt;
    private static int lastAttributePid = Integer.MIN_VALUE;
    private static float[] lastAttributeFeature;
    private static int lastAttributeAge;
    private static int lastAttributeGender;

//    private static HandlerThread mFaceDetectThread;
//
//    {
//        mFaceDetectThread = new HandlerThread("FaceTrackThread", Process.THREAD_PRIORITY_MORE_FAVORABLE);
//        mFaceDetectThread.start();
//    }

    public static void initEngine(){
        Log.e(TAG, "initEngine: ");
        faceImagePreprocessor = FaceImagePreprocessor.getInstance();
        faceDetector = new FaceDetector();
        faceLandMarker = new FaceLandMarker(FaceLandMarker.MODEL_LAND_MARKER_PTS5);

        agePredictor = new AgePredictor();
        genderPredictor = new GenderPredictor();
        if (AppConfig.ENABLE_SILENT_LIVENESS) {
            faceAntiSpoofing = new FaceAntiSpoofing(FaceAntiSpoofing.ANTI_TYPE_TOTALLY);
            faceAntiSpoofing.setVideoFrameCount(AppConfig.LIVENESS_VIDEO_FRAME_COUNT);
        }
        faceRecognizer = new FaceRecognizer(FaceRecognizer.MODEL_RECOGNIZER_LIGHT);
        // 跟踪器在收到第一帧时，按该帧真实尺寸创建。
        faceTracker = null;
        trackerWidth = 0;
        trackerHeight = 0;
        lastAttributeAt = 0L;
        lastAttributePid = Integer.MIN_VALUE;
        lastAttributeFeature = null;
        lastAttributeAge = 0;
        lastAttributeGender = 0;
        livenessPid = Integer.MIN_VALUE;

        // 汇总：任一为 null 即代表对应模型加载失败（nativeCreateEngine 失败不会抛异常，只打日志）
        Log.i(TAG, "initEngine 汇总: detector=" + (faceDetector != null)
                + ", landMarker=" + (faceLandMarker != null)
                + ", age=" + (agePredictor != null)
                + ", gender=" + (genderPredictor != null)
                + ", liveness=" + (faceAntiSpoofing != null)
                + ", recognizer=" + (faceRecognizer != null)
                + ", tracker=" + (faceTracker != null));
    }

    public static void destroy(){
//        if(mFaceDetectThread != null){
//            mFaceDetectThread.quitSafely();
//        }
        if(faceDetector != null){
            faceDetector.destroy();
        }
        if(faceLandMarker != null){
            faceLandMarker.destroy();
        }
        if(agePredictor != null){
            agePredictor.destroy();
        }
        if(genderPredictor != null){
            genderPredictor.destroy();
        }
        if(faceAntiSpoofing != null){
            faceAntiSpoofing.destroy();
        }
        if(faceRecognizer != null){
            faceRecognizer.destroy();
        }
        if (faceTracker != null) {
            faceTracker.destroy();
        }
        // destroy() 后必须清空引用；否则后续线程会误判引擎仍可用，继续调用已释放的 native 句柄。
        faceImagePreprocessor = null;
        faceDetector = null;
        faceLandMarker = null;
        agePredictor = null;
        genderPredictor = null;
        faceAntiSpoofing = null;
        faceRecognizer = null;
        faceTracker = null;
        trackerWidth = 0;
        trackerHeight = 0;
        lastAttributeAt = 0L;
        lastAttributePid = Integer.MIN_VALUE;
        lastAttributeFeature = null;
        lastAttributeAge = 0;
        lastAttributeGender = 0;
        livenessPid = Integer.MIN_VALUE;
    }

    /**
     * 跟踪器构造时会锁定视频尺寸。相机帧旋转为竖屏后是 480x640，
     * 若继续用 640x480 创建，native Track 会在错误的帧尺度下工作，持续返回空人脸。
     * 当前相机分析只有一个工作线程，无需额外同步。
     */
    private static void ensureFaceTracker(int width, int height) {
        if (faceTracker != null && trackerWidth == width && trackerHeight == height) {
            return;
        }
        if (faceTracker != null) {
            faceTracker.destroy();
            faceTracker = null;
        }
        faceTracker = new FaceTracker(width, height);
        trackerWidth = width;
        trackerHeight = height;
        Log.i(TAG, "FaceTracker configured for " + width + "x" + height);
    }

    public static String test(Bitmap bmp) {
        String detectRes = "";
        if(faceImagePreprocessor == null){
            destroy();
            initEngine();
        }
        SeetaImageData imageData = faceImagePreprocessor.getImageDataFromBitmap(bmp);
        if (imageData != null) {
            SeetaFaceInfo[] faceInfos = faceDetector.detectFaces(imageData);
            if (faceInfos != null) {
//                Log.d(TAG, "faceInfo_length:" + faceInfos.length);
                for (SeetaFaceInfo faceInfo : faceInfos) {
//                    Log.d(TAG, "faceInfo:" + faceInfo);
                    detectRes = "faceInfo = "+faceInfo;
                    SeetaPointF[] seetaPointFs = faceLandMarker.nativeGetFacePoints(imageData,faceInfo.position);

                    int age = agePredictor.nativePredictAgeWithCrop(imageData,seetaPointFs);
//                    Log.d(TAG, "age:" + age);
                    detectRes = "age = "+age+","+detectRes;

                    int gender = genderPredictor.nativePredictGenderWithCrop(imageData,seetaPointFs);
//                    Log.d(TAG, "gender:" + (gender==0?"男":"女"));
                    detectRes = "gender = "+(gender==0?"男":"女")+","+detectRes;
                }
            }
        }
        return detectRes;
    }

    public static SeetaFacePreviewInfo detectBitmap(Bitmap bmp, ConcurrentHashMap<Integer, Integer> requestFeatureStatusMap) {
        SeetaFacePreviewInfo seetaFacePreviewInfo = null;
        String detectRes = "";
        if(bmp == null || bmp.isRecycled()){
            return seetaFacePreviewInfo;
        }
        if(faceImagePreprocessor == null){
            destroy();
            initEngine();
        }
        SeetaImageData imageData = faceImagePreprocessor.getImageDataFromBitmap(bmp);
        if (imageData != null) {
            ensureFaceTracker(imageData.width, imageData.height);
            SeetaTrackingFaceInfo[] faceTrackInfos = faceTracker.nativeTrack(imageData);
            if (faceTrackInfos != null) {
                Log.d(TAG, "faceTrackInfo_length:" + faceTrackInfos.length);
                if (faceTrackInfos.length > 0) {
                    seetaFacePreviewInfo = new SeetaFacePreviewInfo();
                    SeetaTrackingFaceInfo faceTrackingInfo = null;
                    int index = -1;
                    int maxRect = -1;
                    for (int i = 0; i < faceTrackInfos.length; i++) {
                        if (faceTrackInfos[i].rect != null) {
                            int area = (faceTrackInfos[i].rect.width * faceTrackInfos[i].rect.height);
                            if (area > maxRect) {
                                maxRect = area;
                                index = i;
                            }
                        }
                    }
                    if (maxRect > 0) {
                        // 选取范围最大的人脸
                        faceTrackingInfo = faceTrackInfos[index];
                        seetaFacePreviewInfo.setFaceInfo(faceTrackingInfo);
                        seetaFacePreviewInfo.setPid(faceTrackingInfo.pid);
//                        Log.d(TAG, "faceTrackingInfo:" + GsonUtils.toJson(faceTrackingInfo));
                        Integer pid = requestFeatureStatusMap.get(faceTrackingInfo.pid);
                        if (pid != null && pid == 1) {
                            // 识别成功已注册
                            return seetaFacePreviewInfo;
                        }

                        // Video 活体需连续输入同一张脸的帧；切换 PID 时先重置上一段序列。
                        if (faceAntiSpoofing != null) {
                            if (faceTrackingInfo.pid != livenessPid) {
                                faceAntiSpoofing.resetVideo();
                                livenessPid = faceTrackingInfo.pid;
                            }
                            SeetaPointF[] livenessPoints = faceLandMarker.nativeGetFacePoints(imageData, faceTrackingInfo.rect);
                            if (livenessPoints != null) {
                                int livenessStatus = faceAntiSpoofing.predictVideo(imageData, faceTrackingInfo.rect, livenessPoints);
                                seetaFacePreviewInfo.setLivenessStatus(livenessStatus);
                                Log.d(TAG, "liveness pid=" + faceTrackingInfo.pid + ", status=" + livenessStatus);
                            }
                        } else {
                            seetaFacePreviewInfo.setLivenessStatus(FaceAntiSpoofing.STATUS_REAL);
                        }

                        // nativeTrack 每帧执行以驱动画框；特征、年龄、性别则节流，避免其耗时让框落后于预览。
                        long now = System.currentTimeMillis();
                        boolean shouldUpdateAttributes = faceTrackingInfo.pid != lastAttributePid
                                || now - lastAttributeAt >= AppConfig.FACE_ATTRIBUTE_INTERVAL_MS;
                        boolean featureFresh = false;
                        if (faceLandMarker != null && shouldUpdateAttributes) {
                            lastAttributeAt = now;
                            lastAttributePid = faceTrackingInfo.pid;
                            SeetaPointF[] seetaPointFs = faceLandMarker.nativeGetFacePoints(imageData, faceTrackingInfo.rect);
                            float[] feats = new float[faceRecognizer.nativeGetExtractFeatureSize()];

                            if(seetaPointFs != null && faceRecognizer != null){
                                faceRecognizer.nativeExtractFace(imageData,seetaPointFs,feats);
                                lastAttributeFeature = feats;
                                featureFresh = true;
                            }

                            if(seetaPointFs != null && agePredictor != null){
                                lastAttributeAge = agePredictor.nativePredictAgeWithCrop(imageData,seetaPointFs);
                            }

                            if(seetaPointFs != null && genderPredictor != null){
                                lastAttributeGender = genderPredictor.nativePredictGenderWithCrop(imageData,seetaPointFs);
                            }
                        }
                        if (faceTrackingInfo.pid == lastAttributePid) {
                            seetaFacePreviewInfo.setFeat(lastAttributeFeature);
                            seetaFacePreviewInfo.setFeatureFresh(featureFresh);
                            seetaFacePreviewInfo.setAge(lastAttributeAge);
                            seetaFacePreviewInfo.setGender(lastAttributeGender);
                        }
                    }
                }
            }
        }
        return seetaFacePreviewInfo;
    }

    public static float[] getFeatures(Bitmap bmp){
        if(faceImagePreprocessor == null || faceRecognizer == null){
            destroy();
            initEngine();
        }
        float[] feats = new float[faceRecognizer.nativeGetExtractFeatureSize()];
        SeetaImageData imageData = faceImagePreprocessor.getImageDataFromBitmap(bmp);
        if (imageData != null) {
            SeetaFaceInfo[] faceInfos = faceDetector.detectFaces(imageData);
            if (faceInfos != null) {
//                Log.d(TAG, "faceInfo_length:" + faceInfos.length);
                for (SeetaFaceInfo faceInfo : faceInfos) {
//                    Log.d(TAG, "faceInfo:" + faceInfo);
                    SeetaPointF[] seetaPointFs = faceLandMarker.nativeGetFacePoints(imageData,faceInfo.position);
                    faceRecognizer.nativeExtractFace(imageData,seetaPointFs,feats);
                }
            }
        }
        return feats;
    }

    public static String testNv21(byte[] yuv, int width, int height, int format) {
        String detectRes = "";
        if(faceImagePreprocessor == null){
            destroy();
            initEngine();
        }
        SeetaImageData imageData = faceImagePreprocessor.getImageDataFromYUVData(yuv,width,height,format);
        if (imageData != null) {
            faceLandMarker = new FaceLandMarker(FaceLandMarker.MODEL_LAND_MARKER_PTS5);
            SeetaFaceInfo[] faceInfos = faceDetector.detectFaces(imageData);
            if (faceInfos != null) {
//                Log.d(TAG, "faceInfo_length:" + faceInfos.length);
                for (SeetaFaceInfo faceInfo : faceInfos) {
//                    Log.d(TAG, "faceInfo:" + faceInfo);
//                    detectRes = "faceInfo = "+faceInfo;
                    SeetaPointF[] seetaPointFs = faceLandMarker.nativeGetFacePoints(imageData,faceInfo.position);

                    int age = agePredictor.nativePredictAgeWithCrop(imageData,seetaPointFs);
//                    Log.d(TAG, "age:" + age);
                    detectRes = "age = "+age+","+detectRes;

                    int gender = genderPredictor.nativePredictGenderWithCrop(imageData,seetaPointFs);
//                    Log.d(TAG, "gender:" + (gender==0?"男":"女"));
                    detectRes = "gender = "+(gender==0?"男":"女")+","+detectRes;
                }
            }
            faceDetector.destroy();
        }
        return detectRes;
    }

    public static SeetaFaceCompareResult getTopOfFaceLib(List<SeetaFaceRegisterInfo> list, SeetaFacePreviewInfo facePreviewInfo) {
        if (list == null || list.size() == 0) {
            return null;
        }
        float maxSimilar = 0;
        int maxSimilarIndex = -1;
        for (int i = 0; i < list.size(); i++) {
            if(faceRecognizer != null){
                float similar = faceRecognizer.nativeCompareFace(list.get(i).getFeats(), facePreviewInfo.getFeat());
                if (similar > maxSimilar) {
                    maxSimilar = similar;
                    maxSimilarIndex = i;
                }
            }
        }
        if (maxSimilarIndex != -1) {
            return new SeetaFaceCompareResult(list.get(maxSimilarIndex).getName(), maxSimilar, facePreviewInfo.getPid());
        }
        return null;
    }
}
