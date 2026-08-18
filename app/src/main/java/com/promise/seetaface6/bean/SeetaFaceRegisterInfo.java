package com.promise.seetaface6.bean;

public class SeetaFaceRegisterInfo {
    private float[] feats;
    private String name;

    public SeetaFaceRegisterInfo(float[] feats, String name) {
        this.feats = feats;
        this.name = name;
    }

    public float[] getFeats() {
        return feats;
    }

    public void setFeats(float[] feats) {
        this.feats = feats;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
