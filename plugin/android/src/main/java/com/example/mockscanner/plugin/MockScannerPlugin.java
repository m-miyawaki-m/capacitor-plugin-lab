package com.example.mockscanner.plugin;

import android.Manifest;
import com.example.mockble.sdk.MockBleCameraSdk;
import com.example.mockscanner.sdk.MockScannerSdk;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;

/**
 * プラグイン本体（Capacitor との境界）。
 *
 * <h2>このクラスの立ち位置</h2>
 * <pre>
 *   JS（definitions.ts の MockScannerPlugin）
 *   ════════ Capacitor Bridge（WebView ⇄ ネイティブ）════════
 *   ★ MockScannerPlugin（このクラス）
 *        └ ScannerSession … 読み取るカメラは常に 1 つ
 *             ├ BuiltinScannerAdapter（adapter1）→ 端末カメラの SDK
 *             └ BleScannerAdapter（adapter2）    → 外部 BLE カメラの SDK
 * </pre>
 *
 * <h2>このクラスの責務（ここに書くもの）</h2>
 * <ol>
 *   <li><b>JS からの呼び出しを受ける。</b> {@code @PluginMethod} が付いたメソッドが、JS の同名メソッドに対応する。
 *       引数は {@link PluginCall} から読み、結果は {@code call.resolve()} / {@code call.reject()} で返す。</li>
 *   <li><b>イベントを JS に送る。</b> アダプターから {@link ScannerEvents} で届いたものを {@link JSObject} に詰め直し、
 *       {@code notifyListeners()} で送る（JS の {@code addListener()} に届く）。</li>
 *   <li><b>権限の最後の関門。</b> 画面側が確認し忘れても、ネイティブで必ず止める。</li>
 *   <li><b>Android のライフサイクルに合わせる。</b> アプリが裏に回ったら止める、終了したら片付ける。</li>
 * </ol>
 *
 * <h2>このクラスに書かないもの</h2>
 * <ul>
 *   <li>SDK の呼び方・SDK の型（→ アダプターとマッパー）。このクラスは SDK の例外や型を一切 import しない
 *       （SDK のクラスを import しているのは、{@link #load()} で new する 2 行だけ）。</li>
 *   <li>「どちらのカメラを止めてから始めるか」という排他の規則（→ {@link ScannerSession}）。</li>
 * </ul>
 * こうしておくと、Capacitor に依存するコード（＝ Android 端末がないと試せないコード）がこのクラスだけになり、
 * それ以外はすべて普通の JUnit で試せる。
 *
 * <h2>スレッドについて</h2>
 * <ul>
 *   <li>{@code @PluginMethod} は Capacitor のプラグイン用スレッドで呼ばれる（UI スレッドではない）。
 *       画面（View）を触る処理を足すときは {@code getActivity().runOnUiThread()} を使うこと。</li>
 *   <li>イベントは SDK 内部のスレッドから届く。{@code notifyListeners()} はどのスレッドから呼んでもよい。</li>
 * </ul>
 *
 * <h2>JS との約束（変えるときは definitions.ts と web.ts も同時に変える）</h2>
 * <ul>
 *   <li>プラグイン名 {@code "MockScanner"}（JS の {@code registerPlugin('MockScanner')} と一致させる）</li>
 *   <li>メソッド名、引数のキー名（{@code source}、{@code licenseKey}、{@code deviceId} など）</li>
 *   <li>イベント名（{@code scanResult} など）と、その中身のキー名</li>
 *   <li>エラーコード（{@code call.reject(message, code)} の code）</li>
 * </ul>
 */
@CapacitorPlugin(
    // JS 側の registerPlugin<MockScannerPlugin>('MockScanner') と同じ名前にする。違うと「実装がない」エラーになる。
    name = "MockScanner",
    // 権限は「エイリアス（JS から見える名前）」と「Android の権限の文字列」の組で宣言する。
    // こうしておくと、基底クラスの checkPermissions / requestPermissions が自動で使えるようになり、
    // JS からは { camera: 'granted', bluetooth: 'prompt' } のようにエイリアスごとの状態が返る。
    // ※ Manifest（AndroidManifest.xml）への <uses-permission> の記載も別に必要。
    permissions = {
        // adapter1（端末カメラ）が使う
        @Permission(alias = MockScannerPlugin.CAMERA, strings = { Manifest.permission.CAMERA }),
        // adapter2（外部 BLE カメラ）が使う。Android 12（API 31）以降の新しい BLE 権限。
        // 2 つの文字列をまとめて 1 つのエイリアスにしているので、両方許可されて初めて granted になる。
        @Permission(
            alias = MockScannerPlugin.BLUETOOTH,
            strings = { Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT }
        )
    }
)
public class MockScannerPlugin extends Plugin {

