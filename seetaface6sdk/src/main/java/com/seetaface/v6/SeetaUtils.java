package com.seetaface.v6;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Environment;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Arrays;

public final class SeetaUtils {
    private static final String TAG = "SeetaUtils";

    /** 模型目录名，拼到 SD 卡（或 App 私有外部目录）根路径之后 */
    public static final String SEETA_FACE_MODEL_PATH = "/SeetaFace6/models/";

    private static Context sContext;

    /** 必须在拷贝模型 / 初始化引擎前调用（传入 Application 或 Activity 的 Context） */
    public static void init(Context ctx) {
        sContext = ctx.getApplicationContext();
    }

    /**
     * 模型根目录：
     * 直接用 App 私有外部目录（getExternalFilesDirs），若设备有可移动 SD 卡则优先落 SD 卡。
     * 该目录属于 App 私有，全 Android 版本、无需任何存储权限（含 MANAGE_EXTERNAL_STORAGE）即可读写，
     * 引擎照常加载。这样模型“在 SD 卡上”且不会被“所有文件访问权限”卡死。
     */
    private static String getModelRoot() {
        if (sContext != null) {
            File[] dirs = sContext.getExternalFilesDirs(null);
            if (dirs != null && dirs.length > 0) {
                // 倒序取最后一个非空目录：有可移动 SD 卡时通常是它；否则是主外部存储
                for (int i = dirs.length - 1; i >= 0; i--) {
                    if (dirs[i] != null) {
                        return dirs[i].getAbsolutePath() + SEETA_FACE_MODEL_PATH;
                    }
                }
            }
            return sContext.getExternalFilesDir(null).getAbsolutePath() + SEETA_FACE_MODEL_PATH;
        }
        // 兜底（理论上不会走到）
        return Environment.getExternalStorageDirectory().getAbsolutePath() + SEETA_FACE_MODEL_PATH;
    }

    public static String getSeetaFaceModelPath(String model) {
        return getModelRoot() + model;
    }

    /** 仅供上层（MainActivity）判断模型目录是否存在用 */
    public static String getModelRootPath() {
        return getModelRoot();
    }

    public static void copyFilesToPath(InputStream in, File destFile) {
        try {
            BufferedInputStream bis = new BufferedInputStream(in);
            FileOutputStream fos = new FileOutputStream(destFile);
            byte[] buffer = new byte[1024];
            int byteCount;
            while ((byteCount = bis.read(buffer)) != -1) {
                fos.write(buffer, 0, byteCount);
            }
            fos.flush();
            bis.close();
            fos.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static String[] getAssetsModels(Context context) {
        AssetManager assetManager = context.getAssets();
        String[] models = null;
        try {
            models = assetManager.list("models");
        } catch (IOException e) {
            e.printStackTrace();
        }
        return models;
    }

    /**
     * 计算 assets 文件与目标文件的 MD5 是否一致
     */
    public static boolean isAssetsFileIdentical(Context context, String assetFileName, File targetFile) {
        try (InputStream assetStream = context.getAssets().open(assetFileName);
             InputStream fileStream = new FileInputStream(targetFile)) {

            return getMD5(assetStream).equals(getMD5(fileStream));

        } catch (IOException e) {
            e.printStackTrace();
        }
        return false;
    }

    /**
     * 计算输入流的 MD5 值
     */
    private static String getMD5(InputStream inputStream) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }
            StringBuilder hexString = new StringBuilder();
            for (byte b : digest.digest()) {
                hexString.append(String.format("%02x", b));
            }
            return hexString.toString();
        } catch (Exception e) {
            e.printStackTrace();
        }
        return "";
    }

    public static void copyModelsToExternalStorage(Context context) {
        // have assets models
        String[] assetsModels = getAssetsModels(context);
        if (assetsModels == null || assetsModels.length == 0) {
            Log.e(TAG, "copyModels: assets/models 下没有任何模型文件！");
            return;
        }

        // create root directory（App 私有外部目录，无需存储权限）
        String modelPath = getModelRoot();
        Log.i(TAG, "copyModels: 目标模型目录 = " + modelPath);
        File modelPathFile = new File(modelPath);
        if (!modelPathFile.exists()) {
            boolean mk = modelPathFile.mkdirs();
            Log.i(TAG, "copyModels: 创建目录 " + (mk ? "成功" : "失败") + " -> " + modelPathFile.getAbsolutePath());
        }

        int copied = 0;
        if (assetsModels != null && assetsModels.length > 0) {
            try {
                AssetManager assetManager = context.getAssets();
                for (String model : assetsModels) {
                    File destModelFile = new File(modelPath + model);
                    if (!destModelFile.exists()) {
                        String fileName = "models/" + model;
                        copyFilesToPath(assetManager.open(fileName), destModelFile);
                        copied++;
                        Log.d(TAG, "copyModels: 已拷贝 " + fileName + " -> " + destModelFile.getAbsolutePath()
                                + " (" + (destModelFile.exists() ? destModelFile.length() : -1) + " bytes)");
                    } else {
                        Log.d(TAG, "copyModels: 已存在，跳过 " + destModelFile.getAbsolutePath());
                    }
                }
            } catch (IOException e) {
                Log.e(TAG, "copyModels: 拷贝异常！", e);
            }
        }
        File[] exist = modelPathFile.listFiles();
        Log.i(TAG, "copyModels: 完成。assets 模型数=" + assetsModels.length
                + ", 本次新拷=" + copied
                + ", 目录现有文件数=" + (exist == null ? 0 : exist.length)
                + " @ " + modelPath);
    }

    public static boolean shouldCopyAssetsModels(Context context) {
        String modelPath = getModelRoot();
        File modelPathFile = new File(modelPath);
        Log.i(TAG, "shouldCopy: 模型目录 = " + modelPath + ", 目录存在=" + modelPathFile.exists());
        if (modelPathFile.exists()) {
            AssetManager assetManager = context.getAssets();
            String[] assetsModels = getAssetsModels(context);
            if (assetsModels == null || assetsModels.length == 0) {
                // never copy models
                return false;
            }

            /*for (String assetsModel : assetsModels) {
                Log.d(TAG, "shouldCopyAssetsModels assetsModel:" + assetsModel);
            }*/

            String[] models = modelPathFile.list();
            if (models == null || models.length != assetsModels.length) {
                return true;
            }
            for (String model : assetsModels) {
                File destModelFile = new File(modelPath + model);
                String fileName = "models/" + model;
                if(isAssetsFileIdentical(context,fileName,destModelFile)){
                    return true;
                }
            }

            /*for (String model : models) {
                Log.d(TAG, "shouldCopyAssetsModels model:" + model);
            }*/

            // sort and compare array
            Arrays.sort(assetsModels);
            Arrays.sort(models);
            if (Arrays.equals(assetsModels, models)) {
                return false;
            }
        }
        return true;
    }
}
