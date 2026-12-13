package com.example.mockscanner.sdk;

/**
 * 読み取りのたびに呼ばれるコールバック。
 * SDK 内部のスレッドから呼ばれる（呼び出し元の UI スレッドではない）。
 */
public interface ScanListener {
    void onScanned(ScanResult result);

    void onError(ScanError error);

    void onStateChanged(ScannerState state);
}
