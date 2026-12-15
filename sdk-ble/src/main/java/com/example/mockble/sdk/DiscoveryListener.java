package com.example.mockble.sdk;

/** 周りの BLE カメラを探しているあいだに呼ばれる。SDK 内部のスレッドから呼ばれる。 */
public interface DiscoveryListener {
    void onDeviceFound(BleDevice device);

    /** 探し終わった（時間切れ、または stopDiscovery）。 */
    void onDiscoveryFinished();
}
