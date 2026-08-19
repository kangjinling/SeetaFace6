package com.promise.seetaface6.util;


/**
 * Created by yummy on 17-12-7.
 */

public class AppConfig {

    /** 实时识别只接受边长不少于该值的人脸，避免远距离小脸误识。 */
    /** 当前 480x640 预览下，96px 可保证特征质量并适配平板正常使用距离。 */
    public static final int MIN_FACE_SIZE = 96;
    public static final int CAMERA_PREVIEW_WIDTH = 640;
    public static final int CAMERA_PREVIEW_HEIGHT = 480;

    public static final int IMAGE_WIDTH = 480;
    public static final int IMAGE_HEIGHT = 640;

    /** 轻量人脸跟踪刷新间隔；只允许单帧在途，避免积压。 */
    public static final long CAMERA_ANALYZE_INTERVAL_MS = 80L;
    /** 特征、年龄、性别属于重推理，稳定后按此间隔执行，不能阻塞每帧画框。 */
    public static final long FACE_ATTRIBUTE_INTERVAL_MS = 1200L;
    /** 同一跟踪人脸连续稳定帧数，达到后才开始比对或采样注册。 */
    public static final int STABLE_FRAME_COUNT = 3;
    /** 相邻分析帧中，人脸中心允许的最大移动像素。 */
    public static final int MAX_FACE_MOVE_PIXELS = 22;
    /** 注册时融合的稳定特征帧数量。 */
    public static final int REGISTER_FEATURE_SAMPLE_COUNT = 5;
    /** 识别到同一库内人员的连续确认帧数。 */
    public static final int MATCH_CONFIRM_FRAME_COUNT = 2;
    /** 已确认人员的重复业务记录冷却时间。 */
    public static final long MATCH_COOLDOWN_MS = 1500L;
    /** 识别页确认结果在同一张脸持续出现时的保持时间，避免缓存帧覆盖造成闪烁。 */
    public static final long RECOGNITION_RESULT_HOLD_MS = 1800L;
    /** 未识别人员需连续得到该结论的特征帧数，避免一次低质量特征闪出未知状态。 */
    public static final int UNKNOWN_CONFIRM_FRAME_COUNT = 2;
    /** Seeta MobileFaceNet 本地 1:N 默认阈值，需结合现场数据复测。 */
    public static final float FACE_MATCH_THRESHOLD = 0.62f;

    /** 启用 Seeta 双模型静默活体；假体、模糊和检测中均不得注册或识别通过。 */
    public static final boolean ENABLE_SILENT_LIVENESS = true;
    /** Video 活体连续帧数；按当前 80ms 分析间隔，约 0.4 秒后可得出结论。 */
    public static final int LIVENESS_VIDEO_FRAME_COUNT = 5;

}
