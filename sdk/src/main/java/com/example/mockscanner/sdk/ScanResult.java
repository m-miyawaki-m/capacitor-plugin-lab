package com.example.mockscanner.sdk;

/** 1 回分の読み取り結果。 */
public final class ScanResult {

    private final String rawValue;
    private final BarcodeFormat format;
    private final long timestampMillis;

    public ScanResult(String rawValue, BarcodeFormat format, long timestampMillis) {
        this.rawValue = rawValue;
        this.format = format;
        this.timestampMillis = timestampMillis;
    }

    public String getRawValue() {
        return rawValue;
    }

    public BarcodeFormat getFormat() {
        return format;
    }

    public long getTimestampMillis() {
        return timestampMillis;
    }

    @Override
    public String toString() {
        return "ScanResult{" + format + ", " + rawValue + "}";
    }
}
