package com.example.mockscanner.plugin;

import com.example.mockscanner.sdk.BarcodeFormat;
import com.example.mockscanner.sdk.ScanResult;
import com.example.mockscanner.sdk.ScannerState;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * SDK の型をプラグインの型に変換する。
 * 実物の SDK に差し替えるときは、ScannerSdkAdapter と並んでここを書き換える。
 * Android にも Capacitor にも依存しないので、通常の JUnit でテストできる。
 */
public final class ScanResultMapper {

    private ScanResultMapper() {}

    public static ScanResultDto toDto(ScanResult r) {
        return new ScanResultDto(r.getRawValue(), toFormatName(r.getFormat()), toIso8601Utc(r.getTimestampMillis()));
    }

    public static String toFormatName(BarcodeFormat f) {
        switch (f) {
            case QR_CODE:
                return "qr";
            case EAN_13:
                return "ean13";
            case CODE_128:
                return "code128";
            default:
                throw new IllegalArgumentException("unknown format: " + f);
        }
    }

    public static String toStateName(ScannerState s) {
        switch (s) {
            case IDLE:
                return "idle";
            case SCANNING:
                return "scanning";
            case STOPPED:
                return "stopped";
            default:
                throw new IllegalArgumentException("unknown state: " + s);
        }
    }

    /** minSdk 24 では java.time が使えないため SimpleDateFormat を使う（スレッド安全でないので毎回作る）。 */
    public static String toIso8601Utc(long millis) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(millis));
    }
}
