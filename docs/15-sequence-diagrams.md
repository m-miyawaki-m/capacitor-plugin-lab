# 15. シーケンス図集（2 つのカメラ版）

> 2026-12-16 作成。`main`（PR #5・#6 をマージした後）の実装に合わせています。
> [02-data-flow.md](02-data-flow.md) は 2 カメラ化する前の図（端末カメラだけ）なので、今の動きはこちらを見てください。
> クラスごとの仕様は [16-detailed-design.md](16-detailed-design.md) にあります。

## 概要

| # | 場面 | 主な確認点 |
|---|---|---|
| 1 | 起動と初期化 | 2 つの SDK を順に初期化。片方が失敗しても、もう片方は使える |
| 2 | 端末カメラで読み取る | 権限は画面とネイティブの 2 回確認。結果は SDK のスレッドから届く |
| 3 | 外部カメラを探して接続する | `connect` の Promise は「つなぎに行き始めた」時点で解決。結果はイベント |
| 4 | 外部カメラで読み取る | 結果に `deviceId` が付く。未接続なら `E_NOT_CONNECTED` |
| 5 | カメラを切り替える（排他） | 必ず「前のカメラの stopped → 次のカメラの scanning」の順で届く |
| 6 | 止める・切断する | `stopScan` は接続を切らない。`disconnect` は読み取りも止める |
| 7 | 電波切れ | SDK が stopped → disconnected(linkLost) の順で知らせる |
| 8 | アプリが裏に回る・終わる | onPause は読み取りだけ止めて BLE 接続は保つ。onDestroy は切断 |
| 9 | 失敗するとき | 権限なし・不正な source・二重開始 |

図の中の略称:

| 略称 | 実体 |
|---|---|
| Page | `app/src/pages/ScannerPage.vue` と `components/*.vue` |
| Store | `app/src/stores/scanner.ts`（Pinia） |
| Port | `app/src/infrastructure/capacitorScannerAdapter.ts`（`ScannerPort` の実装） |
| Bridge | Capacitor Bridge（WebView ⇄ ネイティブ） |
| Plugin | `MockScannerPlugin.java` |
| Session | `ScannerSession.java` |
| A1 | `BuiltinScannerAdapter.java`（adapter1・端末カメラ） |
| A2 | `BleScannerAdapter.java`（adapter2・外部 BLE カメラ） |
| Events | `ScannerEvents`（`Plugin.load()` の中の無名クラス） |
| SDK1 / SDK2 | `MockScannerSdk`（端末カメラ） / `MockBleCameraSdk`（外部カメラ） |

---

## 1. 起動と初期化

`Plugin.load()` はアプリの起動時に 1 回だけ呼ばれます（WebView の再読み込みでは呼ばれません）。

```mermaid
sequenceDiagram
    autonumber
    participant OS as Android / Capacitor
    participant Plugin
    participant Page
    participant Store
    participant Port
    participant Bridge

    Note over OS,Plugin: アプリの起動時（1 回だけ）
    OS->>Plugin: load()
    Plugin->>Plugin: ScannerEvents（無名クラス）を作る
    Plugin->>Plugin: A1 = new BuiltinScannerAdapter(new MockScannerSdk(), events)
    Plugin->>Plugin: A2 = new BleScannerAdapter(new MockBleCameraSdk(), events)
    Plugin->>Plugin: session = new ScannerSession(A1, A2)

    Note over Page,Bridge: 画面の表示時
    Page->>Store: onMounted → init({ builtin: key1, external: key2 })
    Store->>Port: registerHandlers()（onResult ほか 6 つ。1 回だけ）
    Port->>Bridge: addListener('scanResult' / 'scanError' / 'scanStateChange' / 'deviceFound' / 'discoveryFinish' / 'connectionStateChange')
    loop source = builtin, external の順
        Store->>Port: initialize(source, key)
        Port->>Bridge: initialize({ source, licenseKey })
        Bridge->>Plugin: initialize(call)
        Plugin->>Plugin: session.get(source).initialize(key)
        alt 成功
            Plugin-->>Port: resolve()
            Port->>Bridge: getSdkInfo()
            Bridge-->>Port: { builtin: { version }, external: { version } }
            Port-->>Store: { sdkVersion }
            Store->>Store: sdkVersions[source] = version
        else E_LICENSE_INVALID など
            Plugin-->>Port: reject(message, code)
            Port-->>Store: ScannerError
            Store->>Store: sdkVersions[source] = null, lastError = error
        end
    end
```

