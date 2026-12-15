package com.example.mockscanner.plugin;

/**
 * プラグインが JS に渡す読み取り結果。両方のカメラで同じ形。
 * SDK の型（ScanResult / DecodedData など）を JS 側へ漏らさないための、プラグイン内部の型。
 */
public final class ScanResultDto {

    private final String value;
    private final String format;
    private final String scannedAt;
    private final String source;
    private final String deviceId;

    public ScanResultDto(String value, String format, String scannedAt, String source, String deviceId) {
        this.value = value;
        this.format = format;
        this.scannedAt = scannedAt;
        this.source = source;
        this.deviceId = deviceId;
    }

    public String getValue() {
        return value;
    }

    /** qr / ean13 / code128 / datamatrix */
    public String getFormat() {
        return format;
    }

    /** ISO 8601（UTC） */
    public String getScannedAt() {
        return scannedAt;
    }

    /** builtin / external */
    public String getSource() {
        return source;
    }

    /** 外部カメラのときだけ。端末カメラでは null */
    public String getDeviceId() {
        return deviceId;
    }
}
