package com.example.mockscanner.plugin;

/**
 * 1 つのカメラ SDK を包むアダプターの共通の形。
 * 端末カメラ（BuiltinScannerAdapter）と外部カメラ（BleScannerAdapter）がこれを実装する。
 * Capacitor には依存しない（通常の JUnit でテストできる）。
 */
public interface ScannerSourceAdapter {
    /** "builtin" / "external"（ScannerSource） */
    String source();

    String getVersion();

    void initialize(String licenseKey) throws SourceAdapterException;

    void start(ScanRequest request) throws SourceAdapterException;

    /** 読み取りを止める。読み取っていなければ何もしない。 */
    void stop();

    boolean isScanning();

    /** アプリが裏に回ったとき。読み取りは止める（外部カメラの接続は保つ）。 */
    void pause();

    /** 後片付け（読み取りを止め、外部カメラなら切断する）。 */
    void close();
}
