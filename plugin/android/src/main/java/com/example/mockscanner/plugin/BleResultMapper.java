package com.example.mockscanner.plugin;

import com.example.mockble.sdk.BleDevice;
import com.example.mockble.sdk.DecodedData;
import com.example.mockble.sdk.DisconnectReason;
import com.example.mockble.sdk.LinkState;
import com.example.mockble.sdk.Symbology;

/**
 * 外部カメラ（BLE）の SDK の型を、プラグインの型に変換する。
 * 端末カメラの SDK とは型の名前も値も違う（Symbology.DATA_MATRIX など）が、JS に出す形は ScanResultMapper とそろえる。
 * Android にも Capacitor にも依存しないので、通常の JUnit でテストできる。
 */
public final class BleResultMapper {

    private BleResultMapper() {}

    public static ScanResultDto toDto(DecodedData d) {
        return new ScanResultDto(
            d.getText(),
            toFormatName(d.getSymbology()),
            ScanResultMapper.toIso8601Utc(d.getEpochMillis()),
            ScannerSource.EXTERNAL,
            d.getDeviceAddress()
        );
    }

    public static DeviceDto toDto(BleDevice d) {
        return new DeviceDto(d.getAddress(), d.getName(), d.getRssi());
    }

    public static String toFormatName(Symbology s) {
        switch (s) {
            case QR:
                return "qr";
            case EAN13:
                return "ean13";
            case CODE128:
                return "code128";
            case DATA_MATRIX:
                return "datamatrix";
            default:
                throw new IllegalArgumentException("unknown symbology: " + s);
        }
    }

    public static String toConnectionStateName(LinkState s) {
        switch (s) {
            case DISCONNECTED:
                return "disconnected";
            case CONNECTING:
                return "connecting";
            case CONNECTED:
                return "connected";
            default:
                throw new IllegalArgumentException("unknown link state: " + s);
        }
    }

    public static String toReasonName(DisconnectReason r) {
        switch (r) {
            case REQUESTED:
                return "requested";
            case LINK_LOST:
                return "linkLost";
            default:
                throw new IllegalArgumentException("unknown reason: " + r);
        }
    }

    /** SDK の失敗理由を、JS に出すエラーコード（端末カメラと共通の名前）に直す。 */
    public static String toErrorCode(String sdkReason) {
        switch (sdkReason) {
            case "LICENSE_INVALID":
                return "E_LICENSE_INVALID";
            case "NOT_INITIALIZED":
                return "E_NOT_INITIALIZED";
            case "BUSY":
                return "E_ALREADY_SCANNING";
            case "NOT_CONNECTED":
                return "E_NOT_CONNECTED";
            case "ALREADY_CONNECTED":
                return "E_ALREADY_CONNECTED";
            case "DEVICE_NOT_FOUND":
                return "E_DEVICE_NOT_FOUND";
            // 読み取り中の一時的な失敗は、端末カメラと同じコードにそろえる
            case "DECODE_TIMEOUT":
                return "E_SENSOR_TIMEOUT";
            default:
                return "E_UNKNOWN";
        }
    }
}
