package com.example.vueproject261217.device;

import android.content.Context;
import com.example.vueproject261217.externalreader.ConnectionChange;
import com.example.vueproject261217.externalreader.DeviceInfo;
import com.example.vueproject261217.externalreader.ReadStateChange;
import com.example.vueproject261217.externalreader.ReaderAdapter;
import com.example.vueproject261217.externalreader.ReaderCallback;
import com.example.vueproject261217.externalreader.ReaderException;
import com.example.vueproject261217.externalreader.ReaderListener;
import com.example.vueproject261217.externalreader.ReaderSource;
import com.vendor.devicesdk.DeviceSdk;
import java.util.ArrayList;
import java.util.List;

/**
 * 付属機器用 SDK を包むアダプター。
 *
 * <pre>
 *   ExternalReaderPlugin ──(ReaderAdapter の形 ＋ 探す・つなぐ・切る)──▶ DeviceSdkAdapter ──(SDK の形)──▶ DeviceSdk
 *                                                                            │
 *                                                                            └ 値は DeviceSdkMapper で直して ReaderListener へ
 * </pre>
 *
 * <h2>カメラとの違い</h2>
 * 読み取りの前に「探す（{@link #findDevices}）→ つなぐ（{@link #connect}）」が要る。
 * この 2 つは {@link ReaderAdapter} の形には入れず、このクラスだけのメソッドとして持つ
 * （カメラには意味のないメソッドを共通の形に入れないため）。
 *
 * <h2>SDK とプラグインの言葉の対応</h2>
 * <table>
 *   <caption>付属機器用 SDK → プラグイン</caption>
 *   <tr><th>SDK</th><th>プラグイン</th></tr>
 *   <tr><td>{@code discover(callback)} → {@code onFound} … {@code onFinished}</td><td>{@link #findDevices}（終わったら一覧を 1 回で返す）</td></tr>
 *   <tr><td>{@code connect(address, callback)} → {@code onConnected}</td><td>{@link #connect}（つながったら成功を返す）</td></tr>
 *   <tr><td>{@code ConnectionCallback.onDisconnected(address, reason)}</td><td>{@code listener.onConnectionChange(disconnected)}</td></tr>
 *   <tr><td>{@code startTrigger(callback)} / {@code stopTrigger()}</td><td>{@link #startRead()} / {@link #stopRead()}</td></tr>
 *   <tr><td>{@code DataCallback.onData(Payload)}</td><td>{@code listener.onReadResult(ReadResult)}</td></tr>
 *   <tr><td>{@code DeviceSdkException(errorCode)}</td><td>{@link ReaderException}（{@link DeviceSdkMapper#toReaderException}）</td></tr>
 * </table>
 *
 * <h2>電波が切れたとき</h2>
 * SDK から {@code onDisconnected(REASON_LINK_LOST)} が届いたら、読み取り中なら {@code stopped} を知らせてから、
 * {@code connectionChange}（{@code disconnected}、{@code linkLost}）を知らせる。つなぎ直しは画面が決める（自動ではしない）。
 *
 * <h2>スレッド</h2>
 * 公開メソッドと SDK からの接続の知らせは synchronized。結果の値は SDK 内部のスレッドからそのまま listener に渡す。
 */
public final class DeviceSdkAdapter implements ReaderAdapter {

    private final DeviceSdk sdk;
    private final ReaderListener listener;

    /** つながっている機器の ID。つながっていなければ {@code null}。 */
    private String connectedDeviceId;
    /** つなぎに行っている途中の {@link #connect} の返し先。途中でなければ {@code null}。 */
    private ReaderCallback<Void> pendingConnect;
    /** 読み取り中か。 */
    private boolean reading;

    /**
     * 本番用。SDK をここで作る。
     *
     * @param context  アプリの Context（SDK に渡す）
     * @param listener 結果・状態を知らせる先（{@code ExternalReaderPlugin}）
     */
    public DeviceSdkAdapter(Context context, ReaderListener listener) {
        this(new DeviceSdk(context), listener);
    }

    /**
     * SDK を外から渡す（テストで偽物の SDK を使うため）。
     *
     * @param sdk      包む SDK
     * @param listener 結果・状態を知らせる先
     */
    DeviceSdkAdapter(DeviceSdk sdk, ReaderListener listener) {
        this.sdk = sdk;
        this.listener = listener;
    }

    @Override
    public String source() {
        return ReaderSource.DEVICE;
    }

    @Override
    public String sdkVersion() {
        return sdk.getVersion();
    }

    @Override
    public synchronized void initialize(String licenseKey) throws ReaderException {
        try {
            sdk.init(licenseKey);
        } catch (DeviceSdk.DeviceSdkException e) {
            throw DeviceSdkMapper.toReaderException(e);
        }
    }

    // ---- 付属機器だけの操作 ------------------------------------------------

    /**
     * 周りの機器を探し、探し終わったら見つかった機器をまとめて返す。
     *
     * @param callback 見つかった機器の一覧を受け取る先（0 台なら空の一覧）
     * @throws ReaderException {@link ReaderException#NOT_INITIALIZED} など、すぐに分かる失敗
     */
    public synchronized void findDevices(ReaderCallback<List<DeviceInfo>> callback) throws ReaderException {
        List<DeviceInfo> found = new ArrayList<>();
        try {
            sdk.discover(
                new DeviceSdk.DiscoveryCallback() {
                    @Override
                    public void onFound(DeviceSdk.Peripheral peripheral) {
                        synchronized (found) {
                            found.add(DeviceSdkMapper.toDeviceInfo(peripheral));
                        }
                    }

                    @Override
                    public void onFinished() {
                        synchronized (found) {
                            callback.onSuccess(new ArrayList<>(found));
                        }
                    }
                }
            );
        } catch (DeviceSdk.DeviceSdkException e) {
            throw DeviceSdkMapper.toReaderException(e);
        }
    }

