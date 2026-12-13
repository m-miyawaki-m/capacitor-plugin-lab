package com.example.mockscanner.plugin;

import com.example.mockscanner.sdk.MockScannerSdk;
import com.example.mockscanner.sdk.ScanConfig;
import com.example.mockscanner.sdk.ScanError;
import com.example.mockscanner.sdk.ScanListener;
import com.example.mockscanner.sdk.ScanResult;
import com.example.mockscanner.sdk.ScannerException;
import com.example.mockscanner.sdk.ScannerState;

/**
 * SDK を包むアダプター。SDK の呼び方とコールバックの形は、このクラスだけが知っている。
 * 実物の SDK に差し替えるときに書き換えるのは主にこのクラス（と ScanResultMapper）。
 */
public final class ScannerSdkAdapter {

    private final MockScannerSdk sdk;
    private final ScannerEvents events;

    public ScannerSdkAdapter(MockScannerSdk sdk, ScannerEvents events) {
        this.sdk = sdk;
        this.events = events;
    }

    public String getVersion() {
        return sdk.getVersion();
    }

    public void initialize(String licenseKey) throws ScannerException {
        sdk.initialize(licenseKey);
    }

    public void start(long intervalMs, double errorRate) throws ScannerException {
        ScanConfig config;
        try {
            config = new ScanConfig(intervalMs, errorRate);
        } catch (IllegalArgumentException e) {
            throw new ScannerException("E_INVALID_ARGUMENT", e.getMessage());
        }
        sdk.startScan(
            config,
            new ScanListener() {
                @Override
                public void onScanned(ScanResult result) {
                    events.onResult(ScanResultMapper.toDto(result));
                }

                @Override
                public void onError(ScanError error) {
                    events.onError(error.getCode(), error.getMessage());
                }

                @Override
                public void onStateChanged(ScannerState state) {
                    events.onStateChange(ScanResultMapper.toStateName(state));
                }
            }
        );
    }

    /** 読み取っていなければ何もしない（onPause から毎回呼ばれるため）。 */
    public void stop() {
        sdk.stopScan();
    }

    public boolean isScanning() {
        return sdk.isScanning();
    }
}
