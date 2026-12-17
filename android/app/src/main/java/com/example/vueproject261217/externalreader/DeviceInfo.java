package com.example.vueproject261217.externalreader;

import com.getcapacitor.JSObject;

/**
 * 見つかった付属機器（JS の {@code DeviceInfo}。{@code findDevices()} の戻り値の要素）。
 */
public final class DeviceInfo {

    private final String deviceId;
    private final String name;
    private final int rssi;

    /**
     * @param deviceId {@code connect()} に渡す ID（BLE のアドレスなど）
     * @param name     機器の名前
     * @param rssi     電波の強さ（dBm。0 に近いほど強い）
     */
    public DeviceInfo(String deviceId, String name, int rssi) {
        this.deviceId = deviceId;
        this.name = name;
        this.rssi = rssi;
    }

    /** @return {@code connect()} に渡す ID */
    public String getDeviceId() {
        return deviceId;
    }

    /** @return 機器の名前 */
    public String getName() {
        return name;
    }

    /** @return 電波の強さ（dBm） */
    public int getRssi() {
        return rssi;
    }

    /** @return JS の {@code DeviceInfo} と同じキーを持つオブジェクト */
    public JSObject toJSObject() {
        JSObject o = new JSObject();
        o.put("deviceId", deviceId);
        o.put("name", name);
        o.put("rssi", rssi);
        return o;
    }
}