- 片方の初期化に失敗しても、ループは続きます（もう片方のカメラは使えます）。
- `sdkVersions[source] === null` のカメラは、画面で開始・探すボタンが押せなくなります。

## 2. 端末カメラで読み取る

```mermaid
sequenceDiagram
    autonumber
    actor U as ユーザー
    participant Page
    participant Store
    participant Port
    participant Bridge
    participant Plugin
    participant Session
    participant A1
    participant SDK1
    participant Events

    U->>Page: 「開始」（builtin を選択中）
    Page->>Store: start()
    Store->>Store: 入力チェック（intervalMs ≥ 100、0 ≤ errorRate ≤ 1）
    Store->>Port: ensurePermission('builtin')
    Port->>Bridge: checkPermissions()
    opt camera が granted でない
        Port->>Bridge: requestPermissions({ permissions: ['camera'] })
        Bridge-->>U: カメラ権限のダイアログ
    end
    Port-->>Store: true
    Store->>Port: start('builtin', { intervalMs, errorRate })
    Port->>Bridge: startScan({ source: 'builtin', intervalMs, errorRate })
    Bridge->>Plugin: startScan(call)（プラグインのスレッド）
    Plugin->>Plugin: getPermissionState("camera") == GRANTED を確認
    Plugin->>Plugin: ScanRequest.of(intervalMs, errorRate, null)
    Plugin->>Session: start("builtin", request)（synchronized）
    Session->>Session: get("builtin") → A1
    Session->>Session: A2.isScanning() なら A2.stop()（→ 5 を参照）
    Session->>A1: start(request)
    A1->>A1: new ScanConfig(intervalMs, errorRate)
    A1->>SDK1: startScan(config, ScanListener)
    SDK1->>A1: onStateChanged(SCANNING)
    A1->>Events: onStateChange("builtin", "scanning")
    Events->>Bridge: notifyListeners("scanStateChange")
    Bridge->>Store: state = scanning, activeSource = builtin
    Plugin-->>Port: resolve()

    Note over SDK1,Page: intervalMs ごと（SDK のスレッド "MockScannerSdk-scan"）
    loop 読み取りのたび
        alt 読めた
            SDK1->>A1: onScanned(ScanResult)
            A1->>A1: ScanResultMapper.toDto（QR_CODE → "qr"、時刻 → ISO 8601 UTC）
            A1->>Events: onResult(dto)
            Events->>Bridge: notifyListeners("scanResult", { value, format, scannedAt, source })
            Bridge->>Port: リスナー（WebView の JS スレッド）
            Port->>Store: ScanItemInput（scannedAt: Date）
            Store->>Page: results の先頭に追加（最大 100 件）
        else 一時的に読めなかった（errorRate の確率）
            SDK1->>A1: onError(ScanError)
            A1->>Events: onError("builtin", "E_SENSOR_TIMEOUT", message)
            Events->>Bridge: notifyListeners("scanError")
            Bridge->>Store: lastError = { code, message }（読み取りは続く）
        end
    end
```

## 3. 外部カメラを探して接続する

```mermaid
sequenceDiagram
    autonumber
    actor U as ユーザー
    participant Store
    participant Port
    participant Bridge
    participant Plugin
    participant A2
    participant SDK2
    participant Events

    U->>Store: 「探す」→ discover()
    Store->>Port: ensurePermission('external')（bluetooth）
    Store->>Store: devices = []、discovering = true
    Store->>Port: startDiscovery()
    Port->>Bridge: startDiscovery()
    Bridge->>Plugin: startDiscovery(call)
    Plugin->>Plugin: requireBluetooth(call)（未許可なら PERMISSION_DENIED）
    Plugin->>A2: startDiscovery()
    A2->>SDK2: startDiscovery(DiscoveryListener)
    Plugin-->>Port: resolve()
    loop 1 台見つかるたび（SDK のスレッド）
        SDK2->>A2: onDeviceFound(BleDevice)
        A2->>Events: onDeviceFound(BleResultMapper.toDto(device))
        Events->>Bridge: notifyListeners("deviceFound", { deviceId, name, rssi })
        Bridge->>Store: devices に追加（同じ id は追加しない）
    end
    SDK2->>A2: onDiscoveryFinished()
    A2->>Events: onDiscoveryFinished()
    Events->>Bridge: notifyListeners("discoveryFinish")
    Bridge->>Store: discovering = false

    U->>Store: 一覧から選ぶ → connect(deviceId)
    Store->>Port: ensurePermission('external')
    opt まだ探している
        Store->>Port: stopDiscovery()
    end
    Store->>Port: connect(deviceId)
    Port->>Bridge: connect({ deviceId })
    Bridge->>Plugin: connect(call)
    Plugin->>Plugin: requireBluetooth(call)
    Plugin->>A2: connect(deviceId)
    A2->>A2: 空なら E_INVALID_ARGUMENT
    A2->>SDK2: connect(deviceId, LinkListener)
    Plugin-->>Port: resolve()（つなぎに行き始めた時点）
    SDK2->>A2: onLinkStateChanged(CONNECTING)
    A2->>Events: onConnectionStateChange("connecting", deviceId, null)
    Events->>Bridge: notifyListeners("connectionStateChange")
    Bridge->>Store: connection = { connecting, deviceId }
    SDK2->>A2: onLinkStateChanged(CONNECTED)（数百ミリ秒〜数秒後）
    A2->>Events: onConnectionStateChange("connected", deviceId, null)
    Events->>Bridge: notifyListeners("connectionStateChange")
    Bridge->>Store: connection = { connected, deviceId }
```

