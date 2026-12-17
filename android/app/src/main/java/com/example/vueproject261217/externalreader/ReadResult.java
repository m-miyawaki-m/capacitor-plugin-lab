package com.example.vueproject261217.externalreader;

import com.getcapacitor.JSObject;

/**
 * 1 回分の読み取り結果（JS の {@code ReadResult}。イベント {@code readResult} の中身）。
 *
 * <p>2 つの SDK で同じ形にそろえる。SDK ごとの値の違い（形式の番号・時刻の形）は、
 * {@code CameraSdkMapper} / {@code DeviceSdkMapper} がこの形に直す。
 */
public final class ReadResult {

    /** 形式: QR コード。 */
    public static final String FORMAT_QR = "qr";
    /** 形式: JAN / EAN-13。 */
    public static final String FORMAT_EAN13 = "ean13";
    /** 形式: Code 128。 */
    public static final String FORMAT_CODE128 = "code128";
    /** 形式: データマトリックス。 */
    public static final String FORMAT_DATAMATRIX = "datamatrix";
    /** 形式: 上のどれでもない（SDK が新しい形式を返したときなど）。 */
    public static final String FORMAT_UNKNOWN = "unknown";

    private final String value;
    private final String format;
    private final String readAt;
    private final String source;
    private final String deviceId;

    /**
     * @param value    読み取った値
     * @param format   形式（このクラスの {@code FORMAT_*}）
     * @param readAt   読み取った時刻（ISO 8601、UTC。例 {@code 2026-12-17T00:00:00.123Z}）
     * @param source   読み取った SDK（{@link ReaderSource}）
     * @param deviceId 付属機器のときだけ、その機器の ID。カメラのときは {@code null}
     */
    public ReadResult(String value, String format, String readAt, String source, String deviceId) {
        this.value = value;
        this.format = format;
        this.readAt = readAt;
        this.source = source;
        this.deviceId = deviceId;
    }

    /** @return 読み取った値 */
    public String getValue() {
        return value;
    }

    /** @return 形式（{@code FORMAT_*}） */
    public String getFormat() {
        return format;
    }

    /** @return 読み取った時刻（ISO 8601、UTC） */
    public String getReadAt() {
        return readAt;
    }

    /** @return 読み取った SDK（{@link ReaderSource}） */
    public String getSource() {
        return source;
    }

    /** @return 付属機器の ID。カメラのときは {@code null} */
    public String getDeviceId() {
        return deviceId;
    }

    /**
     * JS に送る形にする。{@code deviceId} が {@code null} のときはキーごと省く
     * （JS で {@code deviceId?: string} として扱うため）。
     *
     * @return JS の {@code ReadResult} と同じキーを持つオブジェクト
     */
    public JSObject toJSObject() {
        JSObject o = new JSObject();
        o.put("value", value);
        o.put("format", format);
        o.put("readAt", readAt);
        o.put("source", source);
        if (deviceId != null) {
            o.put("deviceId", deviceId);
        }
        return o;
    }
}
