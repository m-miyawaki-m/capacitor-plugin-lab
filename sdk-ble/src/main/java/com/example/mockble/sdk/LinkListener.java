package com.example.mockble.sdk;

/** 接続状態の変化。SDK 内部のスレッドから呼ばれる。 */
public interface LinkListener {
    void onLinkStateChanged(String deviceAddress, LinkState state);

    /** 切断されたとき（onLinkStateChanged(DISCONNECTED) の直後に呼ばれる）。 */
    void onDisconnected(String deviceAddress, DisconnectReason reason);
}
