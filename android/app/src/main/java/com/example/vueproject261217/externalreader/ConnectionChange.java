package com.example.vueproject261217.externalreader;

import com.getcapacitor.JSObject;

/**
 * 付属機器の接続の変化（JS の {@code ConnectionChange}。イベント {@code connectionChange} の中身）。
 *
 * <p>{@code connect()} の Promise はつながったときに解決するので、このイベントの主な役目は
 * 「途中で切れた（{@link #REASON_LINK_LOST}）」を画面に知らせること。
 */
public final class ConnectionChange {

    /** つながった。 */
    public static final String CONNECTED = "connected";
    /** 切れた。 */
    public static final String DISCONNECTED = "disconnected";

    /** 切れた理由: {@code disconnect()} を呼んだ（またはアプリの終了）。 */
    public static final String REASON_REQUESTED = "requested";
    /** 切れた理由: 電波が届かない・機器の電源が切れた。 */
    public static final String REASON_LINK_LOST = "linkLost";

    private final String state;
    private final String deviceId;
    private final String reason;

    /**
     * @param state    {@link #CONNECTED} / {@link #DISCONNECTED}
     * @param deviceId 対象の機器の ID
     * @param reason   切れたときだけ {@code REASON_*}。つながったときは {@code null}
     */
    public ConnectionChange(String state, String deviceId, String reason) {
        this.state = state;
        this.deviceId = deviceId;
        this.reason = reason;
    }

    /** @return {@link #CONNECTED} / {@link #DISCONNECTED} */
    public String getState() {
        return state;
    }

    /** @return 対象の機器の ID */
    public String getDeviceId() {
        return deviceId;
    }

    /** @return 切れた理由。つながったときは {@code null} */
    public String getReason() {
        return reason;
    }

    /** @return JS の {@code ConnectionChange} と同じキーを持つオブジェクト（{@code reason} が無ければキーごと省く） */
    public JSObject toJSObject() {
        JSObject o = new JSObject();
        o.put("state", state);
        o.put("deviceId", deviceId);
        if (reason != null) {
            o.put("reason", reason);
        }
        return o;
    }
}
