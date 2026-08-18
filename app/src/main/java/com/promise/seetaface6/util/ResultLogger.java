package com.promise.seetaface6.util;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 把识别结果输出到文件，方便你后续在电脑上查看/对账。
 *
 * 输出位置（app 私有目录，无需存储权限）：
 *   /sdcard/Android/data/com.promise.seetaface6/files/SeetaFace6/result.txt
 *
 * 电脑端用 adb 拉取：
 *   adb pull /sdcard/Android/data/com.promise.seetaface6/files/SeetaFace6/ D:/2026/SeetaFace6Android/output/
 *
 * 仅在「匹配到已知人脸」时写文件，且同一人 3 秒内不重复写，避免刷屏。
 */
public class ResultLogger {

    private static final SimpleDateFormat SDF =
            new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);

    private static ResultLogger sInstance;
    private final File mOutDir;
    private final File mResultFile;

    private String mLastLoggedName = null;
    private long mLastLogTime = 0;

    public static synchronized ResultLogger getInstance(Context ctx) {
        if (sInstance == null) {
            sInstance = new ResultLogger(ctx);
        }
        return sInstance;
    }

    private ResultLogger(Context ctx) {
        mOutDir = new File(ctx.getApplicationContext().getExternalFilesDir(null), "SeetaFace6");
        if (!mOutDir.exists()) mOutDir.mkdirs();
        mResultFile = new File(mOutDir, "result.txt");
    }

    /** 匹配到已知人脸时调用 */
    public synchronized void logMatch(String name, float score, int age, int gender) {
        long now = System.currentTimeMillis();
        // 同一人 3 秒内不重复写
        if (name.equals(mLastLoggedName) && (now - mLastLogTime) < 3000) return;
        mLastLoggedName = name;
        mLastLogTime = now;

        String g = (gender == 0) ? "男" : "女";
        String line = SDF.format(new Date(now))
                + ",name=" + name
                + ",score=" + String.format(Locale.CHINA, "%.4f", score)
                + ",age=" + age
                + ",gender=" + g
                + "\n";
        append(line);
    }

    public File getOutDir() {
        return mOutDir;
    }

    public File getResultFile() {
        return mResultFile;
    }

    private void append(String line) {
        try (FileOutputStream fos = new FileOutputStream(mResultFile, true)) {
            fos.write(line.getBytes("UTF-8"));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
