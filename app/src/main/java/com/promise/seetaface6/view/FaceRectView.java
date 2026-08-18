package com.promise.seetaface6.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;

/**
 * 叠加在相机预览之上的画框层。
 * 检测得到的矩形是“图像坐标系”（NV21 转出的 Bitmap，sensor 原始方向）；
 * 而预览按 displayOrientation 旋转后显示，所以必须把矩形按同一旋转角映射到屏幕显示坐标，
 * 框才会落在脸上（竖屏前置相机尤其重要，否则会差 90°、画到可视区外）。
 */
public class FaceRectView extends View {
    private final Paint mPaint = new Paint();
    private Rect mFaceRect;
    private int mFrameWidth;
    private int mFrameHeight;
    private int mDisplayOrientation = 0;

    public FaceRectView(Context context) {
        super(context);
        init();
    }

    public FaceRectView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public FaceRectView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    private void init() {
        mPaint.setColor(Color.GREEN);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(4f);
        mPaint.setAntiAlias(true);
    }

    /**
     * 设置当前帧最大人脸矩形（图像坐标系）+ 预览旋转角。
     * face 为 null 即清框。
     */
    public void setFace(Rect face, int frameWidth, int frameHeight, int displayOrientation) {
        mFaceRect = face;
        mFrameWidth = frameWidth;
        mFrameHeight = frameHeight;
        mDisplayOrientation = ((displayOrientation % 360) + 360) % 360;
        postInvalidate();
    }

    public void clear() {
        mFaceRect = null;
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mFaceRect == null || mFrameWidth <= 0 || mFrameHeight <= 0) {
            return;
        }
        int viewW = getWidth();
        int viewH = getHeight();
        if (viewW == 0 || viewH == 0) {
            return;
        }

        // 旋转 90/270 时，显示后图像宽高互换
        boolean swap = (mDisplayOrientation == 90 || mDisplayOrientation == 270);
        int dispW = swap ? mFrameHeight : mFrameWidth;
        int dispH = swap ? mFrameWidth : mFrameHeight;

        // 把矩形四个角从图像坐标映射到“显示坐标”（与 setDisplayOrientation 同一旋转方向）
        float[] pts = new float[]{
                mFaceRect.left, mFaceRect.top,
                mFaceRect.right, mFaceRect.top,
                mFaceRect.right, mFaceRect.bottom,
                mFaceRect.left, mFaceRect.bottom
        };
        for (int i = 0; i < pts.length; i += 2) {
            mapSensorToDisplay(pts, i);
        }
        float minX = Math.min(Math.min(pts[0], pts[2]), Math.min(pts[4], pts[6]));
        float maxX = Math.max(Math.max(pts[0], pts[2]), Math.max(pts[4], pts[6]));
        float minY = Math.min(Math.min(pts[1], pts[3]), Math.min(pts[5], pts[7]));
        float maxY = Math.max(Math.max(pts[1], pts[3]), Math.max(pts[5], pts[7]));

        float left = minX * viewW / dispW;
        float top = minY * viewH / dispH;
        float right = maxX * viewW / dispW;
        float bottom = maxY * viewH / dispH;
        canvas.drawRect(left, top, right, bottom, mPaint);
    }

    /** 将图像坐标点 (pts[i], pts[i+1]) 按 displayOrientation 顺时针旋转到显示坐标 */
    private void mapSensorToDisplay(float[] pts, int i) {
        float x = pts[i];
        float y = pts[i + 1];
        float nx, ny;
        switch (mDisplayOrientation) {
            case 90:
                nx = mFrameHeight - y;
                ny = x;
                break;
            case 270:
                nx = y;
                ny = mFrameWidth - x;
                break;
            case 180:
                nx = mFrameWidth - x;
                ny = mFrameHeight - y;
                break;
            default: // 0
                nx = x;
                ny = y;
                break;
        }
        // 前置相机预览默认不镜像（setDisplayOrientation 只旋转）；如需自拍镜像改成 dispW - nx 即可
        pts[i] = nx;
        pts[i + 1] = ny;
    }
}
