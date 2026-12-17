package com.example.vueproject261217.device;

import com.example.vueproject261217.externalreader.ConnectionChange;
import com.example.vueproject261217.externalreader.DeviceInfo;
import com.example.vueproject261217.externalreader.ReadError;
import com.example.vueproject261217.externalreader.ReadResult;
import com.example.vueproject261217.externalreader.ReaderException;
import com.example.vueproject261217.externalreader.ReaderSource;
import com.vendor.devicesdk.DeviceSdk;
import java.time.Instant;

/**
 * 付属機器用 SDK の値を、プラグイン（JS）の形に直す。
 *
 * <p>状態を持たない、変換だけのクラス。SDK を差し替えて値の表し方が変わったら、ここを直す。
 *
 * <table>
 *   <caption>付属機器用 SDK の値 → プラグインの値</caption>
 *   <tr><th>SDK</th><th>プラグイン</th></tr>
 *   <tr><td>{@code Peripheral}（address・name・rssi）</td><td>{@link DeviceInfo}（deviceId・name・rssi）</td></tr>
 *   <tr><td>形式名 {@code "QR"} / {@code "EAN13"} / {@code "CODE128"} / {@code "DATAMATRIX"}</td>
 *       <td>{@code qr} / {@code ean13} / {@code code128} / {@code datamatrix}（それ以外は {@code unknown}）</td></tr>
 *   <tr><td>時刻（エポックミリ秒）</td><td>ISO 8601 の文字列（UTC）</td></tr>
 *   <tr><td>{@code REASON_USER} / {@code REASON_LINK_LOST}</td><td>{@code requested} / {@code linkLost}</td></tr>
 *   <tr><td>{@code ERROR_LICENSE} / {@code ERROR_NOT_INITIALIZED} / {@code ERROR_NOT_FOUND} /
 *       {@code ERROR_NOT_CONNECTED} / {@code ERROR_BUSY}</td>
 *       <td>{@code E_LICENSE_INVALID} / {@code E_NOT_INITIALIZED} / {@code E_DEVICE_NOT_FOUND} /
 *       {@code E_NOT_CONNECTED} / {@code E_ALREADY_READING}（それ以外は {@code E_SDK_ERROR}）</td></tr>
 *   <tr><td>{@code ERROR_READ}（読み取り中）</td><td>{@code E_READ_FAILED}</td></tr>
 * </table>
 */
public final class DeviceSdkMapper {

    private DeviceSdkMapper() {}

    /**
     * 見つかった機器を直す。
     *
     * @param p SDK の機器
     * @return プラグインの機器
     */
    public static DeviceInfo toDeviceInfo(DeviceSdk.Peripheral p) {
        return new DeviceInfo(p.getAddress(), p.getName(), p.getRssi());
    }

    /**
     * 読み取り結果を直す。
     *
     * @param payload  SDK の結果
     * @param deviceId 読み取った機器の ID
     * @return プラグインの結果
     */
    public static ReadResult toReadResult(DeviceSdk.Payload payload, String deviceId) {
        return new ReadResult(
            payload.getBarcode(),
            toFormat(payload.getCodeType()),
            Instant.ofEpochMilli(payload.getReceivedAt()).toString(),
            ReaderSource.DEVICE,
            deviceId
        );
    }

    /**
     * 形式名を、JS の形式名に直す。
     *
     * @param codeType SDK の形式名
     * @return {@code ReadResult.FORMAT_*}
     */
    public static String toFormat(String codeType) {
        if (codeType == null) {
            return ReadResult.FORMAT_UNKNOWN;
        }
        switch (codeType) {
            case "QR":
                return ReadResult.FORMAT_QR;
            case "EAN13":
                return ReadResult.FORMAT_EAN13;
            case "CODE128":
                return ReadResult.FORMAT_CODE128;
            case "DATAMATRIX":
                return ReadResult.FORMAT_DATAMATRIX;
            default:
                return ReadResult.FORMAT_UNKNOWN;
        }
    }

    /**
     * 切断の理由を直す。
     *
     * @param reason SDK の理由の番号
     * @return {@code ConnectionChange.REASON_*}
     */
    public static String toDisconnectReason(int reason) {
        return reason == DeviceSdk.REASON_USER ? ConnectionChange.REASON_REQUESTED : ConnectionChange.REASON_LINK_LOST;
    }

    /**
     * 読み取り中のエラーを直す。
     *
     * @param errorCode SDK のエラー番号
     * @param message   SDK のメッセージ
     * @return プラグインの読み取りエラー
     */
    public static ReadError toReadError(int errorCode, String message) {
        String code = errorCode == DeviceSdk.ERROR_READ ? ReadError.READ_FAILED : ReaderException.SDK_ERROR;
        return new ReadError(ReaderSource.DEVICE, code, message);
    }

    /**
     * SDK の例外を、プラグインの例外に直す。
     *
     * @param e SDK の例外
     * @return プラグインの例外（JS には {@code code} と {@code message} が届く）
     */
    public static ReaderException toReaderException(DeviceSdk.DeviceSdkException e) {
        switch (e.getErrorCode()) {
            case DeviceSdk.ERROR_LICENSE:
                return new ReaderException(ReaderException.LICENSE_INVALID, "付属機器用 SDK のライセンスキーが不正です");
            case DeviceSdk.ERROR_NOT_INITIALIZED:
                return new ReaderException(ReaderException.NOT_INITIALIZED, "付属機器用 SDK が初期化されていません");
            case DeviceSdk.ERROR_NOT_FOUND:
                return new ReaderException(ReaderException.DEVICE_NOT_FOUND, "付属機器が見つかりません");
            case DeviceSdk.ERROR_NOT_CONNECTED:
                return new ReaderException(ReaderException.NOT_CONNECTED, "付属機器につながっていません");
            case DeviceSdk.ERROR_BUSY:
                return new ReaderException(ReaderException.ALREADY_READING, "付属機器は処理中です");
            default:
                return new ReaderException(
                    ReaderException.SDK_ERROR,
                    "付属機器用 SDK のエラー（" + e.getErrorCode() + "）: " + e.getMessage()
                );
        }
    }
}
