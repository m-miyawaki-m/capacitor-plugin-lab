package com.example.mockscanner.plugin;

/**
 * プラグインが JS に渡す読み取り結果。
 * SDK の型（ScanResult / BarcodeFormat）を JS 側へ漏らさないための、プラグイン内部の型。
 */
public final class ScanResultDto {

    private final String value;
    private final String format;
    private final String scannedAt;

    public ScanResultDto(String value, String format, String scannedAt) {
        this.value = value;
        this.format = format;
        this.scannedAt = scannedAt;
    }

    public String getValue() {
        return value;
    }

    /** qr / ean13 / code128 */
    public String getFormat() {
        return format;
    }

    /** ISO 8601（UTC） */
    public String getScannedAt() {
        return scannedAt;
    }
}
