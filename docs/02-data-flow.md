# 02. データの流れ

> 2026-12-15 追記: プラグインは 2 つのカメラ（端末カメラ・外部 BLE カメラ）を扱う形になりました。この図は端末カメラ（adapter1）の流れで、`ScannerSdkAdapter` は `BuiltinScannerAdapter` に、`initialize` などには `source` が付きました。外部カメラの流れは [12-two-camera-sdks.md](12-two-camera-sdks.md) を見てください。

## 起動から「開始」ボタン、結果の表示まで

```mermaid
sequenceDiagram
    autonumber
    actor U as ユーザー
    participant P as ScannerPage.vue
    participant S as scanner store (Pinia)
    participant A as capacitorScannerAdapter.ts
    participant B as Capacitor Bridge
    participant MP as MockScannerPlugin.java
    participant AD as ScannerSdkAdapter.java
    participant SDK as MockScannerSdk (jar)

    Note over P,SDK: 起動時
    P->>S: init(VITE_SCANNER_LICENSE_KEY)
    S->>A: onResult / onError / onStateChange を登録（1 回だけ）
    A->>B: addListener('scanResult' ほか)
    S->>A: initialize(key)
    A->>B: initialize({ licenseKey })
    B->>MP: initialize(PluginCall)
    MP->>AD: initialize(key)
    AD->>SDK: initialize(key)
    A->>B: getSdkInfo()
    B-->>A: { version: '1.0.0' }
    A-->>S: { sdkVersion: '1.0.0' } → sdkVersion

    Note over U,SDK: 「開始」を押す
    U->>P: 開始
    P->>S: start()
    S->>S: オプションの入力チェック（間隔 100 以上、エラー率 0〜1）
    S->>A: ensurePermission()
    A->>B: checkPermissions() / requestPermissions()
    B-->>U: カメラ権限のダイアログ（初回）
    S->>A: start({ intervalMs, errorRate })
    A->>B: startScan(options)
    B->>MP: startScan(PluginCall)
    MP->>MP: getPermissionState("camera") を確認
    MP->>AD: start(intervalMs, errorRate)
    AD->>SDK: startScan(ScanConfig, ScanListener)
    MP-->>A: resolve()

    Note over SDK,P: 読み取りのたびに（SDK のスレッド）
    loop intervalMs ごと
        SDK->>AD: onScanned(ScanResult)
        AD->>AD: ScanResultMapper.toDto（QR_CODE → "qr"、時刻 → ISO 8601）
        AD->>MP: ScannerEvents.onResult(dto)
        MP->>B: notifyListeners("scanResult", JSObject)
        B->>A: リスナー呼び出し（WebView の JS スレッド）
        A->>S: { value, format, scannedAt: Date }
        S->>P: results の先頭に追加（最大 100 件）→ 再描画
    end
```

## スレッドについて

| 場所 | スレッド |
|---|---|
| `@PluginMethod` の呼び出し（`startScan` など） | Capacitor のプラグイン用スレッド（UI スレッドではない） |
| `ScanListener` のコールバック | SDK のスレッド（`MockScannerSdk-scan`） |
| `notifyListeners` | **どのスレッドから呼んでもよい。** Bridge が WebView へ届ける |
| JS のリスナー | WebView の JS スレッド |

`notifyListeners` のためにスレッドを切り替える必要はありません。ただし、実物のカメラ SDK でプレビュー用の View を画面に貼る場合は、View の操作を UI スレッドで行う必要があります。そのときは `getActivity().runOnUiThread(...)` を使います。

## アプリが裏に回ったとき

```mermaid
sequenceDiagram
    participant OS as Android
    participant MP as MockScannerPlugin.java
    participant SDK as MockScannerSdk
    participant S as scanner store
    OS->>MP: handleOnPause()
    MP->>SDK: stopScan()（読み取っていなければ何もしない）
    SDK-->>MP: onStateChanged(STOPPED)
    MP-->>S: scanStateChange { state: 'stopped' }
    Note over S: 前面に戻っても自動では再開しない
```
