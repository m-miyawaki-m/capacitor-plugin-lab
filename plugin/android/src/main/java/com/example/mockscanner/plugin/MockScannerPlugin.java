package com.example.mockscanner.plugin;

import android.Manifest;
import com.example.mockscanner.sdk.MockScannerSdk;
import com.example.mockscanner.sdk.ScannerException;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;

/**
 * Capacitor との境界。Capacitor に依存するのはこのクラスだけ。
 * - JS からの呼び出し（PluginCall）を読み取り、アダプターを呼ぶ
 * - アダプターからのイベントを notifyListeners で JS に送る
 * checkPermissions / requestPermissions は基底クラス Plugin の標準実装を使う。
 */
@CapacitorPlugin(
    name = "MockScanner",
    permissions = { @Permission(alias = MockScannerPlugin.CAMERA, strings = { Manifest.permission.CAMERA }) }
)
public class MockScannerPlugin extends Plugin {

    static final String CAMERA = "camera";
    private static final long DEFAULT_INTERVAL_MS = 1000;
    private static final double DEFAULT_ERROR_RATE = 0.1;

    private ScannerSdkAdapter adapter;

    @Override
    public void load() {
        adapter = new ScannerSdkAdapter(
            new MockScannerSdk(),
            new ScannerEvents() {
                // SDK のスレッドから呼ばれる。notifyListeners はどのスレッドから呼んでもよい。
                @Override
                public void onResult(ScanResultDto r) {
                    JSObject data = new JSObject();
                    data.put("value", r.getValue());
                    data.put("format", r.getFormat());
                    data.put("scannedAt", r.getScannedAt());
                    notifyListeners("scanResult", data);
                }

                @Override
                public void onError(String code, String message) {
                    JSObject data = new JSObject();
                    data.put("code", code);
                    data.put("message", message);
                    notifyListeners("scanError", data);
                }

                @Override
                public void onStateChange(String state) {
                    JSObject data = new JSObject();
                    data.put("state", state);
                    notifyListeners("scanStateChange", data);
                }
            }
        );
    }

    @PluginMethod
    public void getSdkInfo(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("version", adapter.getVersion());
        call.resolve(ret);
    }

    @PluginMethod
    public void initialize(PluginCall call) {
        try {
            adapter.initialize(call.getString("licenseKey"));
            call.resolve();
        } catch (ScannerException e) {
            call.reject(e.getMessage(), e.getCode());
        }
    }

    @PluginMethod
    public void startScan(PluginCall call) {
        // 権限の最後の関門。画面側が確認し忘れても、ここで必ず止める。
        if (getPermissionState(CAMERA) != PermissionState.GRANTED) {
            call.reject("カメラの許可がありません", "PERMISSION_DENIED");
            return;
        }
        Double interval = call.getDouble("intervalMs");
        Double errorRate = call.getDouble("errorRate");
        try {
            adapter.start(
                interval == null ? DEFAULT_INTERVAL_MS : interval.longValue(),
                errorRate == null ? DEFAULT_ERROR_RATE : errorRate
            );
            call.resolve();
        } catch (ScannerException e) {
            call.reject(e.getMessage(), e.getCode());
        }
    }

    @PluginMethod
    public void stopScan(PluginCall call) {
        adapter.stop();
        call.resolve();
    }

    /** アプリが裏に回ったら止める。前面に戻っても自動では再開しない。 */
    @Override
    protected void handleOnPause() {
        super.handleOnPause();
        if (adapter != null) {
            adapter.stop();
        }
    }

    @Override
    protected void handleOnDestroy() {
        super.handleOnDestroy();
        if (adapter != null) {
            adapter.stop();
        }
    }
}
