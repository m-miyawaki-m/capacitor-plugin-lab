package com.example.mockscanner.plugin;

/**
 * 1 つのカメラ SDK を包むアダプターの「共通の形」。
 *
 * <h2>なぜ共通の形を作るのか</h2>
 * 端末カメラの SDK と外部カメラの SDK は、同じメーカーでもクラス名・メソッド名・例外・コールバックの形がすべて違う。
 * その違いを各アダプターの中に閉じ込め、外（{@link ScannerSession} と {@link MockScannerPlugin}）からは
 * 「initialize して、start して、stop する」という同じ形に見えるようにする。
 * こうすると、セッションの排他の規則やライフサイクルの処理を、カメラの数に関係なく 1 回書くだけで済む。
 *
 * <h2>実装しているクラス</h2>
 * <ul>
 *   <li>{@link BuiltinScannerAdapter}（adapter1）: 端末カメラ</li>
 *   <li>{@link BleScannerAdapter}（adapter2）: 外部接続の BLE カメラ。探す・接続・切断は、この形とは別のメソッドで持つ</li>
 *   <li>将来: Wi‑Fi のカメラが増えたら、同じ形のアダプターを 1 つ足して {@link ScannerSession} に渡す</li>
 * </ul>
 *
 * <h2>実装するときの約束</h2>
 * <ul>
 *   <li>Capacitor（PluginCall、JSObject など）に依存しない。だから普通の JUnit でテストできる。</li>
 *   <li>SDK の例外は {@link SourceAdapterException} に直して投げる（SDK の型を外に漏らさない）。</li>
 *   <li>結果や状態の変化は {@link ScannerEvents} で知らせる。値の形（形式名・エラーコード）は両方のアダプターでそろえる。</li>
 *   <li>{@link #stop()}・{@link #pause()}・{@link #close()} は何度呼んでも安全にする（止まっていれば何もしない）。
 *       ライフサイクルから無条件に呼ばれるため。</li>
 *   <li>状態の変化（scanning / stopped）は、必ず SDK から届いたものを送る。アダプターが「たぶん止まった」と
 *       推測して送らない（推測と実際がずれると、画面の表示が実際の状態とずれる）。</li>
 * </ul>
 */
public interface ScannerSourceAdapter {
    /** このアダプターが受け持つカメラの名前。"builtin" / "external"（{@link ScannerSource}）。JS の source と同じ値。 */
    String source();

    /** SDK のバージョン。initialize の前でも返せること。 */
    String getVersion();

    /**
     * SDK を初期化する（ライセンスキーを渡す）。
     *
     * @throws SourceAdapterException E_LICENSE_INVALID など
     */
    void initialize(String licenseKey) throws SourceAdapterException;

    /**
     * 読み取りを始める。成功すると、SDK から scanning の状態が届き、その後は結果が届き続ける。
     *
     * @throws SourceAdapterException E_NOT_INITIALIZED / E_ALREADY_SCANNING / E_INVALID_ARGUMENT /
     *     （外部カメラのみ）E_NOT_CONNECTED
     */
    void start(ScanRequest request) throws SourceAdapterException;

    /** 読み取りを止める。読み取っていなければ何もしない。止まると stopped の状態が届く。 */
    void stop();

    /** 読み取り中か。{@link ScannerSession} が「どちらが動いているか」を判断するのに使う。 */
    boolean isScanning();

    /**
     * アプリが裏に回ったとき（onPause）。読み取りは止める。
     * 外部カメラは接続を保つ（つなぎ直しが遅いため）。端末カメラは stop と同じでよい。
     */
    void pause();

    /** 後片付け（onDestroy）。読み取りを止め、外部カメラなら切断する。 */
    void close();
}
