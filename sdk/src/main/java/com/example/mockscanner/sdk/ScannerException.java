package com.example.mockscanner.sdk;

/** SDK の呼び出しが失敗したときの例外。code で原因を区別する。 */
public class ScannerException extends Exception {

    private final String code;

    public ScannerException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
