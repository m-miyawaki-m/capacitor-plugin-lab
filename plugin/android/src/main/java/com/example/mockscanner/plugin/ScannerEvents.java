package com.example.mockscanner.plugin;

/**
 * アダプターからプラグイン本体へイベントを知らせる口（コールバックのインターフェース）。
 *
 * <h2>なぜこの口を挟むのか</h2>
 * アダプターが直接 {@code notifyListeners()}（Capacitor の機能）を呼ぶと、アダプターが Capacitor に依存してしまい、
 * 端末なしの JUnit で試せなくなる。この口を挟むと、
 * <ul>
 *   <li>本番: プラグイン本体（MockScannerPlugin.load() の中の無名クラス）が実装し、JSObject に詰めて JS に送る</li>
 *   <li>テスト: RecordingEvents（テスト用の偽物）が実装し、届いたものを記録する</li>
 * </ul>
 * と差し替えられる。
 *
 * <h2>約束</h2>
 * <ul>
 *   <li>どのスレッドから呼んでもよい（SDK 内部のスレッドから呼ばれる）。</li>
 *   <li>値はすでに「JS に出す形」（小文字の名前、共通のエラーコード）に変換済みであること。変換はマッパーの仕事。</li>
 *   <li>外部カメラ用のイベント（探す・接続）は、端末カメラのアダプターからは呼ばない。</li>
 * </ul>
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
