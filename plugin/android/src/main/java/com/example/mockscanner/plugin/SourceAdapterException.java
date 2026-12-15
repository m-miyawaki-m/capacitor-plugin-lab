package com.example.mockscanner.plugin;

/**
 * アダプターの呼び出しが失敗したときの、プラグイン共通の例外。
 * 2 つの SDK はそれぞれ別の例外の型を持つので、アダプターの中でこの型に直してから境界（MockScannerPlugin）に渡す。
 * code はそのまま JS の `call.reject(message, code)` の code になる。
 */
public class SourceAdapterException extends Exception {

    private final String code;

    public SourceAdapterException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