- `connect()` の Promise は接続の完了を待ちません。つながったかどうかは `connectionStateChange` で判断します。
- `onLinkStateChanged(DISCONNECTED)` はアダプターで捨て、理由付きの `onDisconnected` だけを JS に送ります（7 を参照）。

## 4. 外部カメラで読み取る

```mermaid
sequenceDiagram
    autonumber
    participant Store
    participant Port
    participant Bridge
    participant Plugin
    participant Session
    participant A2
    participant SDK2
    participant Events

    Store->>Port: ensurePermission('external') → start('external', options)
    Port->>Bridge: startScan({ source: 'external', intervalMs, errorRate })
    Bridge->>Plugin: startScan(call)
    Plugin->>Plugin: getPermissionState("bluetooth") == GRANTED を確認
    Plugin->>Session: start("external", request)
    Session->>Session: A1.isScanning() なら A1.stop()
    Session->>A2: start(request)
    A2->>A2: new TriggerSettings(intervalMs, errorRate, linkLossRate)
    A2->>SDK2: startTrigger(settings, TriggerListener)
    alt 未接続
        SDK2-->>A2: BleCameraException("NOT_CONNECTED")
        A2-->>Plugin: SourceAdapterException("E_NOT_CONNECTED")
        Plugin-->>Port: reject(message, "E_NOT_CONNECTED")
    else 接続済み
        SDK2->>A2: onTriggerActive(true)
        A2->>Events: onStateChange("external", "scanning")
        Events->>Bridge: notifyListeners("scanStateChange")
        Plugin-->>Port: resolve()
        loop intervalMs ごと（SDK のスレッド）
            SDK2->>A2: onDecoded(DecodedData) または onDecodeFailed("DECODE_TIMEOUT")
            A2->>Events: onResult(dto, deviceId 付き) / onError("external", "E_SENSOR_TIMEOUT", …)
            Events->>Bridge: notifyListeners("scanResult" / "scanError")
        end
    end
```

## 5. カメラを切り替える（排他）

外部カメラで読み取り中に、端末カメラで「開始」した場合。

```mermaid
sequenceDiagram
    autonumber
    participant Store
    participant Plugin
    participant Session
    participant A1
    participant A2
    participant SDK2
    participant Events

    Store->>Plugin: startScan({ source: 'builtin' })
    Plugin->>Session: start("builtin", request)（synchronized）
    Session->>Session: get("builtin")（不正な名前なら、何も止めずに E_INVALID_SOURCE）
    Session->>A2: isScanning() → true
    Session->>A2: stop()
    A2->>SDK2: stopTrigger()
    SDK2->>A2: onTriggerActive(false)
    A2->>Events: onStateChange("external", "stopped")
    Events-->>Store: scanStateChange(external, stopped)<br/>（activeSource == external なので state = stopped）
    Session->>A1: start(request)
    A1->>Events: onStateChange("builtin", "scanning")（SDK1 から）
    Events-->>Store: scanStateChange(builtin, scanning)<br/>state = scanning, activeSource = builtin
    Plugin-->>Store: resolve()
```

- 外部カメラの **接続は切りません**（読み取りだけ止めます）。
- Store の `onStateChange` は「scanning なら必ず反映」「stopped は今の activeSource のものだけ反映」という規則で、この順番を前提にしています。

## 6. 止める・切断する

