package com.example.vueproject261217.externalreader;

import com.getcapacitor.JSObject;

/**
 * 読み取り中の一時的なエラー（JS の {@code ReadError}。イベント {@code readError} の中身）。
 *
 * <p>このエラーが来ても読み取りは止まらない（止まったときは {@link ReadStateChange} が届く）。
 * メソッドの失敗（{@link ReaderException}）とは別物。
 */
public final class ReadError {

    /** 一時的に読み取れなかった（ピントが合わない・時間切れなど）。 */
    public static final String READ_FAILED = "E_READ_FAILED";

    private final String source;
    private final String code;
    private final String message;

    /**
     * @param source  エラーを出した SDK（{@link ReaderSource}）
     * @param code    エラーコード（{@link #READ_FAILED} または {@link ReaderException} の定数）
     * @param message 人が読むためのメッセージ
     */
    public ReadError(String source, String code, String message) {
        this.source = source;
        this.code = code;
        this.message = message;
    }

    /** @return エラーを出した SDK */
    public String getSource() {
        return source;
    }

    /** @return エラーコード */
    public String getCode() {
        return code;
    }

    /** @return 人が読むためのメッセージ */
    public String getMessage() {
        return message;
    }

    /** @return JS の {@code ReadError} と同じキーを持つオブジェクト */
    public JSObject toJSObject() {
        JSObject o = new JSObject();
        o.put("source", source);
        o.put("code", code);
        o.put("message", message);
        return o;
    }
}
