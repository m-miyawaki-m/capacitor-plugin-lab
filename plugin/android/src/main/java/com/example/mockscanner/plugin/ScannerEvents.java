package com.example.mockscanner.plugin;

/**
 * アダプターからプラグイン本体へイベントを知らせる口。
 * これがあるので、アダプターは Capacitor（notifyListeners）を知らずに済む。
 * 外部カメラ用のイベント（探す・接続）は、端末カメラのアダプターは呼ばない。
 */
public interface ScannerEvents {
    void onResult(ScanResultDto result);

    void onError(String source, String code, String message);

    /** state: scanning / stopped */
    void onStateChange(String source, String state);

    void onDeviceFound(DeviceDto device);

    void onDiscoveryFinished();

    /**
     * @param state    disconnected / connecting / connected
     * @param deviceId 対象のカメラ
     * @param reason   切断のときだけ: requested / linkLost。それ以外は null
     */
    void onConnectionStateChange(String state, String deviceId, String reason);
}
