package com.example.mockscanner.plugin;

/** startScan のオプション（JS から来た値）。どのアダプターにも同じ形で渡す。 */
public final class ScanRequest {

    public static final long DEFAULT_INTERVAL_MS = 1000;
    public static final double DEFAULT_ERROR_RATE = 0.1;
    public static final double DEFAULT_LINK_LOSS_RATE = 0.0;

    private final long intervalMs;
    private final double errorRate;
    private final double linkLossRate;

    public ScanRequest(long intervalMs, double errorRate, double linkLossRate) {
        this.intervalMs = intervalMs;
        this.errorRate = errorRate;
        this.linkLossRate = linkLossRate;
    }

    /** null の項目は既定値にする。 */
    public static ScanRequest of(Double intervalMs, Double errorRate, Double linkLossRate) {
        return new ScanRequest(
            intervalMs == null ? DEFAULT_INTERVAL_MS : intervalMs.longValue(),
            errorRate == null ? DEFAULT_ERROR_RATE : errorRate,
            linkLossRate == null ? DEFAULT_LINK_LOSS_RATE : linkLossRate
        );
    }

    public long getIntervalMs() {
        return intervalMs;
    }

    public double getErrorRate() {
        return errorRate;
    }

    /** 外部カメラ（ダミー）だけが使う。端末カメラは無視する。 */
    public double getLinkLossRate() {
        return linkLossRate;
    }
}
