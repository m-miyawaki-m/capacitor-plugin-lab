package com.example.vueproject261217.externalreader;

import com.getcapacitor.JSObject;

/**
 * 読み取りの状態の変化（JS の {@code ReadStateChange}。イベント {@code readStateChange} の中身）。
 *
 * <p>2 つの SDK を同時には使わないので、切り替えたときは必ず
 * 「前の SDK の {@code stopped} → 次の SDK の {@code reading}」の順で届く。
 */
public final class ReadStateChange {

    /** 読み取り中（結果が届く）。 */
    public static final String READING = "reading";
    /** 止まった（{@code stopRead()}、別の SDK で開始、アプリが裏に回った、付属機器が切れた）。 */
    public static final String STOPPED = "stopped";

    private final String source;
    private final String state;

    /**
     * @param source 状態が変わった SDK（{@link ReaderSource}）
     * @param state  {@link #READING} / {@link #STOPPED}
     */
    public ReadStateChange(String source, String state) {
        this.source = source;
        this.state = state;
    }

    /** @return 状態が変わった SDK */
    public String getSource() {
        return source;
    }

    /** @return {@link #READING} / {@link #STOPPED} */
    public String getState() {
        return state;
    }

    /** @return JS の {@code ReadStateChange} と同じキーを持つオブジェクト */
    public JSObject toJSObject() {
        JSObject o = new JSObject();
        o.put("source", source);
        o.put("state", state);
        return o;
    }
}
