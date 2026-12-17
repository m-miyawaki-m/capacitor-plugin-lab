package com.example.vueproject261217.externalreader;

/**
 * プラグインのメソッドが失敗したことを表す例外（JS の {@code ReaderException}）。
 *
 * <p>アダプターは SDK の例外やエラー番号を、必ずこの例外に直してから投げる（SDK の型をプラグインに漏らさない）。
 * プラグインは {@code call.reject(getMessage(), getCode())} で JS に返し、JS では {@code error.code} で読める。
 *
 * <p>エラーコードの一覧（JS の {@code ReaderErrorCode} と同じ値）は、このクラスの定数。
 */
public class ReaderException extends Exception {

    /** {@code initialize()} をまだ呼んでいない。 */
    public static final String NOT_INITIALIZED = "E_NOT_INITIALIZED";
    /** ライセンスキーが不正。 */
    public static final String LICENSE_INVALID = "E_LICENSE_INVALID";
    /** その SDK はすでに読み取り中。 */
    public static final String ALREADY_READING = "E_ALREADY_READING";
    /** 引数が足りない・範囲外。 */
    public static final String INVALID_ARGUMENT = "E_INVALID_ARGUMENT";
    /** {@code source} が {@code camera} / {@code device} 以外。 */
    public static final String INVALID_SOURCE = "E_INVALID_SOURCE";
    /** 付属機器につながっていない。 */
    public static final String NOT_CONNECTED = "E_NOT_CONNECTED";
    /** 付属機器にすでにつながっている（つなぎに行っている）。 */
    public static final String ALREADY_CONNECTED = "E_ALREADY_CONNECTED";
    /** 指定した付属機器が見つからない・つながらなかった。 */
    public static final String DEVICE_NOT_FOUND = "E_DEVICE_NOT_FOUND";
    /** 権限（カメラ・Bluetooth）がない。 */
    public static final String PERMISSION_DENIED = "PERMISSION_DENIED";
    /** 上のどれにも当てはまらない SDK のエラー。 */
    public static final String SDK_ERROR = "E_SDK_ERROR";

    private final String code;

    /**
     * @param code    このクラスの定数のどれか
     * @param message 人が読むためのメッセージ
     */
    public ReaderException(String code, String message) {
        super(message);
        this.code = code;
    }

    /** @return エラーコード（このクラスの定数のどれか） */
    public String getCode() {
        return code;
    }
}