    /** 権限のエイリアス。JS の PermissionStatus.camera と同じ名前。 */
    static final String CAMERA = "camera";
    /** 権限のエイリアス。JS の PermissionStatus.bluetooth と同じ名前。 */
    static final String BLUETOOTH = "bluetooth";

    /** 2 つのアダプターをまとめ、排他を守る。メソッドからはまずここを通す。 */
    private ScannerSession session;
    /** adapter1。共通の形（ScannerSourceAdapter）で足りる操作はすべて session 経由で呼ぶ。 */
    private BuiltinScannerAdapter builtin;
    /** adapter2。探す・接続・切断は外部カメラだけの操作なので、session を通さず直接呼ぶ。 */
    private BleScannerAdapter external;

    /**
     * プラグインが作られたときに 1 回だけ呼ばれる（アプリの起動時。WebView の再読み込みでは呼ばれない）。
     *
     * <p>ここで SDK とアダプターを作り、組み立てる。どの SDK を使うかを決めているのはこのメソッドだけなので、
     * 実物の SDK に差し替えるときも、このクラスで変わるのはここの new の 2 行だけになる。
     *
     * <p>注意: WebView を読み込み直しても（開発中のライブリロードなど）このメソッドは呼ばれず、SDK は動き続ける。
     * そのため JS 側は「すでに読み取り中（E_ALREADY_SCANNING）」「すでに接続中（getConnection）」を
     * 受け止められるように作ってある。
     */
    @Override
    public void load() {
        // アダプターから届くイベントを、JS に送る形（JSObject）に詰め直す係。
        // アダプターは Capacitor を知らないので、「どう送るか」はすべてここに書く。
        // SDK 内部のスレッドから呼ばれる。notifyListeners はどのスレッドから呼んでもよい。
        ScannerEvents events = new ScannerEvents() {
            /** 読み取り結果 → JS の 'scanResult'（ScanResultEvent） */
            @Override
            public void onResult(ScanResultDto r) {
                JSObject data = new JSObject();
                data.put("value", r.getValue());
                data.put("format", r.getFormat());
                data.put("scannedAt", r.getScannedAt());
                data.put("source", r.getSource());
                // 端末カメラでは deviceId がない。null を入れると JS に "deviceId": null が届くので、キーごと省く。
                if (r.getDeviceId() != null) {
                    data.put("deviceId", r.getDeviceId());
                }
                notifyListeners("scanResult", data);
            }

            /** 読み取り中の一時的なエラー → JS の 'scanError'。読み取りは止まらない。 */
            @Override
            public void onError(String source, String code, String message) {
                JSObject data = new JSObject();
                data.put("source", source);
                data.put("code", code);
                data.put("message", message);
                notifyListeners("scanError", data);
            }

            /** 読み取りの状態（scanning / stopped）→ JS の 'scanStateChange' */
            @Override
            public void onStateChange(String source, String state) {
                JSObject data = new JSObject();
                data.put("source", source);
                data.put("state", state);
                notifyListeners("scanStateChange", data);
            }

            /** 外部カメラが見つかった → JS の 'deviceFound' */
            @Override
            public void onDeviceFound(DeviceDto d) {
                JSObject data = new JSObject();
                data.put("deviceId", d.getDeviceId());
                data.put("name", d.getName());
                data.put("rssi", d.getRssi());
                notifyListeners("deviceFound", data);
            }

            /** 探し終わった → JS の 'discoveryFinish'（中身は空） */
            @Override
            public void onDiscoveryFinished() {
                notifyListeners("discoveryFinish", new JSObject());
            }

            /** 外部カメラの接続状態 → JS の 'connectionStateChange'。切断のときだけ reason が付く。 */
            @Override
            public void onConnectionStateChange(String state, String deviceId, String reason) {
                JSObject data = new JSObject();
                data.put("state", state);
                data.put("deviceId", deviceId);
                if (reason != null) {
                    data.put("reason", reason);
                }
                notifyListeners("connectionStateChange", data);
            }
        };

        // ここが「どの SDK を使うか」を決める唯一の場所。
        builtin = new BuiltinScannerAdapter(new MockScannerSdk(), events);
        external = new BleScannerAdapter(new MockBleCameraSdk(), events);
        session = new ScannerSession(builtin, external);
    }

