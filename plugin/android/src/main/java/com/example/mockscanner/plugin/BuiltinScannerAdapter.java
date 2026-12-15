package com.example.mockscanner.plugin;

import com.example.mockscanner.sdk.MockScannerSdk;
import com.example.mockscanner.sdk.ScanConfig;
import com.example.mockscanner.sdk.ScanError;
import com.example.mockscanner.sdk.ScanListener;
import com.example.mockscanner.sdk.ScanResult;
import com.example.mockscanner.sdk.ScannerException;
import com.example.mockscanner.sdk.ScannerState;

/**
 * adapter1: 端末カメラの SDK を包むアダプター。SDK の呼び方とコールバックの形は、このクラスだけが知っている。
 * 実物の SDK に差し替えるときに書き換えるのは主にこのクラス（と ScanResultMapper）。
 */
public final class BuiltinScannerAdapter implements ScannerSourceAdapter {

    private final MockScannerSdk sdk;
    private final ScannerEvents events;

    public BuiltinScannerAdapter(MockScannerSdk sdk, ScannerEvents events) {
        this.sdk = sdk;
        this.events = events;
    }

    @Override
    public String source() {
        return ScannerSource.BUILTIN;
    }

    @Override
    public String getVersion() {
        return sdk.getVersion();
    }

    @Override
    public void initialize(String licenseKey) throws SourceAdapterException {
        try {
            sdk.initialize(licenseKey);
        } catch (ScannerException e) {
            throw new SourceAdapterException(e.getCode(), e.getMessage());
        }
    }

    @Override
    public void start(ScanRequest request) throws SourceAdapterException {
        ScanConfig config;
        try {
            config = new ScanConfig(request.getIntervalMs(), request.getErrorRate());
        } catch (IllegalArgumentException e) {
            throw new SourceAdapterException("E_INVALID_ARGUMENT", e.getMessage());
        }
        try {
            sdk.startScan(
                config,
                new ScanListener() {
                    @Override
                    public void onScanned(ScanResult result) {
                        events.onResult(ScanResultMapper.toDto(result));
                    }

                    @Override
                    public void onError(ScanError error) {
                        events.onError(ScannerSource.BUILTIN, error.getCode(), error.getMessage());
                    }

                    @Override
                    public void onStateChanged(ScannerState state) {
                        events.onStateChange(ScannerSource.BUILTIN, ScanResultMapper.toStateName(state));
                    }
                }
            );
        } catch (ScannerException e) {
            throw new SourceAdapterException(e.getCode(), e.getMessage());
        }
    }

    /** 読み取っていなければ何もしない（onPause から毎回呼ばれるため）。 */
    @Override
    public void stop() {
        sdk.stopScan();
    }

    @Override
    public boolean isScanning() {
        return sdk.isScanning();
    }

    @Override
    public void pause() {
        stop();
    }

    @Override
    public void close() {
        stop();
    }
}