```mermaid
sequenceDiagram
    autonumber
    participant Store
    participant Plugin
    participant Session
    participant A1
    participant A2
    participant SDK2
    participant Events

    Note over Store,Events: stopScan（どちらのカメラでも止める。接続は保つ）
    Store->>Plugin: stopScan()
    Plugin->>Session: stop()
    Session->>A1: stop()（止まっていれば何もしない）
    Session->>A2: stop() → SDK2.stopTrigger()
    SDK2->>A2: onTriggerActive(false)（読み取り中だった場合だけ）
    A2->>Events: onStateChange("external", "stopped")
    Plugin-->>Store: resolve()

    Note over Store,Events: disconnect（読み取り中なら先に止まる）
    Store->>Plugin: disconnect()
    Plugin->>A2: disconnect()（Session を通さない）
    A2->>SDK2: disconnect()
    SDK2->>A2: onTriggerActive(false)（読み取り中だった場合）
    A2->>Events: onStateChange("external", "stopped")
    SDK2->>A2: onDisconnected(address, REQUESTED)
    A2->>Events: onConnectionStateChange("disconnected", address, "requested")
    Events-->>Store: connection = { disconnected, null }
    Plugin-->>Store: resolve()
```

## 7. 電波切れ（読み取り中）

```mermaid
sequenceDiagram
    autonumber
    participant SDK2
    participant A2
    participant Events
    participant Store
    participant Page

    Note over SDK2: 読み取り中に電波が切れた（ダミーでは linkLossRate の確率）
    SDK2->>A2: onTriggerActive(false)
    A2->>Events: onStateChange("external", "stopped")
    Events-->>Store: state = stopped, activeSource = null
    SDK2->>A2: onDisconnected(address, LINK_LOST)
    A2->>Events: onConnectionStateChange("disconnected", address, "linkLost")
    Events-->>Store: connection = { disconnected, null }<br/>lastError = LINK_LOST
    Store->>Page: エラー表示（つなぎ直しは利用者が操作）
```

自動でつなぎ直す処理は入れていません（つなぎ直すかどうかは画面側が決めます）。

## 8. アプリが裏に回る・終わる

```mermaid
sequenceDiagram
    autonumber
    participant OS as Android
    participant Plugin
    participant Session
    participant A1
    participant A2
    participant SDK2

    Note over OS,SDK2: onPause（別のアプリへ切り替え・画面オフ）
    OS->>Plugin: handleOnPause()
    Plugin->>Session: pause()
    Session->>A1: pause() → stop()
    Session->>A2: pause()
    A2->>SDK2: stopTrigger()
    A2->>SDK2: stopDiscovery()
    Note right of SDK2: BLE 接続は保つ<br/>（前面に戻っても自動では再開しない）

    Note over OS,SDK2: onDestroy（アプリの終了）
    OS->>Plugin: handleOnDestroy()
    Plugin->>Session: close()
    Session->>A1: close() → stop()
    Session->>A2: close()
    A2->>SDK2: stopDiscovery()
    A2->>SDK2: disconnect()（読み取り中なら先に止まる）
```

止めた結果は `scanStateChange(stopped)` で JS に届くので、画面の表示もずれません。

## 9. 失敗するとき

```mermaid
sequenceDiagram
    autonumber
    participant Port
    participant Plugin
    participant Session
    participant A1

    Note over Port,A1: 権限がない（画面の確認をすり抜けた場合でも止める）
    Port->>Plugin: startScan({ source: 'external' })
    Plugin->>Plugin: getPermissionState("bluetooth") != GRANTED
    Plugin-->>Port: reject("Bluetooth の許可がありません", "PERMISSION_DENIED")

    Note over Port,A1: 不正な source
    Port->>Plugin: startScan({ source: 'foo' })
    Plugin->>Plugin: camera の権限を確認（OK とする）
    Plugin->>Session: start("foo", request)
    Session-->>Plugin: SourceAdapterException("E_INVALID_SOURCE")（何も止めない）
    Plugin-->>Port: reject(message, "E_INVALID_SOURCE")

    Note over Port,A1: すでに読み取り中（WebView の再読み込み後など）
    Port->>Plugin: startScan({ source: 'builtin' })
    Plugin->>Session: start("builtin", request)
    Session->>A1: start(request)
    A1-->>Plugin: SourceAdapterException("E_ALREADY_SCANNING")
    Plugin-->>Port: reject(message, "E_ALREADY_SCANNING")
    Note over Port: Store は「すでに読み取り中」として<br/>state = scanning に合わせる（エラー表示はしない）
```
