package com.example.vueproject261217.externalreader;

import com.getcapacitor.JSObject;

/**
 * 2 つの SDK のバージョン（JS の {@code SdkInfo}。{@code getSdkInfo()} の戻り値）。
 *
 * <p>空実装でビルドしたときは、バージョンが {@code -stub} で終わる（.aar が入っていないことが画面で分かる）。
 */
public final class SdkInfo {

    private final String camera;
    private final String device;

    /**
     * @param camera カメラ用 SDK のバージョン
     * @param device 付属機器用 SDK のバージョン
     */
    public SdkInfo(String camera, String device) {
        this.camera = camera;
        this.device = device;
    }

    /** @return カメラ用 SDK のバージョン */
    public String getCamera() {
        return camera;
    }

    /** @return 付属機器用 SDK のバージョン */
    public String getDevice() {
        return device;
    }

    /** @return JS の {@code SdkInfo} と同じキーを持つオブジェクト */
    public JSObject toJSObject() {
        JSObject o = new JSObject();
        o.put("camera", camera);
        o.put("device", device);
        return o;
    }
}
