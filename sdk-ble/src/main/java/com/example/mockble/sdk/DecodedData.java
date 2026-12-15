package com.example.mockble.sdk;

/** 外部カメラが読み取った 1 回分のデータ。 */
public final class DecodedData {

    private final String text;
    private final Symbology symbology;
    private final String deviceAddress;
    private final long epochMillis;

    public DecodedData(String text, Symbology symbology, String deviceAddress, long epochMillis) {
        this.text = text;
        this.symbology = symbology;
        this.deviceAddress = deviceAddress;
        this.epochMillis = epochMillis;
    }

    public String getText() {
        return text;
    }

    public Symbology getSymbology() {
        return symbology;
    }

    public String getDeviceAddress() {
        return deviceAddress;
    }

    public long getEpochMillis() {
        return epochMillis;
    }

    @Override
    public String toString() {
        return "DecodedData{" + symbology + ", " + text + "}";
    }
}
