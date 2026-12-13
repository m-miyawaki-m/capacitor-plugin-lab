package com.example.mockscanner.sdk;

/** 読み取りの設定。 */
public final class ScanConfig {

    public static final long MIN_INTERVAL_MS = 100;

    private final long intervalMs;
    private final double errorRate;

    /**
     * @param intervalMs 結果を出す間隔（100 以上）
     * @param errorRate  1 回ごとにエラーを出す確率（0〜1）
     */
    public ScanConfig(long intervalMs, double errorRate) {
        if (intervalMs < MIN_INTERVAL_MS) {
            throw new IllegalArgumentException("intervalMs must be >= " + MIN_INTERVAL_MS + ": " + intervalMs);
        }
        if (!(errorRate >= 0.0 && errorRate <= 1.0)) {
            throw new IllegalArgumentException("errorRate must be between 0 and 1: " + errorRate);
        }
        this.intervalMs = intervalMs;
        this.errorRate = errorRate;
    }

    public static ScanConfig defaults() {
        return new ScanConfig(1000, 0.1);
    }

    public long getIntervalMs() {
        return intervalMs;
    }

    public double getErrorRate() {
        return errorRate;
    }
}
