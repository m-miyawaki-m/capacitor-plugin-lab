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
 * Capacitor との境界。Capacitor に依存するのはこのクラスだけ。
 * - JS からの呼び出し（PluginCall）を読み取り、セッション（ScannerSession）と 2 つのアダプターを呼ぶ
 *     adapter1: BuiltinScannerAdapter（端末カメラ）
 *     adapter2: BleScannerAdapter（外部接続の BLE カメラ）
 * - アダプターからのイベントを notifyListeners で JS に送る
 * - 権限の最後の確認をする（端末カメラは camera、外部カメラは bluetooth）
 * checkPermissions / requestPermissions は基底クラス Plugin の標準実装を使う。
 */
@CapacitorPlugin(
    name = "MockScanner",
    permissions = {
        @Permission(alias = MockScannerPlugin.CAMERA, strings = { Manifest.permission.CAMERA }),
        @Permission(
            alias = MockScannerPlugin.BLUETOOTH,
            strings = { Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT }
        )
    }
)
public class MockScannerPlugin extends Plugin {

    static final String CAMERA = "camera";
    static final String BLUETOOTH = "bluetooth";

    private ScannerSession session;
    private BuiltinScannerAdapter builtin;
    private BleScannerAdapter external;

    @Override
    public void load() {
        // SDK のスレッドから呼ばれる。notifyListeners はどのスレッドから呼んでもよい。
        ScannerEvents events = new ScannerEvents() {
            @Override
            public void onResult(ScanResultDto r) {
                JSObject data = new JSObject();
                data.put("value", r.getValue());
                data.put("format", r.getFormat());
                data.put("scannedAt", r.getScannedAt());
                data.put("source", r.getSource());
                if (r.getDeviceId() != null) {
                    data.put("deviceId", r.getDeviceId());
                }
                notifyListeners("scanResult", data);
            }

            @Override
            public void onError(String source, String code, String message) {
                JSObject data = new JSObject();
                data.put("source", source);
                data.put("code", code);
                data.put("message", message);
                notifyListeners("scanError", data);
            }

            @Override
            public void onStateChange(String source, String state) {
                JSObject data = new JSObject();
                data.put("source", source);
                data.put("state", state);
                notifyListeners("scanStateChange", data);
            }

            @Override
            public void onDeviceFound(DeviceDto d) {
                JSObject data = new JSObject();
                data.put("deviceId", d.getDeviceId());
                data.put("name", d.getName());
                data.put("rssi", d.getRssi());
                notifyListeners("deviceFound", data);
            }

            @Override
            public void onDiscoveryFinished() {
                notifyListeners("discoveryFinish", new JSObject());
            }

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
        builtin = new BuiltinScannerAdapter(new MockScannerSdk(), events);
        external = new BleScannerAdapter(new MockBleCameraSdk(), events);
        session = new ScannerSession(builtin, external);
    }

    @PluginMethod
    public void getSdkInfo(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put(ScannerSource.BUILTIN, versionOf(builtin));
        ret.put(ScannerSource.EXTERNAL, versionOf(external));
        call.resolve(ret);
    }

    @PluginMethod
    public void initialize(PluginCall call) {
        try {
            session.get(call.getString("source")).initialize(call.getString("licenseKey"));
            call.resolve();
        } catch (SourceAdapterException e) {
            reject(call, e);
        }
    }

    @PluginMethod
    public void startScan(PluginCall call) {
        String source = call.getString("source");
        // 権限の最後の関門。画面側が確認し忘れても、ここで必ず止める。
        String alias = ScannerSource.EXTERNAL.equals(source) ? BLUETOOTH : CAMERA;
        if (getPermissionState(alias) != PermissionState.GRANTED) {
            call.reject(permissionMessage(alias), "PERMISSION_DENIED");
            return;
        }
        try {
            session.start(
                source,
                ScanRequest.of(call.getDouble("intervalMs"), call.getDouble("errorRate"), call.getDouble("linkLossRate"))
            );
            call.resolve();
        } catch (SourceAdapterException e) {
            reject(call, e);
        }
    }

    @PluginMethod
    public void stopScan(PluginCall call) {
        session.stop();
        call.resolve();
    }

    // ---- 外部カメラ（adapter2）だけのメソッド ----------------------------------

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

    @PluginMethod
    public void stopDiscovery(PluginCall call) {
        external.stopDiscovery();
        call.resolve();
    }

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

    @PluginMethod
    public void disconnect(PluginCall call) {
        external.disconnect();
        call.resolve();
    }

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

    // ---- ライフサイクル ---------------------------------------------------------

    /** アプリが裏に回ったら読み取りを止める。外部カメラの接続は保つ。前面に戻っても自動では再開しない。 */
    @Override
    protected void handleOnPause() {
        super.handleOnPause();
        if (session != null) {
            session.pause();
        }
    }

    @Override
    protected void handleOnDestroy() {
        super.handleOnDestroy();
        if (session != null) {
            session.close();
        }
    }

    // ---- 小道具 -----------------------------------------------------------------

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

    private static void reject(PluginCall call, SourceAdapterException e) {
        call.reject(e.getMessage(), e.getCode());
    }
}
