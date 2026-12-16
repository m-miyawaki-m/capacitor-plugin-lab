# 02. データの流れ

> 2026-12-16 更新: 2 つのカメラ（端末カメラ・外部 BLE カメラ）の構成と、今のクラス名（`ScannerSession`・`BuiltinScannerAdapter`・`BleScannerAdapter`）に合わせて描き直しました。
> この資料は「開始ボタンから結果が画面に届くまで」の代表的な流れ（端末カメラ）だけを載せています。
> 外部カメラの探す・接続、カメラの切り替え、電波切れ、失敗時の流れは [15-sequence-diagrams.md](15-sequence-diagrams.md) にまとめています。

## 全体の通り道

```
画面 → Pinia store → ScannerPort → Capacitor アダプター ═ Bridge ═ MockScannerPlugin → ScannerSession ─┬ BuiltinScannerAdapter（adapter1）→ MockScannerSdk
                                                                                          └ BleScannerAdapter（adapter2）    → MockBleCameraSdk
結果は逆向き: SDK のコールバック → アダプター（マッパーで変換）→ ScannerEvents → notifyListeners → JS のリスナー → store → 画面
```

## 起動から「開始」ボタン、結果の表示まで（端末カメラ）

```mermaid
sequenceDiagram
    autonumber
    actor U as ユーザー
    participant P as ScannerPage.vue
    participant S as scanner store (Pinia)
    participant A as capacitorScannerAdapter.ts
    participant B as Capacitor Bridge
    participant MP as MockScannerPlugin.java
    participant SS as ScannerSession.java
    participant A1 as BuiltinScannerAdapter.java
    participant SDK as MockScannerSdk

    Note over MP,SDK: アプリの起動時（load。1 回だけ）
    MP->>MP: A1・A2（BleScannerAdapter）と SS を組み立てる

    Note over P,SDK: 画面の表示時
    P->>S: init({ builtin: key1, external: key2 })
    S->>A: onResult / onError / onStateChange ほかを登録（1 回だけ）
    A->>B: addListener('scanResult' ほか 6 つ)
    S->>A: initialize('builtin', key1)
    A->>B: initialize({ source: 'builtin', licenseKey })
    B->>MP: initialize(PluginCall)
    MP->>SS: get('builtin') → A1
    MP->>A1: initialize(key1)
    A1->>SDK: initialize(key1)
    A->>B: getSdkInfo()
    B-->>A: { builtin: { version }, external: { version } }
    A-->>S: { sdkVersion } → sdkVersions.builtin
    Note over S: 続けて 'external' も同じ流れで初期化（片方が失敗しても続ける）

    Note over U,SDK: 「開始」を押す（端末カメラを選択中）
    U->>P: 開始
    P->>S: start()
    S->>S: オプションの入力チェック（間隔 100 以上、エラー率 0〜1）
    S->>A: ensurePermission('builtin')
    A->>B: checkPermissions() / requestPermissions({ permissions: ['camera'] })
    B-->>U: カメラ権限のダイアログ（初回）
    S->>A: start('builtin', { intervalMs, errorRate })
    A->>B: startScan({ source: 'builtin', intervalMs, errorRate })
    B->>MP: startScan(PluginCall)
    MP->>MP: getPermissionState("camera") を確認
    MP->>SS: start('builtin', ScanRequest)
    SS->>SS: 外部カメラが読み取り中なら先に止める
    SS->>A1: start(request)
    A1->>SDK: startScan(ScanConfig, ScanListener)
    SDK-->>A1: onStateChanged(SCANNING)
    A1-->>MP: ScannerEvents.onStateChange('builtin', 'scanning')
    MP-->>S: scanStateChange → state = scanning
    MP-->>A: resolve()

    Note over SDK,P: 読み取りのたびに（SDK のスレッド）
    loop intervalMs ごと
        SDK->>A1: onScanned(ScanResult)
        A1->>A1: ScanResultMapper.toDto（QR_CODE → "qr"、時刻 → ISO 8601、source = builtin）
        A1->>MP: ScannerEvents.onResult(dto)
        MP->>B: notifyListeners("scanResult", JSObject)
        B->>A: リスナー呼び出し（WebView の JS スレッド）
        A->>S: { value, format, scannedAt: Date, source }
        S->>P: results の先頭に追加（最大 100 件）→ 再描画
    end
```

外部カメラで読み取るときは、`startScan` の前に「探す → 接続」が要ります。そして、ネイティブで確認する権限は `camera` ではなく `bluetooth` になります。詳しくは [15 の 3・4](15-sequence-diagrams.md#3-外部カメラを探して接続する) を見てください。

## スレッドについて

| 場所 | スレッド |
|---|---|
| `@PluginMethod` の呼び出し（`startScan` など） | Capacitor のプラグイン用スレッド（UI スレッドではない） |
| `ScannerSession` の各メソッド | 呼んだ側のスレッド（`synchronized` で、JS からの呼び出しと onPause が混ざらないようにしている） |
| 端末カメラの `ScanListener` のコールバック | SDK のスレッド（`MockScannerSdk-scan`） |
| 外部カメラの `TriggerListener` / `LinkListener` / `DiscoveryListener` | 外部カメラの SDK のスレッド |
| `notifyListeners` | **どのスレッドから呼んでもよい。** Bridge が WebView へ届ける |
| JS のリスナー | WebView の JS スレッド |

`notifyListeners` のためにスレッドを切り替える必要はありません。ただし、実物のカメラ SDK でプレビュー用の View を画面に貼る場合は、View の操作を UI スレッドで行う必要があります。そのときは `getActivity().runOnUiThread(...)` を使います。

## アプリが裏に回ったとき

```mermaid
sequenceDiagram
    participant OS as Android
    participant MP as MockScannerPlugin.java
    participant SS as ScannerSession.java
    participant A1 as BuiltinScannerAdapter
    participant A2 as BleScannerAdapter
    participant S as scanner store
    OS->>MP: handleOnPause()
    MP->>SS: pause()
    SS->>A1: pause() → stop()（読み取っていなければ何もしない）
    SS->>A2: pause() → 読み取りと「探す」を止める（BLE の接続は保つ）
    A1-->>S: scanStateChange { source: 'builtin', state: 'stopped' }（読み取り中だった場合）
    Note over S: 前面に戻っても自動では再開しない
```

アプリが終わるとき（`handleOnDestroy`）は `ScannerSession.close()` を呼び、外部カメラは切断します（[15 の 8](15-sequence-diagrams.md#8-アプリが裏に回る終わる)）。
