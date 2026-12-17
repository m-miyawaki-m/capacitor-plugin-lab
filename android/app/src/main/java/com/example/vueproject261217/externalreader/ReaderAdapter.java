package com.example.vueproject261217.externalreader;

/**
 * 1 つの SDK を包むアダプターの共通の形（ネイティブの中だけで使う）。
 *
 * <p>カメラ用 SDK と付属機器用 SDK は、クラス名・メソッド名・エラーの表し方がすべて違う。
 * その違いを各アダプターの中に閉じ込め、{@link ExternalReaderPlugin} からは
 * 「初期化して、読み取りを始めて、止める」という同じ形に見えるようにする。
 *
 * <h2>実装しているクラス</h2>
 * <ul>
 *   <li>{@link com.example.vueproject261217.camera.CameraSdkAdapter}: カメラ用 SDK</li>
 *   <li>{@link com.example.vueproject261217.device.DeviceSdkAdapter}: 付属機器用 SDK。
 *       探す・つなぐ・切るは、この形とは別のメソッドで持つ</li>
 * </ul>
 *
 * <h2>実装するときの約束</h2>
 * <ul>
 *   <li>SDK の例外・エラー番号は {@link ReaderException} に直して投げる（変換はマッパーに書く）。</li>
 *   <li>結果・状態の変化は {@link ReaderListener} で知らせる。</li>
 *   <li>{@link #stopRead()}・{@link #close()} は何度呼んでも安全にする（止まっていれば何もしない）。
 *       アプリが裏に回ったとき・終わるときに無条件で呼ばれるため。</li>
 * </ul>
 */
public interface ReaderAdapter {

    /** @return このアダプターが受け持つ SDK の名前（{@link ReaderSource} の定数） */
    String source();

    /** @return SDK のバージョン。{@link #initialize(String)} の前でも返せること */
    String sdkVersion();

    /**
     * SDK を初期化する（ライセンスキーを渡す）。
     *
     * @param licenseKey その SDK のライセンスキー
     * @throws ReaderException {@link ReaderException#LICENSE_INVALID} など
     */
    void initialize(String licenseKey) throws ReaderException;

    /**
     * 読み取りを始める。成功すると {@link ReadStateChange#READING} を知らせ、その後は結果を知らせ続ける。
     *
     * @throws ReaderException {@link ReaderException#NOT_INITIALIZED} / {@link ReaderException#ALREADY_READING} /
     *     （付属機器のみ）{@link ReaderException#NOT_CONNECTED}
     */
    void startRead() throws ReaderException;

    /** 読み取りを止め、{@link ReadStateChange#STOPPED} を知らせる。読み取っていなければ何もしない。 */
    void stopRead();

    /** @return 読み取り中なら {@code true} */
    boolean isReading();

    /** 後片付け（アプリの終了時）。読み取りを止め、付属機器なら切断する。 */
    void close();
}
