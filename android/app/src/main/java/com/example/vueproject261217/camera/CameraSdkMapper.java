package com.example.vueproject261217.camera;

import com.example.vueproject261217.externalreader.ReadError;
import com.example.vueproject261217.externalreader.ReadResult;
import com.example.vueproject261217.externalreader.ReaderException;
import com.example.vueproject261217.externalreader.ReaderSource;
import com.vendor.camerasdk.CameraSdk;
import java.time.Instant;

/**
 * カメラ用 SDK の値を、プラグイン（JS）の形に直す。
 *
 * <p>状態を持たない、変換だけのクラス。SDK を差し替えて値の表し方が変わったら、ここを直す。
 *
 * <table>
 *   <caption>カメラ用 SDK の値 → プラグインの値</caption>
 *   <tr><th>SDK</th><th>プラグイン</th></tr>
 *   <tr><td>{@code SYMBOLOGY_QR} / {@code SYMBOLOGY_EAN13} / {@code SYMBOLOGY_CODE128}</td>
 *       <td>{@code qr} / {@code ean13} / {@code code128}（それ以外は {@code unknown}）</td></tr>
 *   <tr><td>時刻（エポックミリ秒）</td><td>ISO 8601 の文字列（UTC）</td></tr>
 *   <tr><td>{@code ERROR_LICENSE} / {@code ERROR_NOT_INITIALIZED} / {@code ERROR_BUSY}</td>
 *       <td>{@code E_LICENSE_INVALID} / {@code E_NOT_INITIALIZED} / {@code E_ALREADY_READING}（それ以外は {@code E_SDK_ERROR}）</td></tr>
 *   <tr><td>{@code ERROR_TIMEOUT}（読み取り中）</td><td>{@code E_READ_FAILED}</td></tr>
 * </table>
 */
public final class CameraSdkMapper {

    private CameraSdkMapper() {}

    /**
     * 読み取り結果を直す。
     *
     * @param data SDK の結果
     * @return プラグインの結果（{@code deviceId} は無し）
     */
    public static ReadResult toReadResult(CameraSdk.ScanData data) {
        return new ReadResult(
            data.getText(),
            toFormat(data.getSymbology()),
            Instant.ofEpochMilli(data.getTimestampMillis()).toString(),
            ReaderSource.CAMERA,
            null
        );
    }

    /**
     * 形式の番号を、JS の形式名に直す。
     *
     * @param symbology SDK の形式の番号
     * @return {@code ReadResult.FORMAT_*}
     */
    public static String toFormat(int symbology) {
        switch (symbology) {
            case CameraSdk.SYMBOLOGY_QR:
                return ReadResult.FORMAT_QR;
            case CameraSdk.SYMBOLOGY_EAN13:
                return ReadResult.FORMAT_EAN13;
            case CameraSdk.SYMBOLOGY_CODE128:
                return ReadResult.FORMAT_CODE128;
            default:
                return ReadResult.FORMAT_UNKNOWN;
        }
    }

    /**
     * 読み取り中のエラーを直す。
     *
     * @param errorCode SDK のエラー番号
     * @param message   SDK のメッセージ
     * @return プラグインの読み取りエラー
     */
    public static ReadError toReadError(int errorCode, String message) {
        String code = errorCode == CameraSdk.ERROR_TIMEOUT ? ReadError.READ_FAILED : ReaderException.SDK_ERROR;
        return new ReadError(ReaderSource.CAMERA, code, message);
    }

    /**
     * SDK の例外を、プラグインの例外に直す。
     *
     * @param e SDK の例外
     * @return プラグインの例外（JS には {@code code} と {@code message} が届く）
     */
    public static ReaderException toReaderException(CameraSdk.CameraSdkException e) {
        switch (e.getErrorCode()) {
            case CameraSdk.ERROR_LICENSE:
                return new ReaderException(ReaderException.LICENSE_INVALID, "カメラ用 SDK のライセンスキーが不正です");
            case CameraSdk.ERROR_NOT_INITIALIZED:
                return new ReaderException(ReaderException.NOT_INITIALIZED, "カメラ用 SDK が初期化されていません");
            case CameraSdk.ERROR_BUSY:
                return new ReaderException(ReaderException.ALREADY_READING, "カメラはすでに読み取り中です");
            default:
                return new ReaderException(
                    ReaderException.SDK_ERROR,
                    "カメラ用 SDK のエラー（" + e.getErrorCode() + "）: " + e.getMessage()
                );
        }
    }
}
