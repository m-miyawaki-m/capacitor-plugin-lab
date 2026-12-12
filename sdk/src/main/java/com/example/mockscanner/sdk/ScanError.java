package com.example.mockscanner.sdk;

/** 読み取り中に起きた一時的なエラー。読み取りは止まらない。 */
public final class ScanError {

    private final String code;
    private final String message;

    public ScanError(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
