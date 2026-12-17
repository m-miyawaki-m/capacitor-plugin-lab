package com.example.vueproject261217.externalreader;

import android.Manifest;
import com.example.vueproject261217.camera.CameraSdkAdapter;
import com.example.vueproject261217.device.DeviceSdkAdapter;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import java.util.List;

/**
 * ExternalReader プラグイン本体（Capacitor との境界）。JS の {@code ExternalReaderPlugin}（ExternalReaderPlugin.ts）と 1 対 1。
 *
 * <pre>
 *   JS: ExternalReader.startRead({ source: 'camera' })
 *   ════════ Capacitor Bridge ════════
 *   ★ ExternalReaderPlugin.startRead(call)
 *        ├ CameraSdkAdapter … カメラ用 SDK
 *        └ DeviceSdkAdapter … 付属機器用 SDK
 * </pre>
 *
 * <h2>このクラスの仕事</h2>
 * <ol>
 *   <li>JS からの呼び出しを受ける。{@code @PluginMethod} のメソッド名が、そのまま JS のメソッド名になる。</li>
 *   <li>イベントを JS に送る。アダプターから {@link ReaderListener} で届いたものを {@code notifyListeners()} で送る。</li>
 *   <li>2 つの SDK を同時に読み取らせない（{@link #startRead} で、もう一方を先に止める）。</li>
 *   <li>権限の最後の関門。画面側が確認し忘れても、ここで必ず止める。</li>
 *   <li>Android のライフサイクルに合わせる（裏に回ったら止める、終わるときに片付ける）。</li>
 * </ol>
 * SDK のクラスは import しない（SDK を知っているのは camera / device パッケージだけ）。
 *
 * <h2>JS との約束（変えるときは src/externalreader/ も同時に変える）</h2>
 * <ul>
 *   <li>プラグイン名 {@code "ExternalReader"}（JS の {@code registerPlugin('ExternalReader')}）</li>
 *   <li>メソッド名と引数のキー名（{@code source}、{@code licenseKey}、{@code deviceId}）</li>
 *   <li>イベント名（このクラスの {@code EVENT_*}）と、その中身（{@link ReadResult} などの {@code toJSObject()}）</li>
 *   <li>エラーコード（{@link ReaderException} の定数。{@code call.reject(message, code)} の code）</li>
 * </ul>
 *
 * <h2>スレッド</h2>
 * {@code @PluginMethod} は Capacitor のプラグイン用スレッドで呼ばれる。イベントは SDK 内部のスレッドから届く。
 * {@code notifyListeners()} はどのスレッドから呼んでもよい。
 */
@CapacitorPlugin(
    name = "ExternalReader",
    permissions = {
        // カメラ用 SDK が使う
        @Permission(alias = ExternalReaderPlugin.PERMISSION_CAMERA, strings = { Manifest.permission.CAMERA }),
        // 付属機器用 SDK が使う（Android 12 以上の BLE の権限。2 つとも許可されて初めて granted）
        @Permission(
            alias = ExternalReaderPlugin.PERMISSION_BLUETOOTH,
            strings = { Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT }
        )
    }
)
public class ExternalReaderPlugin extends Plugin implements ReaderListener {

    /** 権限の名前（JS の {@code PermissionStatus.camera}）。 */
    static final String PERMISSION_CAMERA = "camera";
    /** 権限の名前（JS の {@code PermissionStatus.bluetooth}）。 */
    static final String PERMISSION_BLUETOOTH = "bluetooth";

    /** イベント名: 読み取り結果（{@link ReadResult}）。 */
    public static final String EVENT_READ_RESULT = "readResult";
    /** イベント名: 読み取り中の一時的なエラー（{@link ReadError}）。 */
    public static final String EVENT_READ_ERROR = "readError";
    /** イベント名: 読み取りの状態の変化（{@link ReadStateChange}）。 */
    public static final String EVENT_READ_STATE_CHANGE = "readStateChange";
    /** イベント名: 付属機器の接続の変化（{@link ConnectionChange}）。 */
    public static final String EVENT_CONNECTION_CHANGE = "connectionChange";

