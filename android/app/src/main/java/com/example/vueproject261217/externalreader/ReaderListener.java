package com.example.vueproject261217.externalreader;

/**
 * アダプターからプラグインへの知らせ（ネイティブの中だけで使う。JS には出ない）。
 *
 * <p>実装しているのは {@link ExternalReaderPlugin} だけで、届いたものを {@code notifyListeners()} で JS に送る。
 * メソッド名から {@code on} を取って先頭を小文字にしたものが、JS のイベント名になる
 * （{@code onReadResult} → {@code readResult}）。
 *
 * <p>SDK 内部のスレッドから呼ばれてよい（{@code notifyListeners()} はどのスレッドからでも呼べる）。
 */
public interface ReaderListener {

    /**
     * 読み取れた。
     *
     * @param result 結果（JS のイベント {@code readResult}）
     */
    void onReadResult(ReadResult result);

    /**
     * 一時的に読み取れなかった。読み取りは続く。
     *
     * @param error エラー（JS のイベント {@code readError}）
     */
    void onReadError(ReadError error);

    /**
     * 読み取りの状態が変わった。
     *
     * @param change 変化（JS のイベント {@code readStateChange}）
     */
    void onReadStateChange(ReadStateChange change);

    /**
     * 付属機器の接続が変わった（付属機器用のアダプターだけが呼ぶ）。
     *
     * @param change 変化（JS のイベント {@code connectionChange}）
     */
    void onConnectionChange(ConnectionChange change);
}
