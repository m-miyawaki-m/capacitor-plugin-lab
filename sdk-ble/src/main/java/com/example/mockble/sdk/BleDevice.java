package com.example.mockble.sdk;

/** 見つかった BLE カメラ。 */
public final class BleDevice {

    private final String address;
    private final String name;
    private final int rssi;

    public BleDevice(String address, String name, int rssi) {
        this.address = address;
        this.name = name;
        this.rssi = rssi;
    }

    /** 例: "AA:BB:CC:00:00:01" */
    public String getAddress() {
        return address;
    }

    public String getName() {
        return name;
    }

    /** 電波の強さ（dBm。0 に近いほど強い） */
    public int getRssi() {
        return rssi;
    }

    @Override
    public String toString() {
        return "BleDevice{" + address + ", " + name + ", " + rssi + "dBm}";
    }
}