    /**
     * 機器につなぐ。つながったら {@code callback.onSuccess} と {@code connectionChange}（{@code connected}）、
     * つながらなかったら {@code callback.onFailure}（{@link ReaderException#DEVICE_NOT_FOUND}）。
     *
     * @param deviceId {@link #findDevices} で見つかった機器の ID
     * @param callback つながったかどうかを受け取る先
     * @throws ReaderException {@link ReaderException#INVALID_ARGUMENT} / {@link ReaderException#ALREADY_CONNECTED} /
     *     {@link ReaderException#NOT_INITIALIZED} / {@link ReaderException#DEVICE_NOT_FOUND}
     */
    public synchronized void connect(String deviceId, ReaderCallback<Void> callback) throws ReaderException {
        if (deviceId == null || deviceId.isEmpty()) {
            throw new ReaderException(ReaderException.INVALID_ARGUMENT, "deviceId を指定してください");
        }
        if (connectedDeviceId != null || pendingConnect != null) {
            throw new ReaderException(ReaderException.ALREADY_CONNECTED, "付属機器にはすでにつながっています");
        }
        pendingConnect = callback;
        try {
            sdk.connect(
                deviceId,
                new DeviceSdk.ConnectionCallback() {
                    @Override
                    public void onConnected(String address) {
                        handleConnected(address);
                    }

                    @Override
                    public void onDisconnected(String address, int reason) {
                        handleDisconnected(address, reason);
                    }
                }
            );
        } catch (DeviceSdk.DeviceSdkException e) {
            pendingConnect = null;
            throw DeviceSdkMapper.toReaderException(e);
        }
    }

    /** 機器との接続を切る。読み取り中なら先に止める。つながっていなければ何もしない。 */
    public synchronized void disconnect() {
        stopRead();
        sdk.disconnect();
    }

    /** @return つながっている機器の ID。つながっていなければ {@code null} */
    public synchronized String getConnectedDeviceId() {
        return connectedDeviceId;
    }

    // ---- ReaderAdapter の形 ------------------------------------------------

    @Override
    public synchronized void startRead() throws ReaderException {
        if (connectedDeviceId == null) {
            throw new ReaderException(ReaderException.NOT_CONNECTED, "付属機器につながっていません");
        }
        if (reading) {
            throw new ReaderException(ReaderException.ALREADY_READING, "付属機器はすでに読み取り中です");
        }
        String deviceId = connectedDeviceId;
        try {
            sdk.startTrigger(
                new DeviceSdk.DataCallback() {
                    @Override
                    public void onData(DeviceSdk.Payload payload) {
                        listener.onReadResult(DeviceSdkMapper.toReadResult(payload, deviceId));
                    }

                    @Override
                    public void onDataError(int errorCode, String message) {
                        listener.onReadError(DeviceSdkMapper.toReadError(errorCode, message));
                    }
                }
            );
        } catch (DeviceSdk.DeviceSdkException e) {
            throw DeviceSdkMapper.toReaderException(e);
        }
        reading = true;
        listener.onReadStateChange(new ReadStateChange(ReaderSource.DEVICE, ReadStateChange.READING));
    }

    @Override
    public synchronized void stopRead() {
        if (!reading) {
            return;
        }
        sdk.stopTrigger();
        reading = false;
        listener.onReadStateChange(new ReadStateChange(ReaderSource.DEVICE, ReadStateChange.STOPPED));
    }

    @Override
    public synchronized boolean isReading() {
        return reading;
    }

    /** 読み取りを止め、切断する。 */
    @Override
    public void close() {
        disconnect();
    }

    // ---- SDK からの接続の知らせ ---------------------------------------------

    private synchronized void handleConnected(String address) {
        connectedDeviceId = address;
        ReaderCallback<Void> callback = pendingConnect;
        pendingConnect = null;
        listener.onConnectionChange(new ConnectionChange(ConnectionChange.CONNECTED, address, null));
        if (callback != null) {
            callback.onSuccess(null);
        }
    }

    private synchronized void handleDisconnected(String address, int reason) {
        // 電波が切れたときは SDK 側で読み取りも終わっている。画面に合わせて stopped を先に知らせる。
        if (reading) {
            reading = false;
            listener.onReadStateChange(new ReadStateChange(ReaderSource.DEVICE, ReadStateChange.STOPPED));
        }
        connectedDeviceId = null;
        ReaderCallback<Void> callback = pendingConnect;
        pendingConnect = null;
        listener.onConnectionChange(
            new ConnectionChange(ConnectionChange.DISCONNECTED, address, DeviceSdkMapper.toDisconnectReason(reason))
        );
        if (callback != null) {
            // つなぎに行っている途中で切れた ＝ つながらなかった
            callback.onFailure(new ReaderException(ReaderException.DEVICE_NOT_FOUND, "付属機器につながりませんでした: " + address));
        }
    }
}
