package com.promise.seetaface6.util;

import android.graphics.Bitmap;
import android.util.Log;

import com.promise.seetaface6.bean.DetectInfo;
import com.promise.seetaface6.bean.SeetaFaceCompareResult;
import com.promise.seetaface6.bean.SeetaFacePreviewInfo;
import com.promise.seetaface6.bean.SeetaFaceRegisterInfo;
import com.seetaface.v6.AgePredictor;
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

    private static Bitmap scaledBitmap;
    private static FaceRecognizer faceRecognizer;
    private static FaceTracker faceTracker;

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
        faceRecognizer = new FaceRecognizer(FaceRecognizer.MODEL_RECOGNIZER_LIGHT);
        faceTracker = new FaceTracker(640, 480);

        // 汇总：任一为 null 即代表对应模型加载失败（nativeCreateEngine 失败不会抛异常，只打日志）
        Log.i(TAG, "initEngine 汇总: detector=" + (faceDetector != null)
                + ", landMarker=" + (faceLandMarker != null)
                + ", age=" + (agePredictor != null)
                + ", gender=" + (genderPredictor != null)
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
        if(faceRecognizer != null){
            faceRecognizer.destroy();
        }
        if (faceTracker != null) {
            faceTracker.destroy();
        }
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
        if (imageData != null && faceTracker != null) {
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

                        if(faceLandMarker != null){
                            SeetaPointF[] seetaPointFs = faceLandMarker.nativeGetFacePoints(imageData, faceTrackingInfo.rect);
                            float[] feats = new float[faceRecognizer.nativeGetExtractFeatureSize()];

                            if(seetaPointFs != null && faceRecognizer != null){
                                faceRecognizer.nativeExtractFace(imageData,seetaPointFs,feats);
                                seetaFacePreviewInfo.setFeat(feats);
                            }

                            if(seetaPointFs != null && agePredictor != null){
                                int age = agePredictor.nativePredictAgeWithCrop(imageData,seetaPointFs);
//                                Log.e(TAG, "age:" + age);
                                seetaFacePreviewInfo.setAge(age);
                            }

                            if(seetaPointFs != null && genderPredictor != null){
                                int gender = genderPredictor.nativePredictGenderWithCrop(imageData,seetaPointFs);
//                                Log.e(TAG, "gender:" + (gender==0?"男":"女"));
                                seetaFacePreviewInfo.setGender(gender);
                            }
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
