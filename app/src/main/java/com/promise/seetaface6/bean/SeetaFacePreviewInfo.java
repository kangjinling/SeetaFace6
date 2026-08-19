package com.promise.seetaface6.bean;


import com.seetaface.v6.SeetaTrackingFaceInfo;

public class SeetaFacePreviewInfo {
    private SeetaTrackingFaceInfo faceInfo;
    private int age;
    /**
     * 0:男
     * 1：女
     */
    private int gender;

    private float[] feat;
    /** 本帧是否刚完成关键点与特征提取；采样、比对只能消费新鲜特征。 */
    private boolean featureFresh;
    /** 静默活体状态，取 FaceAntiSpoofing.STATUS_*。 */
    private int livenessStatus = -1;

    private int pid;

    private boolean registered;
    private String name;
    private String address;
    private String consNo;
    private String lastDate;
    private String businessType;
    /**
     * 一定时间内人脸是否重复出现
     */
    private Boolean repeat;
    private  String userId;

    public SeetaFacePreviewInfo() {
    }

    public SeetaFacePreviewInfo(SeetaTrackingFaceInfo faceInfo, int age, int gender, int pid) {
        this.faceInfo = faceInfo;
        this.age = age;
        this.gender = gender;
        this.pid = pid;
    }

    public SeetaTrackingFaceInfo getFaceInfo() {
        return faceInfo;
    }

    public void setFaceInfo(SeetaTrackingFaceInfo faceInfo) {
        this.faceInfo = faceInfo;
    }

    public int getAge() {
        return age;
    }

    public void setAge(int age) {
        this.age = age;
    }

    public int getGender() {
        return gender;
    }

    public void setGender(int gender) {
        this.gender = gender;
    }

    public float[] getFeat() {
        return feat;
    }

    public void setFeat(float[] feat) {
        this.feat = feat;
    }

    public boolean isFeatureFresh() {
        return featureFresh;
    }

    public void setFeatureFresh(boolean featureFresh) {
        this.featureFresh = featureFresh;
    }

    public int getLivenessStatus() {
        return livenessStatus;
    }

    public void setLivenessStatus(int livenessStatus) {
        this.livenessStatus = livenessStatus;
    }

    public int getPid() {
        return pid;
    }

    public void setPid(int pid) {
        this.pid = pid;
    }

    public boolean isRegistered() {
        return registered;
    }

    public void setRegistered(boolean registered) {
        this.registered = registered;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getConsNo() {
        return consNo;
    }

    public void setConsNo(String consNo) {
        this.consNo = consNo;
    }

    public String getLastDate() {
        return lastDate;
    }

    public void setLastDate(String lastDate) {
        this.lastDate = lastDate;
    }

    public String getBusinessType() {
        return businessType;
    }

    public void setBusinessType(String businessType) {
        this.businessType = businessType;
    }

    public Boolean getRepeat() {
        return repeat;
    }

    public void setRepeat(Boolean repeat) {
        this.repeat = repeat;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }
}
