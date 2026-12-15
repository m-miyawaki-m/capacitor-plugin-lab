package com.example.mockscanner.plugin;

import com.example.mockble.sdk.BleCameraException;
import com.example.mockble.sdk.BleDevice;
import com.example.mockble.sdk.DecodedData;
import com.example.mockble.sdk.DisconnectReason;
import com.example.mockble.sdk.DiscoveryListener;
import com.example.mockble.sdk.LinkListener;
import com.example.mockble.sdk.LinkState;
import com.example.mockble.sdk.MockBleCameraSdk;
import com.example.mockble.sdk.TriggerListener;
import com.example.mockble.sdk.TriggerSettings;

/**
 * adapter2: 外部接続（BLE）カメラの SDK を包むアダプター。
 * 読み取りの部分は ScannerSourceAdapter の共通の形に合わせ、探す・接続・切断はこのクラスだけのメソッドにする。
 * 将来 Wi‑Fi のカメラが増えたら、同じ形のアダプター（例: WifiScannerAdapter）を足す。
 */
public final class BleScannerAdapter implements ScannerSourceAdapter {

    private final MockBleCameraSdk sdk;
    private final ScannerEvents events;

    public BleScannerAdapter(MockBleCameraSdk sdk, ScannerEvents events) {
        this.sdk = sdk;
        this.events = events;
    }

    @Override
    public String source() {
        return ScannerSource.EXTERNAL;
    }

    @Override
    public String getVersion() {
        return sdk.getVersion();
    }

    @Override
    public void initialize(String licenseKey) throws SourceAdapterException {
        try {
            sdk.initialize(licenseKey);
        } catch (BleCameraException e) {
            throw toException(e);
        }
    }

    // ---- 探す・接続（外部カメラだけ） ------------------------------------------

    public void startDiscovery() throws SourceAdapterException {
        try {
            sdk.startDiscovery(
                new DiscoveryListener() {
                    @Override
                    public void onDeviceFound(BleDevice device) {
                        events.onDeviceFound(BleResultMapper.toDto(device));
                    }

                    @Override
                    public void onDiscoveryFinished() {
                        events.onDiscoveryFinished();
                    }
                }
            );
        } catch (BleCameraException e) {
            throw toException(e);
        }
    }

    public void stopDiscovery() {
        sdk.stopDiscovery();
    }

    /** 接続を始める。つながったかどうかは onConnectionStateChange で届く。 */
    public void connect(String deviceId) throws SourceAdapterException {
        if (deviceId == null || deviceId.isBlank()) {
            throw new SourceAdapterException("E_INVALID_ARGUMENT", "deviceId を指定してください");
        }
        try {
            sdk.connect(
                deviceId,
                new LinkListener() {
                    @Override
                    public void onLinkStateChanged(String address, LinkState state) {
                        // 切断は onDisconnected で理由と一緒に送る
                        if (state != LinkState.DISCONNECTED) {
                            events.onConnectionStateChange(BleResultMapper.toConnectionStateName(state), address, null);
                        }
                    }

                    @Override
                    public void onDisconnected(String address, DisconnectReason reason) {
                        events.onConnectionStateChange("disconnected", address, BleResultMapper.toReasonName(reason));
                    }
                }
            );
        } catch (BleCameraException e) {
            throw toException(e);
        }
    }

    /** つながっていなければ何もしない。 */
    public void disconnect() {
        sdk.disconnect();
    }

    public boolean isConnected() {
        return sdk.getLinkState() == LinkState.CONNECTED;
    }

    /** つながっている（またはつなぎに行っている）カメラ。なければ null */
    public String getConnectedDeviceId() {
        return sdk.getLinkedAddress();
    }

    public String getConnectionState() {
        return BleResultMapper.toConnectionStateName(sdk.getLinkState());
    }

    // ---- 読み取り（共通の形） ---------------------------------------------------

    @Override
    public void start(ScanRequest request) throws SourceAdapterException {
        TriggerSettings settings;
        try {
            settings = new TriggerSettings(request.getIntervalMs(), request.getErrorRate(), request.getLinkLossRate());
        } catch (IllegalArgumentException e) {
            throw new SourceAdapterException("E_INVALID_ARGUMENT", e.getMessage());
        }
        try {
            sdk.startTrigger(
                settings,
                new TriggerListener() {
                    @Override
                    public void onDecoded(DecodedData data) {
                        events.onResult(BleResultMapper.toDto(data));
                    }

                    @Override
                    public void onDecodeFailed(String reason) {
                        events.onError(ScannerSource.EXTERNAL, BleResultMapper.toErrorCode(reason), "一時的に読み取れませんでした");
                    }

                    @Override
                    public void onTriggerActive(boolean active) {
                        events.onStateChange(ScannerSource.EXTERNAL, active ? "scanning" : "stopped");
                    }
                }
            );
        } catch (BleCameraException e) {
            throw toException(e);
        }
    }

    @Override
    public void stop() {
        sdk.stopTrigger();
    }

    @Override
    public boolean isScanning() {
        return sdk.isTriggerActive();
    }

    /** 読み取りと探すのは止めるが、BLE の接続は保つ（つなぎ直しは時間がかかるため）。 */
    @Override
    public void pause() {
        sdk.stopTrigger();
        sdk.stopDiscovery();
    }

    @Override
    public void close() {
        sdk.stopDiscovery();
        sdk.disconnect();
    }

    private static SourceAdapterException toException(BleCameraException e) {
        return new SourceAdapterException(BleResultMapper.toErrorCode(e.getReason()), e.getMessage());
    }
}
