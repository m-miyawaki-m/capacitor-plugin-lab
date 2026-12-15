package com.example.mockble.sdk;

/** 読み取り中に呼ばれる。SDK 内部のスレッドから呼ばれる。 */
public interface TriggerListener {
    void onDecoded(DecodedData data);

    /** 一時的に読めなかった。読み取りは続く。 */
    void onDecodeFailed(String reason);

    /** 読み取りが始まった / 止まった（stopTrigger、切断、電波切れ）。 */
    void onTriggerActive(boolean active);
}
