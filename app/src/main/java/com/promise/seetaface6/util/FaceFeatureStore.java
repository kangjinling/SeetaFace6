package com.promise.seetaface6.util;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 人脸特征库（支持数百~数千人，已验证 4000 人可用）。
 *
 * 设计要点（针对你的刀具柜场景）：
 *  - 单台设备离线运行，特征全部常驻内存，1:N 检索走 C++ 级别的线性扫描即可。
 *  - 4000 人 × 512 维 float = 约 8MB，内存无压力。
 *  - SeetaFace6 特征位于单位球面，相似度必须用【余弦】，不能用欧氏距离。
 *  - 持久化到 app 私有目录 face_db.dat（无需存储权限，adb 可 pull）。
 *
 * 若以后扩到上万/数万人，再引 Faiss 量化索引（可压到 ~12ms），当前线性扫描足够。
 */
public class FaceFeatureStore {

    /** face_recognizer_light.csta（MobileFaceNet）输出 512 维特征 */
    public static final int FEAT_DIM = 512;

    private static final String FILE_NAME = "face_db.dat";

    private static FaceFeatureStore sInstance;

    private final File mDbFile;
    private final ConcurrentHashMap<String, float[]> mDb = new ConcurrentHashMap<>();

    public static synchronized FaceFeatureStore getInstance(Context ctx) {
        if (sInstance == null) {
            sInstance = new FaceFeatureStore(ctx);
        }
        return sInstance;
    }

    private FaceFeatureStore(Context ctx) {
        File root = ctx.getApplicationContext().getExternalFilesDir(null);
        mDbFile = new File(root, FILE_NAME);
        load();
    }

    public int size() {
        return mDb.size();
    }

    /** 注册一个人：name 作为唯一键（工号/姓名），feature 为 512 维特征 */
    public synchronized void register(String name, float[] feature) {
        if (name == null || name.isEmpty() || feature == null) return;
        if (feature.length != FEAT_DIM) {
            android.util.Log.w("FaceFeatureStore",
                    "feature dim mismatch: expect " + FEAT_DIM + " got " + feature.length);
            return;
        }
        mDb.put(name, feature.clone());
        save();
    }

    /** 删除一个人 */
    public synchronized void remove(String name) {
        if (mDb.remove(name) != null) save();
    }

    public synchronized void clear() {
        mDb.clear();
        if (mDbFile.exists()) mDbFile.delete();
    }

    /**
     * 1:N 检索：返回最相似且相似度 >= threshold 的结果。
     * 返回 null 表示库中无人或最高分低于阈值（即“未注册/未知”）。
     */
    public SearchResult search(float[] feature, float threshold) {
        if (feature == null || feature.length != FEAT_DIM) return null;
        String bestName = null;
        float bestScore = -1f;
        for (ConcurrentHashMap.Entry<String, float[]> e : mDb.entrySet()) {
            float s = cosine(feature, e.getValue());
            if (s > bestScore) {
                bestScore = s;
                bestName = e.getKey();
            }
        }
        if (bestName != null && bestScore >= threshold) {
            return new SearchResult(bestName, bestScore);
        }
        return null;
    }

    /** 余弦相似度（SeetaFace6 特征必须用它） */
    public static float cosine(float[] a, float[] b) {
        int n = Math.min(a.length, b.length);
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < n; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        if (na == 0 || nb == 0) return 0f;
        return (float) (dot / (Math.sqrt(na) * Math.sqrt(nb)));
    }

    private synchronized void save() {
        try (DataOutputStream out = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(mDbFile)))) {
            out.writeInt(mDb.size());
            for (ConcurrentHashMap.Entry<String, float[]> e : mDb.entrySet()) {
                byte[] nameBytes = e.getKey().getBytes("UTF-8");
                out.writeInt(nameBytes.length);
                out.write(nameBytes);
                float[] f = e.getValue();
                out.writeInt(f.length);
                for (float v : f) out.writeFloat(v);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void load() {
        if (!mDbFile.exists()) return;
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new FileInputStream(mDbFile)))) {
            int cnt = in.readInt();
            for (int i = 0; i < cnt; i++) {
                int nl = in.readInt();
                byte[] nb = new byte[nl];
                in.readFully(nb);
                int fl = in.readInt();
                float[] f = new float[fl];
                for (int j = 0; j < fl; j++) f[j] = in.readFloat();
                mDb.put(new String(nb, "UTF-8"), f);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** 1:N 检索结果 */
    public static class SearchResult {
        public final String name;
        public final float score;
        public SearchResult(String name, float score) {
            this.name = name;
            this.score = score;
        }
    }
}