    private CameraSdkAdapter camera;
    private DeviceSdkAdapter device;
    /** 2 つのアダプター。順番に意味はない（{@link #adapterFor} で名前から探す）。 */
    private List<ReaderAdapter> adapters;

    /**
     * プラグインが作られたときに 1 回だけ呼ばれる（アプリの起動時。WebView の再読み込みでは呼ばれない）。
     * どの SDK のアダプターを使うかを決めるのは、ここだけ。
     */
    @Override
    public void load() {
        camera = new CameraSdkAdapter(getContext(), this);
        device = new DeviceSdkAdapter(getContext(), this);
        adapters = List.of(camera, device);
    }

    // =====================================================================
    // 両方の SDK に共通のメソッド
    // =====================================================================

    /**
     * JS: {@code getSdkInfo()} → {@link SdkInfo}。初期化の前でも呼べる。
     *
     * @param call JS からの呼び出し
     */
    @PluginMethod
    public void getSdkInfo(PluginCall call) {
        call.resolve(new SdkInfo(camera.sdkVersion(), device.sdkVersion()).toJSObject());
    }

    /**
     * JS: {@code initialize({ source, licenseKey })}。SDK ごとにキーが違うので、source で対象を選ぶ。
     *
     * @param call JS からの呼び出し
     */
    @PluginMethod
    public void initialize(PluginCall call) {
        try {
            adapterFor(call.getString("source")).initialize(call.getString("licenseKey"));
            call.resolve();
        } catch (ReaderException e) {
            reject(call, e);
        }
    }

    /**
     * JS: {@code startRead({ source })}。もう一方の SDK が読み取り中なら、先に止めてから始める。
     *
     * <p>この Promise は「読み取りを始めた」ときに解決する。結果は {@code readResult} イベントで届く。
     *
     * @param call JS からの呼び出し
     */
    @PluginMethod
    public void startRead(PluginCall call) {
        try {
            ReaderAdapter target = adapterFor(call.getString("source"));
            requirePermission(ReaderSource.DEVICE.equals(target.source()) ? PERMISSION_BLUETOOTH : PERMISSION_CAMERA);
            synchronized (this) {
                for (ReaderAdapter a : adapters) {
                    if (a != target && a.isReading()) {
                        a.stopRead();
                    }
                }
                target.startRead();
            }
            call.resolve();
        } catch (ReaderException e) {
            reject(call, e);
        }
    }

    /**
     * JS: {@code stopRead()}。どちらの SDK で読み取っていても止める。読み取っていなければ何もしない。
     * 付属機器の接続は切らない（切るのは {@link #disconnect}）。
     *
     * @param call JS からの呼び出し
     */
    @PluginMethod
    public void stopRead(PluginCall call) {
        synchronized (this) {
            for (ReaderAdapter a : adapters) {
                a.stopRead();
            }
        }
        call.resolve();
    }

    // =====================================================================
    // 付属機器だけのメソッド（DeviceSdkAdapter を直接呼ぶ）
    // =====================================================================

    /**
     * JS: {@code findDevices()} → {@code { devices: DeviceInfo[] }}。探し終わったときに解決する。
     *
     * @param call JS からの呼び出し
     */
    @PluginMethod
    public void findDevices(PluginCall call) {
        try {
            requirePermission(PERMISSION_BLUETOOTH);
            device.findDevices(
                new ReaderCallback<List<DeviceInfo>>() {
                    @Override
                    public void onSuccess(List<DeviceInfo> devices) {
                        JSArray array = new JSArray();
                        for (DeviceInfo d : devices) {
                            array.put(d.toJSObject());
                        }
                        JSObject ret = new JSObject();
                        ret.put("devices", array);
                        call.resolve(ret);
                    }

                    @Override
                    public void onFailure(ReaderException error) {
                        reject(call, error);
                    }
                }
            );
        } catch (ReaderException e) {
            reject(call, e);
        }
    }

