package com.example.mockscanner.plugin;

/** JS に渡す、見つかった外部カメラ。SDK の型（BleDevice）を JS へ漏らさないための型。 */
public final class DeviceDto {

    private final String deviceId;
    private final String name;
    private final int rssi;

    public DeviceDto(String deviceId, String name, int rssi) {
        this.deviceId = deviceId;
        this.name = name;
        this.rssi = rssi;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public String getName() {
        return name;
    }

    public int getRssi() {
        return rssi;
    }
}
