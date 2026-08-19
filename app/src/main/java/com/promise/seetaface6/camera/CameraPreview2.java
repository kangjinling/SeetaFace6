package com.promise.seetaface6.camera;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.os.Build;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import java.util.List;

public class CameraPreview2 extends TextureView implements TextureView.SurfaceTextureListener {
    // 前置相机必须动态查找：Camera.open(id) 的 id 是相机“索引”，0 通常就是后置摄像头；
    // CAMERA_FACING_FRONT(=1)/CAMERA_FACING_BACK(=0) 是 CameraInfo.facing 的枚举值，不是索引。
    // 不能硬编码 0，否则实际打开的是后置。这里扫描出 facing==FRONT 的真实索引。
    private int mCameraId = findFrontCameraId();

    private static final String TAG = "CameraPreview";
    @Nullable
    private Camera mCamera;
    @Nullable
    private Camera.CameraInfo mCameraInfo;
    private Camera.PreviewCallback mCallbacks;
    private int mRotation;
    /** 预览显示旋转角（顺时针），画人脸框时用来把检测图坐标映射到屏幕坐标 */
    private int mDisplayOrientation = 0;

    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    public CameraPreview2(Context context) {
        this(context, null);
    }

    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    public CameraPreview2(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    public CameraPreview2(Context context, AttributeSet attrs, int defStyleAttr) {
        this(context, attrs, defStyleAttr, 0);
    }

    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    public CameraPreview2(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        setSurfaceTextureListener(this);
    }

    public void setCameraCallbacks(Camera.PreviewCallback callbacks) {
        mCallbacks = callbacks;
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
        try {
            openCamera();
            Camera.CameraInfo info = new Camera.CameraInfo();
            Camera.getCameraInfo(mCameraId, info);
//            int rotation = Surface.ROTATION_0;
//            if (getContext() instanceof Activity) {
//                rotation = ((Activity) getContext())
//                        .getWindowManager().getDefaultDisplay().getRotation();
//            }
//
//            if (this.getResources().getConfiguration().orientation != Configuration.ORIENTATION_LANDSCAPE) {
//                rotation = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT ? 360 - info.orientation : info.orientation;
//                Log.d(TAG, "orientation: portrait rotation="+rotation);
//            } else {
//                rotation = 90;
//                Log.d(TAG, "orientation: landscape");
//            }
            int displayOrientation = computeDisplayOrientation(info);
            setCamera(mCamera, info, displayOrientation);
            startPreview(surface);
        } catch (Exception e) {
            e.printStackTrace();
//            if (mCallbacks != null) {
//                mCallbacks.onCameraUnavailable(ErrorCode.CAMERA_UNAVAILABLE_ERROR);
//            }
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {

    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        stopPreviewAndFreeCamera();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture surface) {

    }

    private void startPreview(SurfaceTexture surface) {
        // The Surface has been created, now tell the camera where to draw the preview.
        if (mCamera == null || mCameraInfo == null) {
            return;
        }
        try {
            mCamera.setPreviewTexture(surface);
            List<Camera.Size> sizes = mCamera.getParameters().getSupportedPreviewSizes();
            Camera.Size expected = sizes.get(sizes.size() - 1);
            for (Camera.Size size : sizes) {
                if (size.width == 640 && size.height == 480) {
                    expected = size;
                    break;
                }
            }
            Log.i(TAG, "Preview size is w:" + expected.width + " h:" + expected.height);

            //expected.width = expected.height = 100;

            Camera.Parameters parameters = mCamera.getParameters();
            parameters.setPreviewSize(expected.width, expected.height);
            // 显式指定 NV21：onPreviewFrame 拿到的字节流默认多为 NV21，但不保证；
            // 不指定时部分机型返回 YV12 等，NV21ToBitmap 转出的 bitmap 花屏 → 检测不到人脸
            parameters.setPreviewFormat(ImageFormat.NV21);
            //parameters.setPreviewFpsRange();
            mCamera.setParameters(parameters);
            // Start camera preview when id scanned. Del by linhx 20170428 begin
            mCamera.startPreview();
            Log.i(TAG, "Camera preview started.");
            if (mCallbacks != null) {
                mCamera.setPreviewCallback(mCallbacks);
            }
            // Start camera preview when id scanned. Del by linhx 20170428 end
        } catch (Exception e) {
            Log.i(TAG, "Error setting camera preview: " + e.getMessage());
//            if (mCallbacks != null) {
//                mCallbacks.onCameraUnavailable(ErrorCode.CAMERA_UNAVAILABLE_PREVIEW);
//            }
        }
    }

    public void pausePreview() {
        if (mCamera != null) {
            mCamera.stopPreview();
            mCamera.setPreviewCallback(null);
        }
    }

    public void restartPreview() {
        if (mCamera != null) {
            mCamera.startPreview();
            if (mCallbacks != null) {
                mCamera.setPreviewCallback(mCallbacks);
            }
        }
    }

    /**
     * 扫描所有相机，返回前置（FRONT）相机的索引；找不到则返回 0 作为兜底。
     * 注意：这里返回的是 Camera.open() 需要的“索引”，不是 facing 枚举值。
     */
    private int findFrontCameraId() {
        int count = Camera.getNumberOfCameras();
        Camera.CameraInfo info = new Camera.CameraInfo();
        for (int i = 0; i < count; i++) {
            Camera.getCameraInfo(i, info);
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
                return i;
            }
        }
        return 0;
    }

    private void openCamera() throws CameraUnavailableException {
        if (Camera.getNumberOfCameras() > 0) {
            try {
                mCamera = Camera.open(mCameraId);
                assert mCamera != null;
            } catch (Exception e) {
                throw new CameraUnavailableException(e);
            }
        } else {
            throw new CameraUnavailableException();
        }
    }

    private void stopPreviewAndFreeCamera() {
        if (mCamera != null) {
            mCamera.stopPreview();
            mCamera.setPreviewCallback(null);
            mCamera.release();
            mCamera = null;
        }
    }

    private void setCamera(Camera camera, Camera.CameraInfo cameraInfo,
                           int displayOrientation) {
        mCamera = camera;
        mCameraInfo = cameraInfo;
        mCamera.setDisplayOrientation(displayOrientation);
        mRotation = displayOrientation;
        mDisplayOrientation = displayOrientation;
        requestLayout();
    }

    /**
     * 保持相机显示比例：竖屏旋转 90/270 后，640×480 帧显示为 480×640（3:4）。
     * View 居中留黑边而不是强制铺满，避免人物被横向或纵向拉伸。
     */
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int availableWidth = MeasureSpec.getSize(widthMeasureSpec);
        int availableHeight = MeasureSpec.getSize(heightMeasureSpec);
        if (availableWidth == 0 || availableHeight == 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        // 预览源是 640×480，竖屏显示后为 480×640，即宽高比 3:4。
        float aspect = (mDisplayOrientation == 90 || mDisplayOrientation == 270)
                ? 3f / 4f : 4f / 3f;
        int measuredWidth = availableWidth;
        int measuredHeight = Math.round(measuredWidth / aspect);
        if (measuredHeight > availableHeight) {
            measuredHeight = availableHeight;
            measuredWidth = Math.round(measuredHeight * aspect);
        }
        setMeasuredDimension(measuredWidth, measuredHeight);
    }

    public int getCameraRotation() {
        return mRotation;
    }

    /** 供人脸框层使用：当前的预览显示旋转角（顺时针） */
    public int getDisplayOrientation() {
        return mDisplayOrientation;
    }

    /** 前置相机预览按自拍习惯为镜像显示，叠加层需同步水平镜像。 */
    public boolean isPreviewMirrored() {
        return mCameraInfo != null
                && mCameraInfo.facing == Camera.CameraInfo.CAMERA_FACING_FRONT;
    }

    /**
     * 计算让预览“正立”显示所需的旋转角（顺时针）：
     * 前置相机用 (info.orientation + 屏幕旋转) 再取镜像补偿；后置用 (info.orientation - 屏幕旋转)。
     * 人脸框层用同一个角度把检测图（sensor 方向）坐标映射到屏幕显示坐标。
     */
    private int computeDisplayOrientation(Camera.CameraInfo info) {
        // Activity 已锁定竖屏，显示旋转只由传感器安装方向决定；不再读取物理屏幕旋转，
        // 避免平板横放时画面方向和检测帧坐标系出现不一致。
        int result;
        if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
            result = (360 - info.orientation) % 360;
        } else {
            result = info.orientation;
        }
        Log.i(TAG, "portrait displayOrientation=" + result);
        return result;
    }
}
