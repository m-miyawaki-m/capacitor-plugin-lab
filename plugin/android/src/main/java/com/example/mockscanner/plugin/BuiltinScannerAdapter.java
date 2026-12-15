package com.example.mockscanner.plugin;

import com.example.mockscanner.sdk.MockScannerSdk;
import com.example.mockscanner.sdk.ScanConfig;
import com.example.mockscanner.sdk.ScanError;
import com.example.mockscanner.sdk.ScanListener;
import com.example.mockscanner.sdk.ScanResult;
import com.example.mockscanner.sdk.ScannerException;
import com.example.mockscanner.sdk.ScannerState;

/**
 * adapter1: 端末カメラの SDK を包むアダプター。
 *
 * <h2>役割</h2>
 * 端末カメラの SDK の「呼び方」と「コールバックの受け方」を知っている唯一のクラス。
 * SDK の形を {@link ScannerSourceAdapter}（共通の形）に合わせて見せる。
 *
 * <pre>
 *   ScannerSession ──(共通の形)──▶ BuiltinScannerAdapter ──(SDK の形)──▶ MockScannerSdk
 *                                        │
 *                                        └─ 結果・状態は ScanResultMapper で変換して ScannerEvents へ
 * </pre>
 *
 * <h2>SDK とプラグインの言葉の対応（ここで翻訳している）</h2>
 * <table>
 *   <caption>端末カメラの SDK → プラグイン</caption>
 *   <tr><th>SDK</th><th>プラグイン（JS に出す形）</th></tr>
 *   <tr><td>{@code ScannerException(code)}</td><td>{@link SourceAdapterException}（code はそのまま）</td></tr>
 *   <tr><td>{@code ScanConfig} の IllegalArgumentException</td><td>{@code E_INVALID_ARGUMENT}</td></tr>
 *   <tr><td>{@code ScanListener.onScanned(ScanResult)}</td><td>{@code events.onResult(ScanResultDto)}</td></tr>
 *   <tr><td>{@code ScanListener.onError(ScanError)}</td><td>{@code events.onError("builtin", code, message)}</td></tr>
 *   <tr><td>{@code ScanListener.onStateChanged(SCANNING / STOPPED)}</td><td>{@code events.onStateChange("builtin", "scanning" / "stopped")}</td></tr>
 * </table>
 *
 * <h2>実物の SDK に差し替えるとき</h2>
 * <ul>
 *   <li>書き換えるのは、このクラスと {@link ScanResultMapper} だけ（と build.gradle の依存）。</li>
 *   <li>実物の SDK が Context や Activity を必要とする場合は、コンストラクタで受け取る
 *       （プラグイン本体の load() で {@code getContext()} を渡す）。このクラス自身は Capacitor を import しない。</li>
 *   <li>実物の SDK がコールバックを UI スレッドで呼ぶ場合も、ScannerEvents はどのスレッドからでも呼べるので、そのまま渡してよい。</li>
 *   <li>実物の SDK に「読み取り中か」を返す API がない場合は、このクラスで状態を持つ（その場合も scanning / stopped の通知は
 *       SDK のコールバックを起点にする）。</li>
 * </ul>
 */
public final class BuiltinScannerAdapter implements ScannerSourceAdapter {

    /** 包んでいる SDK。外から差し込む（テストでは乱数の種を固定した SDK を渡せる）。 */
    private final MockScannerSdk sdk;
    /** 結果・エラー・状態を知らせる先（本番はプラグイン本体、テストでは記録用の偽物）。 */
    private final ScannerEvents events;

    public BuiltinScannerAdapter(MockScannerSdk sdk, ScannerEvents events) {
        this.sdk = sdk;
        this.events = events;
    }

    @Override
    public String source() {
        return ScannerSource.BUILTIN;
    }

    @Override
    public String getVersion() {
        return sdk.getVersion();
    }

    /**
     * SDK を初期化する。端末カメラの SDK のキーは {@code MOCK-} で始まる。
     * SDK の例外（ScannerException）は、コードを変えずに SourceAdapterException に包み直す。
     */
    @Override
    public void initialize(String licenseKey) throws SourceAdapterException {
        try {
            sdk.initialize(licenseKey);
        } catch (ScannerException e) {
            throw new SourceAdapterException(e.getCode(), e.getMessage());
        }
    }

    /**
     * 読み取りを始める。
     *
     * <ol>
     *   <li>プラグインのオプション（{@link ScanRequest}）を SDK の設定（{@code ScanConfig}）に変える。
     *       範囲外の値は SDK が IllegalArgumentException を投げるので、E_INVALID_ARGUMENT に直す。
     *       linkLossRate は外部カメラ専用なので、ここでは使わない。</li>
     *   <li>SDK にリスナーを渡して開始する。リスナーは SDK 内部のスレッドから呼ばれ、届いたものを
     *       マッパーで変換して events に流す。</li>
     * </ol>
     */
    @Override
    public void start(ScanRequest request) throws SourceAdapterException {
        // ① オプションの変換と検証
        ScanConfig config;
        try {
            config = new ScanConfig(request.getIntervalMs(), request.getErrorRate());
        } catch (IllegalArgumentException e) {
            throw new SourceAdapterException("E_INVALID_ARGUMENT", e.getMessage());
        }
        // ② 開始。SDK のコールバックを、プラグイン共通のイベントに翻訳するリスナーを渡す
        try {
            sdk.startScan(
                config,
                new ScanListener() {
                    /** 1 件読めた → 共通の形（ScanResultDto）にして知らせる */
                    @Override
                    public void onScanned(ScanResult result) {
                        events.onResult(ScanResultMapper.toDto(result));
                    }

                    /** 一時的に読めなかった（E_SENSOR_TIMEOUT など）。読み取りは続く */
                    @Override
                    public void onError(ScanError error) {
                        events.onError(ScannerSource.BUILTIN, error.getCode(), error.getMessage());
                    }

                    /** 状態の変化。SDK の enum を JS 用の小文字の名前に直す */
                    @Override
                    public void onStateChanged(ScannerState state) {
                        events.onStateChange(ScannerSource.BUILTIN, ScanResultMapper.toStateName(state));
                    }
                }
            );
        } catch (ScannerException e) {
            // E_NOT_INITIALIZED / E_ALREADY_SCANNING
            throw new SourceAdapterException(e.getCode(), e.getMessage());
        }
    }

    /** 読み取っていなければ何もしない（onPause やセッションの切り替えから無条件に呼ばれるため）。 */
    @Override
    public void stop() {
        sdk.stopScan();
    }

    @Override
    public boolean isScanning() {
        return sdk.isScanning();
    }

    /** 端末カメラは、裏に回ったら止めるだけ（カメラを他のアプリに譲る）。 */
    @Override
    public void pause() {
        stop();
    }

    /** 端末カメラには切断がないので、止めるだけ。 */
    @Override
    public void close() {
        stop();
    }
}