    // =====================================================================
    // 両方のカメラに共通のメソッド
    // =====================================================================

    /**
     * JS: {@code getSdkInfo()} → {@code { builtin: { version }, external: { version } }}
     *
     * <p>初期化の前でも呼べる（画面に SDK の版を出す・不具合報告に版を書くため）。
     */
    @PluginMethod
    public void getSdkInfo(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put(ScannerSource.BUILTIN, versionOf(builtin));
        ret.put(ScannerSource.EXTERNAL, versionOf(external));
        call.resolve(ret);
    }

    /**
     * JS: {@code initialize({ source, licenseKey })}
     *
     * <p>SDK ごとにライセンスキーが違うので、source で対象を選ぶ。
     * source が不正なら session.get() が E_INVALID_SOURCE を投げる。
     */
    @PluginMethod
    public void initialize(PluginCall call) {
        try {
            session.get(call.getString("source")).initialize(call.getString("licenseKey"));
            call.resolve();
        } catch (SourceAdapterException e) {
            reject(call, e);
        }
    }

    /**
     * JS: {@code startScan({ source, intervalMs?, errorRate?, linkLossRate? })}
     *
     * <p>流れ:
     * <ol>
     *   <li>source に合った権限を確認する（端末カメラ = camera、外部カメラ = bluetooth）。
     *       画面側でも確認しているが、ネイティブでも必ず確認する（二重の確認は意図的）。</li>
     *   <li>オプションを {@link ScanRequest} にまとめる（省略された値は既定値）。</li>
     *   <li>{@link ScannerSession#start} に渡す。もう一方のカメラが読み取り中なら、セッションが先に止める。</li>
     * </ol>
     *
     * <p>この Promise は「読み取りを始めた」ときに解決する。結果は scanResult イベントで届き続ける。
     */
    @PluginMethod
    public void startScan(PluginCall call) {
        String source = call.getString("source");
        // 権限の最後の関門。画面側が確認し忘れても、ここで必ず止める。
        // source が不正な値のときは camera を見ることになるが、その後 session.start() が E_INVALID_SOURCE で止める。
        String alias = ScannerSource.EXTERNAL.equals(source) ? BLUETOOTH : CAMERA;
        if (getPermissionState(alias) != PermissionState.GRANTED) {
            call.reject(permissionMessage(alias), "PERMISSION_DENIED");
            return;
        }
        try {
            // JS の number は Java では Double で届く（省略されたら null）。
            session.start(
                source,
                ScanRequest.of(call.getDouble("intervalMs"), call.getDouble("errorRate"), call.getDouble("linkLossRate"))
            );
            call.resolve();
        } catch (SourceAdapterException e) {
            reject(call, e);
        }
    }

    /**
     * JS: {@code stopScan()}
     *
     * <p>どちらのカメラで読み取っていても止める。読み取っていなければ何もしない（エラーにしない）。
     * 外部カメラの接続は切らない（切るのは disconnect）。
     */
    @PluginMethod
    public void stopScan(PluginCall call) {
        session.stop();
        call.resolve();
    }

    // =====================================================================
    // 外部カメラ（adapter2）だけのメソッド
    //   共通の形（ScannerSourceAdapter）には入れず、BleScannerAdapter を直接呼ぶ。
    //   「端末カメラでは意味のないメソッド」を共通の形に入れないための分け方。
    // =====================================================================