    /**
     * JS: {@code connect({ deviceId })}。つながったときに解決し、つながらなければ reject する。
     * つながったことは {@code connectionChange}（{@code connected}）でも届く。
     *
     * @param call JS からの呼び出し
     */
    @PluginMethod
    public void connect(PluginCall call) {
        try {
            requirePermission(PERMISSION_BLUETOOTH);
            device.connect(
                call.getString("deviceId"),
                new ReaderCallback<Void>() {
                    @Override
                    public void onSuccess(Void value) {
                        call.resolve();
                    }

                    @Override
                    public void onFailure(ReaderException error) {
                        reject(call, error);
                    }
                }
            );
        } catch (ReaderException e) {
            reject(call, e);
        }
    }

    /**
     * JS: {@code disconnect()}。読み取り中なら先に止める。つながっていなければ何もしない。
     *
     * @param call JS からの呼び出し
     */
    @PluginMethod
    public void disconnect(PluginCall call) {
        device.disconnect();
        call.resolve();
    }

    // =====================================================================
    // ReaderListener（アダプター → JS へのイベント）
    // =====================================================================

    @Override
    public void onReadResult(ReadResult result) {
        notifyListeners(EVENT_READ_RESULT, result.toJSObject());
    }

    @Override
    public void onReadError(ReadError error) {
        notifyListeners(EVENT_READ_ERROR, error.toJSObject());
    }

    @Override
    public void onReadStateChange(ReadStateChange change) {
        notifyListeners(EVENT_READ_STATE_CHANGE, change.toJSObject());
    }

    @Override
    public void onConnectionChange(ConnectionChange change) {
        notifyListeners(EVENT_CONNECTION_CHANGE, change.toJSObject());
    }

    // =====================================================================
    // ライフサイクル
    // =====================================================================

    /**
     * アプリが裏に回ったとき。読み取りは両方とも止める（付属機器の接続は保つ）。
     * 前面に戻っても自動では再開しない（再開するかは画面が決める）。
     */
    @Override
    protected void handleOnPause() {
        super.handleOnPause();
        if (adapters != null) {
            synchronized (this) {
                for (ReaderAdapter a : adapters) {
                    a.stopRead();
                }
            }
        }
    }

    /** アプリが終わるとき。読み取りを止め、付属機器を切断する。 */
    @Override
    protected void handleOnDestroy() {
        super.handleOnDestroy();
        if (adapters != null) {
            for (ReaderAdapter a : adapters) {
                a.close();
            }
        }
    }

    // =====================================================================
    // 小道具
    // =====================================================================

    /**
     * JS から届いた source の名前でアダプターを探す。
     *
     * @param source {@link ReaderSource} の値
     * @return アダプター
     * @throws ReaderException 知らない名前のとき {@link ReaderException#INVALID_SOURCE}
     */
    private ReaderAdapter adapterFor(String source) throws ReaderException {
        for (ReaderAdapter a : adapters) {
            if (a.source().equals(source)) {
                return a;
            }
        }
        throw new ReaderException(ReaderException.INVALID_SOURCE, "source は camera か device を指定してください: " + source);
    }

    /**
     * 権限が許可されていなければ {@link ReaderException#PERMISSION_DENIED} を投げる。
     *
     * @param alias {@link #PERMISSION_CAMERA} / {@link #PERMISSION_BLUETOOTH}
     * @throws ReaderException 許可されていないとき
     */
    private void requirePermission(String alias) throws ReaderException {
        if (getPermissionState(alias) != PermissionState.GRANTED) {
            String what = PERMISSION_BLUETOOTH.equals(alias) ? "Bluetooth" : "カメラ";
            throw new ReaderException(ReaderException.PERMISSION_DENIED, what + "の許可がありません");
        }
    }

    private static void reject(PluginCall call, ReaderException e) {
        call.reject(e.getMessage(), e.getCode());
    }
}
