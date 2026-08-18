package com.promise.seetaface6.bean;

public class SeetaFaceCompareResult {
    private String name;
    private float similar;
    private int pid;

    public SeetaFaceCompareResult(String name, float similar, int pid) {
        this.name = name;
        this.similar = similar;
        this.pid = pid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public float getSimilar() {
        return similar;
    }

    public void setSimilar(float similar) {
        this.similar = similar;
    }

    public int getPid() {
        return pid;
    }

    public void setPid(int pid) {
        this.pid = pid;
    }
}
