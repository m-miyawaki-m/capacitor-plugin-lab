package com.example.vueproject261217.externalreader;

/**
 * どちらの SDK で読み取るか（JS の {@code ReaderSource}: {@code 'camera' | 'device'}）。
 *
 * <p>JS から届いた文字列と、このクラスの定数をそのまま比べる。値を変えるときは ReaderSource.ts も同時に変える。
 */
public final class ReaderSource {

    /** カメラ用 SDK（{@link com.example.vueproject261217.camera.CameraSdkAdapter}）。 */
    public static final String CAMERA = "camera";

    /** 付属機器用 SDK（{@link com.example.vueproject261217.device.DeviceSdkAdapter}）。先に接続が要る。 */
    public static final String DEVICE = "device";

    private ReaderSource() {}
}
