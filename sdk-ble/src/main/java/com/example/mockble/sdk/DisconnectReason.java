package com.example.mockble.sdk;

/** 切断の理由。 */
public enum DisconnectReason {
    /** disconnect() を呼んだ */
    REQUESTED,
    /** 電波が届かなくなった・電源が切れた */
    LINK_LOST
}
