package com.example.mockble.sdk;

/** SDK の呼び出しが失敗したときの例外。reason で原因を区別する（端末カメラの SDK とは別の型）。 */
public class BleCameraException extends Exception {

    private final String reason;

    public BleCameraException(String reason, String message) {
        super(message);
        this.reason = reason;
    }

    /** 例: LICENSE_INVALID / NOT_INITIALIZED / NOT_CONNECTED / ALREADY_CONNECTED / DEVICE_NOT_FOUND / BUSY */
    public String getReason() {
        return reason;
    }
}
