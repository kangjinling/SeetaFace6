package com.promise.seetaface6.util;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import com.seetaface.v6.SeetaUtils;

/**
 * 应用进程内唯一的人脸引擎线程。
 *
 * SeetaFace/TenniS native 对象必须在同一线程创建、调用和销毁。注册页、识别页及图片检测
 * 都将工作提交到此线程，页面切换不销毁引擎，因此不会重复加载模型。
 */
public final class FaceEngineThread {
    private static final String TAG = "FaceEngineThread";
    private static volatile FaceEngineThread sInstance;

    public interface ReadyCallback {
        void onReady();
        void onError(Exception error);
    }

    private final Context appContext;
    private final HandlerThread thread;
    private final Handler handler;
    private boolean initializing;
    private boolean ready;

    private FaceEngineThread(Context context) {
        appContext = context.getApplicationContext();
        thread = new HandlerThread("FaceEngineThread");
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    public static FaceEngineThread getInstance(Context context) {
        if (sInstance == null) {
            synchronized (FaceEngineThread.class) {
                if (sInstance == null) {
                    sInstance = new FaceEngineThread(context);
                }
            }
        }
        return sInstance;
    }

    /** 首次仅初始化一次；多页面同时请求时共享同一次初始化。 */
    public void ensureReady(ReadyCallback callback) {
        handler.post(() -> {
            if (ready) {
                callback.onReady();
                return;
            }
            if (initializing) {
                handler.postDelayed(() -> ensureReady(callback), 30L);
                return;
            }
            initializing = true;
            try {
                String modelPath = SeetaUtils.getModelRootPath();
                if (SeetaUtils.shouldCopyAssetsModels(appContext)
                        || !new java.io.File(modelPath).exists()) {
                    Log.i(TAG, "copy models before engine initialization");
                    SeetaUtils.copyModelsToExternalStorage(appContext);
                }
                DetectorEngine.initEngine();
                ready = true;
                Log.i(TAG, "engine ready on " + Thread.currentThread().getName());
                callback.onReady();
            } catch (Exception e) {
                Log.e(TAG, "engine initialization failed", e);
                callback.onError(e);
            } finally {
                initializing = false;
            }
        });
    }

    /** 仅在引擎已就绪时执行；所有 DetectorEngine 调用必须从此入口进入。 */
    public void execute(Runnable task) {
        handler.post(() -> {
            if (!ready) {
                Log.w(TAG, "ignored task because engine is not ready");
                return;
            }
            task.run();
        });
    }

    public boolean isReady() {
        return ready;
    }

    /** 进程结束时显式释放；正常页面切换绝不能调用。 */
    public void shutdown() {
        handler.post(() -> {
            DetectorEngine.destroy();
            ready = false;
            thread.quitSafely();
            sInstance = null;
        });
    }
}
