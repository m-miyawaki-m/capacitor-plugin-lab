package com.example.mockscanner.plugin;

/** JS に出すカメラの種類の名前。 */
public final class ScannerSource {

    /** 端末のカメラ（adapter1） */
    public static final String BUILTIN = "builtin";
    /** 外部接続のカメラ（BLE。adapter2） */
    public static final String EXTERNAL = "external";

    private ScannerSource() {}
}
