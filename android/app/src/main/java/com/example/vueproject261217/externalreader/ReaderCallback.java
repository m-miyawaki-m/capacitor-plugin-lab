package com.example.vueproject261217.externalreader;

/**
 * 時間のかかる操作（付属機器を探す・つなぐ）の結果を 1 回だけ返す口（ネイティブの中だけで使う）。
 *
 * <p>プラグインは {@code PluginCall} を持ったまま待ち、ここに届いた時点で {@code call.resolve()} /
 * {@code call.reject()} する。どちらか一方が 1 回だけ呼ばれる。SDK 内部のスレッドから呼ばれてよい。
 *
 * @param <T> 成功したときの値の型
 */
public interface ReaderCallback<T> {

    /**
     * 成功した。
     *
     * @param value 結果
     */
    void onSuccess(T value);

    /**
     * 失敗した。
     *
     * @param error 失敗の理由
     */
    void onFailure(ReaderException error);
}
