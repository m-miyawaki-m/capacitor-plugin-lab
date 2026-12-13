package com.example.mockscanner.plugin;

/**
 * アダプターからプラグイン本体へイベントを知らせる口。
 * これがあるので、アダプターは Capacitor（notifyListeners）を知らずに済む。
 */
public interface ScannerEvents {
    void onResult(ScanResultDto result);

    void onError(String code, String message);

    void onStateChange(String state);
}
