package com.example.mockble.sdk;

/** 読み取りの設定。 */
public final class TriggerSettings {

    public static final long MIN_INTERVAL_MS = 100;

    private final long intervalMs;
    private final double failureRate;
    private final double linkLossRate;

    /**
     * @param intervalMs   結果を出す間隔（100 以上）
     * @param failureRate  1 回ごとに読み取り失敗を出す確率（0〜1）
     * @param linkLossRate 1 回ごとに接続が切れる確率（0〜1）。抜けた場合の動きを試すためのダミー専用の設定
     */
    public TriggerSettings(long intervalMs, double failureRate, double linkLossRate) {
        if (intervalMs < MIN_INTERVAL_MS) {
            throw new IllegalArgumentException("intervalMs must be >= " + MIN_INTERVAL_MS + ": " + intervalMs);
        }
        if (!(failureRate >= 0.0 && failureRate <= 1.0)) {
            throw new IllegalArgumentException("failureRate must be between 0 and 1: " + failureRate);
        }
        if (!(linkLossRate >= 0.0 && linkLossRate <= 1.0)) {
            throw new IllegalArgumentException("linkLossRate must be between 0 and 1: " + linkLossRate);
        }
        this.intervalMs = intervalMs;
        this.failureRate = failureRate;
        this.linkLossRate = linkLossRate;
    }

    public long getIntervalMs() {
        return intervalMs;
    }

    public double getFailureRate() {
        return failureRate;
    }

    public double getLinkLossRate() {
        return linkLossRate;
    }
}