    /** JS: {@code startDiscovery()}。見つかるたびに deviceFound、終わると discoveryFinish が届く。 */
    @PluginMethod
    public void startDiscovery(PluginCall call) {
        if (!requireBluetooth(call)) {
            return;
        }
        try {
            external.startDiscovery();
            call.resolve();
        } catch (SourceAdapterException e) {
            reject(call, e);
        }
    }

    /** JS: {@code stopDiscovery()}。探していなければ何もしない。 */
    @PluginMethod
    public void stopDiscovery(PluginCall call) {
        external.stopDiscovery();
        call.resolve();
    }

    /**
     * JS: {@code connect({ deviceId })}
     *
     * <p>この Promise は「つなぎに行き始めた」ときに解決する（つながったときではない）。
     * BLE の接続は数百ミリ秒〜数秒かかり、途中で失敗もするので、結果は connectionStateChange イベントで知らせる。
     * もし「つながるまで待つ」形にしたい場合は、PluginCall をフィールドに持っておき、
     * connected / disconnected が届いた時点でその call を resolve / reject する作りにする
     * （@PluginMethod から return した後でも、call はあとから resolve できる）。
     */
    @PluginMethod
    public void connect(PluginCall call) {
        if (!requireBluetooth(call)) {
            return;
        }
        try {
            external.connect(call.getString("deviceId"));
            call.resolve();
        } catch (SourceAdapterException e) {
            reject(call, e);
        }
    }

    /** JS: {@code disconnect()}。読み取り中なら先に止まる。つながっていなければ何もしない。 */
    @PluginMethod
    public void disconnect(PluginCall call) {
        external.disconnect();
        call.resolve();
    }

    /**
     * JS: {@code getConnection()} → {@code { state, deviceId? }}
     *
     * <p>WebView を読み込み直すと JS 側の状態は消えるが、ネイティブの接続は残っている。
     * そのときに画面を今の接続状態に合わせるために使う。
     */
    @PluginMethod
    public void getConnection(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("state", external.getConnectionState());
        String deviceId = external.getConnectedDeviceId();
        if (deviceId != null) {
            ret.put("deviceId", deviceId);
        }
        call.resolve(ret);
    }

    // =====================================================================
    // ライフサイクル（Android の Activity に合わせて Capacitor が呼ぶ）
    // =====================================================================

    /**
     * アプリが裏に回ったとき（別のアプリに切り替えた、画面を消した）。
     *
     * <ul>
     *   <li>読み取りは両方とも止める（カメラを握ったままにしない。電池も使わない）。</li>
     *   <li>外部カメラの BLE 接続は保つ（つなぎ直しに時間がかかるため）。</li>
     *   <li>前面に戻っても自動では再開しない。再開するかどうかは画面（JS）が決める。</li>
     * </ul>
     * 止めた結果は scanStateChange（stopped）で JS に届くので、画面の表示もずれない。
     */
    @Override
    protected void handleOnPause() {
        super.handleOnPause();
        // load() より前に呼ばれることは通常ないが、念のため null を確認する。
        if (session != null) {
            session.pause();
        }
    }

    /** アプリが終わるとき。読み取りを止め、外部カメラを切断する。 */
    @Override
    protected void handleOnDestroy() {
        super.handleOnDestroy();
        if (session != null) {
            session.close();
        }
    }

    // =====================================================================
    // 小道具
    // =====================================================================

    /** bluetooth の権限がなければ PERMISSION_DENIED で reject して false を返す。 */
    private boolean requireBluetooth(PluginCall call) {
        if (getPermissionState(BLUETOOTH) != PermissionState.GRANTED) {
            call.reject(permissionMessage(BLUETOOTH), "PERMISSION_DENIED");
            return false;
        }
        return true;
    }

    private static String permissionMessage(String alias) {
        return BLUETOOTH.equals(alias) ? "Bluetooth の許可がありません" : "カメラの許可がありません";
    }

    private static JSObject versionOf(ScannerSourceAdapter a) {
        JSObject o = new JSObject();
        o.put("version", a.getVersion());
        return o;
    }

    /**
     * アダプターの失敗を JS に返す。
     * call.reject(message, code) の code が、JS 側で {@code error.code} として読める値になる。
     */
    private static void reject(PluginCall call, SourceAdapterException e) {
        call.reject(e.getMessage(), e.getCode());
    }
}
