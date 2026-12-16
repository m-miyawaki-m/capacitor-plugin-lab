# 16. 詳細設計書（クラス仕様・インターフェース・状態遷移）

> 2026-12-16 作成。`main`（PR #5・#6 をマージした後）の実装に合わせています。
> 処理の流れ（シーケンス図）は [15-sequence-diagrams.md](15-sequence-diagrams.md) にあります。

## 0. 概要

| 項目 | 内容 |
|---|---|
| 対象 | Capacitor プラグイン `capacitor-mock-scanner`（Java・TypeScript）と、それを使う `app` の scanner 機能 |
| 前提 | Capacitor 8.7.1、Android 13（API 33）以上だけ、iOS なし。カメラは 2 つ（端末カメラ・外部 BLE カメラ）で、同時には使わない |
| この文書に書くこと | クラスの責務と関係、公開メソッドの仕様、JS との約束（メソッド・イベント・エラーコード）、状態遷移、スレッドと排他、値の変換 |
| この文書に書かないこと | 1 メソッドごとの細かな説明（→ Javadoc / TSDoc）、処理の順番（→ 15）、2 カメラにした理由（→ 12） |

### Javadoc とこの文書の分担

結論: **この文書（手書き Markdown）を設計の正本にし、Javadoc は「メソッド単位の参照用」として生成して使う**のがよいと考えます。

| | Javadoc / TypeDoc から生成 | 手書きの詳細設計書（この文書） |
|---|---|---|
| 得意なこと | メソッドの引数・戻り値・例外の一覧。コードと常に一致する | クラスをまたぐ規則（排他、イベントの順番、状態遷移）、JS と Java の対応、設計の理由 |
| 苦手なこと | 「2 つのクラスの関係」「イベントがどの順で届くか」は書けない。Java と TS が別の出力になる | コードを変えたときに直し忘れると古くなる |
| 図 | クラスの一覧だけ（関係図は出ない） | Mermaid のクラス図・状態遷移図を GitHub 上でそのまま表示できる |
| このリポジトリでの状態 | Java のコメントはかなり書かれている。試しに生成したところ **エラー 0 件、警告 94 件**（getter の説明と `@param` / `@return` の抜けがほとんど） | この文書で新しく作成 |

古くならないように、次のように分けます。

- **メソッド 1 つの中で閉じる話**（引数の意味、投げる例外）は Javadoc / TSDoc に書く。この文書には要点の表だけを置く。
- **クラスをまたぐ話**（排他、イベントの順番、エラーコードの対応、状態遷移）はこの文書に書く。コードのコメントからはここへリンクする。
- JS との約束（メソッド名・イベント名・エラーコード）を変える PR では、`definitions.ts`・`web.ts`・`MockScannerPlugin.java` と一緒に、この文書の 4 章も直す。

Javadoc の HTML を手元で作る方法は [付録 A](#付録-a-javadoc--typedoc-の生成方法) にあります。

---

## 1. 構成

### 1.1 モジュール

| モジュール | パッケージ / 場所 | 中身 |
|---|---|---|
| `sdk/` | `com.example.mockscanner.sdk` | 端末カメラのダミー SDK（`MockScannerSdk`）。jar または aar で配る |
| `sdk-ble/` | `com.example.mockble.sdk` | 外部 BLE カメラのダミー SDK（`MockBleCameraSdk`）。jar で配る |
| `plugin/android/` | `com.example.mockscanner.plugin` | プラグインの Java 側（13 クラス） |
| `plugin/src/` | `capacitor-mock-scanner` | プラグインの JS 側（`definitions.ts`・`index.ts`・`web.ts`） |
| `app/src/` | — | Vue アプリ（ドメイン・インフラ・store・画面） |

### 1.2 クラス図（プラグインの Java 側）

```mermaid
classDiagram
    direction TB
    class Plugin {
        <<Capacitor>>
    }
    class MockScannerPlugin {
        -ScannerSession session
        -BuiltinScannerAdapter builtin
        -BleScannerAdapter external
        +load()
        +getSdkInfo(PluginCall)
        +initialize(PluginCall)
        +startScan(PluginCall)
        +stopScan(PluginCall)
        +startDiscovery(PluginCall)
        +stopDiscovery(PluginCall)
        +connect(PluginCall)
        +disconnect(PluginCall)
        +getConnection(PluginCall)
        #handleOnPause()
        #handleOnDestroy()
    }
    class ScannerSession {
        -List~ScannerSourceAdapter~ adapters
        +get(String source) ScannerSourceAdapter
        +all() List
        +start(String source, ScanRequest)
        +stop()
        +activeSource() String
        +pause()
        +close()
    }
    class ScannerSourceAdapter {
        <<interface>>
        +source() String
        +getVersion() String
        +initialize(String licenseKey)
        +start(ScanRequest)
        +stop()
        +isScanning() boolean
        +pause()
        +close()
    }
    class BuiltinScannerAdapter {
        -MockScannerSdk sdk
        -ScannerEvents events
    }
    class BleScannerAdapter {
        -MockBleCameraSdk sdk
        -ScannerEvents events
        +startDiscovery()
        +stopDiscovery()
        +connect(String deviceId)
        +disconnect()
        +isConnected() boolean
        +getConnectedDeviceId() String
        +getConnectionState() String
    }
    class ScannerEvents {
        <<interface>>
        +onResult(ScanResultDto)
        +onError(source, code, message)
        +onStateChange(source, state)
        +onDeviceFound(DeviceDto)
        +onDiscoveryFinished()
        +onConnectionStateChange(state, deviceId, reason)
    }
    class ScanResultMapper {
        <<utility>>
    }
    class BleResultMapper {
        <<utility>>
    }
    class ScanRequest {
        <<value>>
    }
    class ScanResultDto {
        <<value>>
    }
    class DeviceDto {
        <<value>>
    }
    class SourceAdapterException {
        +getCode() String
    }
    class MockScannerSdk {
        <<sdk>>
    }
    class MockBleCameraSdk {
        <<sdk>>
    }

    Plugin <|-- MockScannerPlugin
    MockScannerPlugin *-- ScannerSession
    MockScannerPlugin ..> ScannerEvents : 無名クラスで実装
    MockScannerPlugin --> BleScannerAdapter : 探す・接続は直接呼ぶ
    ScannerSession o-- "2" ScannerSourceAdapter
    ScannerSourceAdapter <|.. BuiltinScannerAdapter
    ScannerSourceAdapter <|.. BleScannerAdapter
    BuiltinScannerAdapter --> MockScannerSdk
    BuiltinScannerAdapter --> ScannerEvents
    BuiltinScannerAdapter ..> ScanResultMapper
    BleScannerAdapter --> MockBleCameraSdk
    BleScannerAdapter --> ScannerEvents
    BleScannerAdapter ..> BleResultMapper
    BleResultMapper ..> ScanResultMapper : toIso8601Utc
    ScanResultMapper ..> ScanResultDto
    BleResultMapper ..> ScanResultDto
    BleResultMapper ..> DeviceDto
    ScannerSourceAdapter ..> ScanRequest
    ScannerSourceAdapter ..> SourceAdapterException
```

依存の約束:

- Capacitor（`PluginCall`・`JSObject` など）を import してよいのは `MockScannerPlugin` だけ。
- SDK のクラスを import してよいのは、そのカメラのアダプターとマッパーだけ（`MockScannerPlugin` は `load()` で `new` する 2 行だけ）。
- そのため `MockScannerPlugin` 以外は、端末なしの JUnit でテストできる（`ScannerSessionTest`・`BuiltinScannerAdapterTest`・`BleScannerAdapterTest`・2 つのマッパーのテスト）。

### 1.3 クラス図（JS・アプリ側）

```mermaid
classDiagram
    direction LR
    class MockScannerPlugin_TS["MockScannerPlugin (definitions.ts)"] {
        <<interface>>
    }
    class MockScannerWeb {
        web.ts（ブラウザ用のダミー）
    }
    class ScannerPort {
        <<interface>>
        domain/scanner.ts
    }
    class CapacitorScannerPort["createCapacitorScannerPort()"] {
        infrastructure/capacitorScannerAdapter.ts
    }
    class ScannerStore["useScannerStore (Pinia)"] {
        stores/scanner.ts
    }
    class ScannerPage["ScannerPage.vue ほか"]

    MockScannerPlugin_TS <|.. MockScannerWeb
    ScannerPort <|.. CapacitorScannerPort
    CapacitorScannerPort --> MockScannerPlugin_TS : registerPlugin('MockScanner')
    ScannerStore --> ScannerPort : composition.ts で差し込む
    ScannerPage --> ScannerStore
```

---

## 2. クラス仕様（プラグインの Java 側）

### 2.1 `MockScannerPlugin`

| 項目 | 内容 |
|---|---|
| 種別 | `public class`、`com.getcapacitor.Plugin` を継承。`@CapacitorPlugin(name = "MockScanner")` |
| 責務 | ① JS からの呼び出しを受けて結果を返す ② `ScannerEvents` で届いたものを `JSObject` に詰めて `notifyListeners` で送る ③ 権限の最終確認 ④ Android のライフサイクルに合わせて止める・片付ける ⑤ SDK とアダプターを組み立てる（`load()`） |
| 書かないこと | SDK の呼び方・SDK の型（→ アダプター・マッパー）、排他の規則（→ `ScannerSession`） |
| 権限 | エイリアス `camera` = `CAMERA`、`bluetooth` = `BLUETOOTH_SCAN` + `BLUETOOTH_CONNECT`（両方許可で granted） |
| スレッド | `@PluginMethod` は Capacitor のプラグイン用スレッド。イベントは SDK のスレッドから届き、そのまま `notifyListeners` を呼ぶ |

| メソッド | 入力（PluginCall のキー） | 成功時 | 失敗時（code） | 処理 |
|---|---|---|---|---|
| `load()` | — | — | — | `ScannerEvents` の無名クラスを作り、`BuiltinScannerAdapter`・`BleScannerAdapter`・`ScannerSession` を組み立てる。起動時に 1 回だけ |
| `getSdkInfo` | — | `{ builtin: { version }, external: { version } }` | — | 初期化の前でも返す |
| `initialize` | `source`, `licenseKey` | resolve | `E_INVALID_SOURCE`, `E_LICENSE_INVALID` | `session.get(source).initialize(licenseKey)` |
| `startScan` | `source`, `intervalMs?`, `errorRate?`, `linkLossRate?` | resolve（読み取りを始めた時点） | `PERMISSION_DENIED`, `E_INVALID_SOURCE`, `E_NOT_INITIALIZED`, `E_ALREADY_SCANNING`, `E_INVALID_ARGUMENT`, `E_NOT_CONNECTED` | source に合った権限を確認 → `ScanRequest.of(...)` → `session.start(source, request)` |
| `stopScan` | — | resolve | — | `session.stop()`。読み取っていなければ何もしない。接続は切らない |
| `startDiscovery` | — | resolve | `PERMISSION_DENIED`, `E_NOT_INITIALIZED` | bluetooth を確認 → `external.startDiscovery()` |
| `stopDiscovery` | — | resolve | — | `external.stopDiscovery()` |
| `connect` | `deviceId` | resolve（つなぎに行き始めた時点） | `PERMISSION_DENIED`, `E_INVALID_ARGUMENT`, `E_NOT_INITIALIZED`, `E_DEVICE_NOT_FOUND`, `E_ALREADY_CONNECTED` | bluetooth を確認 → `external.connect(deviceId)` |
| `disconnect` | — | resolve | — | `external.disconnect()`。読み取り中なら SDK が先に止める |
| `getConnection` | — | `{ state, deviceId? }` | — | WebView の再読み込み後に画面を合わせるため |
| `handleOnPause()` | — | — | — | `session.pause()` |
| `handleOnDestroy()` | — | — | — | `session.close()` |

### 2.2 `ScannerSession`

| 項目 | 内容 |
|---|---|
| 種別 | `public final class`。Capacitor・SDK に依存しない |
| 責務 | 複数のアダプターをまとめ、**読み取るカメラは常に 1 つ**を守る |
| 状態 | 変更できないアダプターのリスト（`Collections.unmodifiableList`） |
| スレッド | `start` / `stop` / `activeSource` / `pause` / `close` は `synchronized`。SDK のコールバックはこのクラスを呼ばないので、デッドロックは起きない |
| テスト | `ScannerSessionTest` |

| メソッド | 仕様 |
|---|---|
| `get(source)` | source 名からアダプターを返す。知らない名前・null は `E_INVALID_SOURCE` |
| `all()` | 全アダプター（変更不可） |
| `start(source, request)` | ① `get(source)`（不正なら何も止めずに失敗）② 他に読み取り中のアダプターがあれば `stop()` ③ 対象の `start(request)`。対象自身が読み取り中なら、アダプターが `E_ALREADY_SCANNING` を投げる（止めて始め直さない） |
| `stop()` | 全アダプターの `stop()` |
| `activeSource()` | 読み取り中のアダプターの source。なければ null |
| `pause()` / `close()` | 全アダプターの `pause()` / `close()` |

### 2.3 `ScannerSourceAdapter`（インターフェース）

1 つのカメラ SDK を包むアダプターの共通の形です。実装は `BuiltinScannerAdapter`（adapter1）と `BleScannerAdapter`（adapter2）です。

| メソッド | 仕様 |
|---|---|
| `source()` | `"builtin"` / `"external"`（`ScannerSource` の定数。JS の source と同じ値） |
| `getVersion()` | SDK の版。初期化の前でも返す |
| `initialize(licenseKey)` | SDK を初期化。失敗は `SourceAdapterException` |
| `start(request)` | 読み取り開始。成功すると SDK から scanning が届き、その後は結果が届き続ける |
| `stop()` | 読み取りを止める。**何度呼んでも安全**（止まっていれば何もしない） |
| `isScanning()` | 読み取り中か（SDK に問い合わせる） |
| `pause()` | onPause 用。読み取りを止める。外部カメラは接続を保つ |
| `close()` | onDestroy 用。読み取りを止め、外部カメラなら切断する |

実装の約束:

1. Capacitor に依存しない。
2. SDK の例外は `SourceAdapterException` に直して投げる（SDK の型を外に出さない）。
3. 結果・状態は `ScannerEvents` で知らせる。値の形（形式名・エラーコード）は 2 つのアダプターでそろえる。
4. 状態の変化（scanning / stopped）は **SDK から届いたものだけ**を送る。アダプターが推測して送らない。

### 2.4 `BuiltinScannerAdapter`（adapter1・端末カメラ）

| 項目 | 内容 |
|---|---|
| 種別 | `public final class implements ScannerSourceAdapter` |
| 依存 | `MockScannerSdk`、`ScannerEvents`、`ScanResultMapper` |
| ライセンスキー | `MOCK-` で始まる |
| テスト | `BuiltinScannerAdapterTest` |

| メソッド | 処理 |
|---|---|
| `initialize` | `sdk.initialize(key)`。`ScannerException` は code を変えずに `SourceAdapterException` へ |
| `start` | `new ScanConfig(intervalMs, errorRate)`（範囲外は `IllegalArgumentException` → `E_INVALID_ARGUMENT`）→ `sdk.startScan(config, ScanListener)`。`linkLossRate` は使わない |
| `ScanListener.onScanned` | `events.onResult(ScanResultMapper.toDto(result))` |
| `ScanListener.onError` | `events.onError("builtin", code, message)` |
| `ScanListener.onStateChanged` | `events.onStateChange("builtin", ScanResultMapper.toStateName(state))` |
| `stop` / `pause` / `close` | どれも `sdk.stopScan()`（端末カメラには切断がない） |
| `isScanning` | `sdk.isScanning()` |

### 2.5 `BleScannerAdapter`（adapter2・外部 BLE カメラ）

| 項目 | 内容 |
|---|---|
| 種別 | `public final class implements ScannerSourceAdapter`。共通の形に加えて、探す・接続のメソッドを持つ |
| 依存 | `MockBleCameraSdk`、`ScannerEvents`、`BleResultMapper` |
| ライセンスキー | `BLE-` で始まる |
| 状態 | 接続の状態（disconnected / connecting / connected）と読み取りの状態（idle / scanning / stopped）の 2 つ。読み取りは接続中だけできる |
| テスト | `BleScannerAdapterTest` |

| メソッド | 処理 | 例外（code） |
|---|---|---|
| `initialize` | `sdk.initialize(key)` | `E_LICENSE_INVALID` |
| `startDiscovery` | `sdk.startDiscovery(DiscoveryListener)`。見つかるたびに `onDeviceFound`、終わると `onDiscoveryFinished` | `E_NOT_INITIALIZED` |
| `stopDiscovery` | `sdk.stopDiscovery()` | — |
| `connect(deviceId)` | 空なら弾く → `sdk.connect(deviceId, LinkListener)`。CONNECTING / CONNECTED は `onLinkStateChanged` から、切断は `onDisconnected` から理由付きで送る（`onLinkStateChanged(DISCONNECTED)` は捨てる） | `E_INVALID_ARGUMENT`, `E_NOT_INITIALIZED`, `E_DEVICE_NOT_FOUND`, `E_ALREADY_CONNECTED` |
| `disconnect` | `sdk.disconnect()`。読み取り中なら SDK が stopped → disconnected の順で知らせる | — |
| `isConnected` | `getLinkState() == CONNECTED`（connecting は false） | — |
| `getConnectedDeviceId` | 接続中（または接続しに行っている）アドレス。なければ null | — |
| `getConnectionState` | `BleResultMapper.toConnectionStateName(sdk.getLinkState())` | — |
| `start` | `new TriggerSettings(intervalMs, errorRate, linkLossRate)` → `sdk.startTrigger(settings, TriggerListener)` | `E_INVALID_ARGUMENT`, `E_NOT_INITIALIZED`, `E_NOT_CONNECTED`, `E_ALREADY_SCANNING` |
| `stop` | `sdk.stopTrigger()`。接続は切らない | — |
| `isScanning` | `sdk.isTriggerActive()` | — |
| `pause` | `stopTrigger()` と `stopDiscovery()`。**接続は保つ** | — |
| `close` | `stopDiscovery()` と `disconnect()` | — |

### 2.6 `ScannerEvents`（インターフェース）

アダプターからプラグイン本体へイベントを知らせる口です。本番では `MockScannerPlugin.load()` の無名クラスが、テストでは `RecordingEvents` が実装します。どのスレッドから呼んでもよく、値は JS に出す形に変換済みであることが前提です。

| メソッド | JS のイベント | 呼ぶアダプター |
|---|---|---|
| `onResult(ScanResultDto)` | `scanResult` | 両方 |
| `onError(source, code, message)` | `scanError` | 両方 |
| `onStateChange(source, state)` | `scanStateChange` | 両方 |
| `onDeviceFound(DeviceDto)` | `deviceFound` | 外部だけ |
| `onDiscoveryFinished()` | `discoveryFinish` | 外部だけ |
| `onConnectionStateChange(state, deviceId, reason)` | `connectionStateChange` | 外部だけ |

### 2.7 マッパー

| クラス | メソッド | 変換 |
|---|---|---|
| `ScanResultMapper` | `toDto(ScanResult)` | → `ScanResultDto(rawValue, format, ISO 時刻, "builtin", null)` |
| | `toFormatName(BarcodeFormat)` | `QR_CODE` → `qr`、`EAN_13` → `ean13`、`CODE_128` → `code128` |
| | `toStateName(ScannerState)` | `IDLE` / `SCANNING` / `STOPPED` → `idle` / `scanning` / `stopped` |
| | `toIso8601Utc(long)` | `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'`（UTC）。`SimpleDateFormat` はスレッド安全でないので毎回作る |
| `BleResultMapper` | `toDto(DecodedData)` | → `ScanResultDto(text, format, ISO 時刻, "external", deviceAddress)` |
| | `toDto(BleDevice)` | → `DeviceDto(address, name, rssi)` |
| | `toFormatName(Symbology)` | `QR` → `qr`、`EAN13` → `ean13`、`CODE128` → `code128`、`DATA_MATRIX` → `datamatrix` |
| | `toConnectionStateName(LinkState)` | `DISCONNECTED` / `CONNECTING` / `CONNECTED` → 小文字 |
| | `toReasonName(DisconnectReason)` | `REQUESTED` → `requested`、`LINK_LOST` → `linkLost` |
| | `toErrorCode(String)` | 4.3 の表のとおり。知らない理由は `E_UNKNOWN` |

知らない enum の値は `IllegalArgumentException` にします（SDK の版が上がって値が増えたときに、黙って間違った値を JS に出さないため）。

### 2.8 値のクラス・定数・例外

| クラス | 項目 | 仕様 |
|---|---|---|
| `ScanRequest` | `intervalMs`（long）, `errorRate`（double）, `linkLossRate`（double） | 不変。`of(Double, Double, Double)` は null を既定値（1000 / 0.1 / 0.0）にする。範囲の検証は SDK の設定クラスに任せる |
| `ScanResultDto` | `value`, `format`, `scannedAt`, `source`, `deviceId` | 不変。`deviceId` は外部カメラのときだけ（端末カメラは null で、JS へはキーごと省く） |
| `DeviceDto` | `deviceId`, `name`, `rssi`（int） | 不変 |
| `ScannerSource` | `BUILTIN = "builtin"`, `EXTERNAL = "external"` | 定数だけ（インスタンス化しない） |
| `SourceAdapterException` | `code`, `message` | checked 例外。`code` がそのまま `call.reject(message, code)` の code になる |

---

## 3. クラス仕様（JS・アプリ側）

| ファイル | 種別 | 責務 |
|---|---|---|
| `plugin/src/definitions.ts` | 型定義 | JS から見た API の契約（4 章の内容）。Java と一致させる |
| `plugin/src/index.ts` | 登録 | `registerPlugin<MockScannerPlugin>('MockScanner', { web: … })` |
| `plugin/src/web.ts` | `class MockScannerWeb extends WebPlugin` | ブラウザ用のダミー実装。`setInterval` / `setTimeout` でネイティブと同じイベントを同じ順で流す。権限は常に granted |
| `app/src/domain/scanner.ts` | 型と `ScannerPort` | アプリ内の型（`ScanItem` の `scannedAt` は `Date`）と、プラグインを隠すポート |
| `app/src/infrastructure/capacitorScannerAdapter.ts` | `createCapacitorScannerPort()` | `ScannerPort` をプラグインで実装。`deviceId` → `id` など名前を直す。エラーを `ScannerError` の形に直す。権限は必要な分だけ求める |
| `app/src/composition.ts` | 組み立て | `defineScannerStore(createCapacitorScannerPort())` |
| `app/src/stores/scanner.ts` | Pinia store | 画面の状態。入力チェック、結果の上限 100 件、エラーの表示 |

### 3.1 `ScannerPort`

| メソッド | 仕様 |
|---|---|
| `initialize(source, key)` | 初期化して `{ sdkVersion }` を返す |
| `ensurePermission(source)` | `checkPermissions` で確認し、未許可ならそのカメラの権限だけ `requestPermissions`。許可されたら true |
| `start(source, options)` / `stop()` | 読み取りの開始・停止 |
| `startDiscovery()` / `stopDiscovery()` / `connect(id)` / `disconnect()` | 外部カメラの操作 |
| `onResult` / `onError` / `onStateChange` / `onDeviceFound` / `onDiscoveryFinish` / `onConnectionChange` | イベントの受け口 |
| `dispose()` | `removeAllListeners()` |

### 3.2 scanner store の状態

| 状態 | 型 | 意味 |
|---|---|---|
| `state` | `'idle' \| 'scanning' \| 'stopped'` | 読み取りの状態 |
| `activeSource` | `ScannerSource \| null` | 読み取り中のカメラ |
| `selectedSource` | `ScannerSource` | 画面で選んでいるカメラ（既定は builtin） |
| `sdkVersions` | `Record<ScannerSource, string \| null>` | null は初期化失敗（そのカメラは使えない） |
| `results` | `ScanItem[]` | 新しい順、最大 100 件 |
| `lastError` | `ScannerError \| null` | 画面に出すエラー |
| `permissionDenied` | boolean | 権限がなかった |
| `options` | `{ intervalMs, errorRate }` | 既定 1000 / 0.1 |
| `devices` / `discovering` / `connection` | — | 外部カメラの一覧・探し中・接続状態 |
| `starting` | boolean | 開始処理の途中（連打防止） |
| `canStart`（computed） | boolean | SDK が使える、選んだカメラで読み取り中でない、開始処理中でない、外部なら接続済み |

`onStateChange` の反映規則: scanning は必ず反映し、`activeSource` を更新する。stopped は `activeSource` が null か同じカメラのときだけ反映する（切り替え時に届く「前のカメラの stopped」で画面が止まって見えないようにするため）。

---

## 4. 外部インターフェース仕様（JS ⇄ ネイティブ）

### 4.1 メソッド

| JS のメソッド | 引数 | 戻り値 | 対象 |
|---|---|---|---|
| `getSdkInfo()` | — | `SdkInfo` | 共通 |
| `initialize(options)` | `{ source, licenseKey }` | void | 共通 |
| `startScan(options)` | `{ source, intervalMs?, errorRate?, linkLossRate? }` | void | 共通 |
| `stopScan()` | — | void | 共通 |
| `startDiscovery()` / `stopDiscovery()` | — | void | 外部 |
| `connect(options)` | `{ deviceId }` | void | 外部 |
| `disconnect()` | — | void | 外部 |
| `getConnection()` | — | `{ state, deviceId? }` | 外部 |
| `checkPermissions()` / `requestPermissions(options?)` | `{ permissions?: ('camera' \| 'bluetooth')[] }` | `{ camera, bluetooth }` | 共通（Capacitor の基底クラス） |

### 4.2 イベント

| イベント名 | 中身 | いつ |
|---|---|---|
| `scanResult` | `{ value, format, scannedAt, source, deviceId? }` | 1 件読めるたび |
| `scanError` | `{ source, code, message }` | 一時的に読めなかった（読み取りは続く） |
| `scanStateChange` | `{ source, state }` | scanning / stopped になった |
| `deviceFound` | `{ deviceId, name, rssi }` | 外部カメラが 1 台見つかった |
| `discoveryFinish` | `{}` | 探し終わった |
| `connectionStateChange` | `{ state, deviceId, reason? }` | connecting / connected / disconnected。`reason` は切断のときだけ（`requested` / `linkLost`） |

順番の保証:

- カメラの切り替え: 前のカメラの `stopped` → 次のカメラの `scanning`。
- 読み取り中の切断・電波切れ: `scanStateChange(stopped)` → `connectionStateChange(disconnected)`。
- 接続: `connecting` → `connected`（または `disconnected`）。

### 4.3 エラーコード

| code | 意味 | 出す場所 | 外部 SDK の理由 |
|---|---|---|---|
| `PERMISSION_DENIED` | 権限がない | `MockScannerPlugin` | — |
| `E_INVALID_SOURCE` | source が builtin / external でない | `ScannerSession.get` | — |
| `E_LICENSE_INVALID` | ライセンスキーが不正 | 両 SDK | `LICENSE_INVALID` |
| `E_NOT_INITIALIZED` | 初期化していない | 両 SDK | `NOT_INITIALIZED` |
| `E_ALREADY_SCANNING` | すでに読み取り中 | 両 SDK | `BUSY` |
| `E_INVALID_ARGUMENT` | オプションが範囲外、deviceId が空 | アダプター | — |
| `E_NOT_CONNECTED` | 外部カメラにつながっていない | 外部 SDK | `NOT_CONNECTED` |
| `E_ALREADY_CONNECTED` | すでにつながっている・つなぎに行っている | 外部 SDK | `ALREADY_CONNECTED` |
| `E_DEVICE_NOT_FOUND` | 指定のカメラがない | 外部 SDK | `DEVICE_NOT_FOUND` |
| `E_SENSOR_TIMEOUT` | 一時的に読めなかった（`scanError` イベントで届く。reject ではない） | 両 SDK | `DECODE_TIMEOUT` |
| `E_UNKNOWN` | 外部 SDK の知らない理由 | `BleResultMapper` | その他 |
| `E_LINK_LOST` | 電波切れ（**アプリの中だけ**の名前。プラグインは出さない） | scanner store | — |

### 4.4 入力値の範囲

| 項目 | 範囲 | 既定 | 検証する場所 |
|---|---|---|---|
| `intervalMs` | 100 以上 | 1000 | store（画面）と SDK の設定クラス |
| `errorRate` | 0〜1 | 0.1 | store と SDK の設定クラス |
| `linkLossRate` | 0〜1（外部カメラのダミーだけ） | 0.0 | `TriggerSettings` |
| `licenseKey` | 端末カメラは `MOCK-`、外部カメラは `BLE-` で始まる | `.env` | SDK |

---

## 5. 状態遷移

### 5.1 読み取りの状態（カメラごと）

```mermaid
stateDiagram-v2
    [*] --> idle
    idle --> scanning : startScan 成功
    scanning --> stopped : stopScan / 別カメラで startScan / onPause / onDestroy
    scanning --> stopped : 外部のみ - disconnect / 電波切れ
    stopped --> scanning : startScan 成功
    scanning --> scanning : startScan → E_ALREADY_SCANNING（状態は変わらない）
```

### 5.2 外部カメラの接続の状態

```mermaid
stateDiagram-v2
    [*] --> disconnected
    disconnected --> connecting : connect 成功
    connecting --> connected : SDK から CONNECTED
    connecting --> disconnected : disconnect（requested）
    connected --> disconnected : disconnect / onDestroy（requested）
    connected --> disconnected : 電波切れ（linkLost）
    connected --> connected : onPause（接続は保つ）
```

### 5.3 2 つのカメラを合わせた状態（セッション）

```mermaid
stateDiagram-v2
    [*] --> 停止中
    停止中 --> 端末カメラで読み取り中 : start(builtin)
    停止中 --> 外部カメラで読み取り中 : start(external) ※接続済みのとき
    端末カメラで読み取り中 --> 外部カメラで読み取り中 : start(external) 端末を先に止める
    外部カメラで読み取り中 --> 端末カメラで読み取り中 : start(builtin) 外部を先に止める
    端末カメラで読み取り中 --> 停止中 : stop / pause / close
    外部カメラで読み取り中 --> 停止中 : stop / pause / close / disconnect / 電波切れ
```

「両方が読み取り中」の状態はありません（`ScannerSession.start` が先に止めるため）。

---

## 6. スレッドと排他

| 処理 | スレッド | 排他 |
|---|---|---|
| `@PluginMethod` | Capacitor のプラグイン用スレッド | `ScannerSession` のメソッドは `synchronized` |
| `handleOnPause` / `handleOnDestroy` | UI スレッド | 同上（JS からの start と onPause が混ざらない） |
| SDK のコールバック | 各 SDK の内部スレッド | SDK の中で「確認と通知」を同じロックで行い、止めた後に結果が届かないようにしている |
| `notifyListeners` | 呼んだスレッドのまま | 不要（どのスレッドからでもよい） |
| JS のリスナー | WebView の JS スレッド | — |

デッドロックを避ける約束: **SDK のコールバックから `ScannerSession` を呼ばない**。コールバックは `ScannerEvents` を呼ぶだけにする。

---

## 7. ライフサイクル

| 出来事 | ネイティブの動き | JS への通知 |
|---|---|---|
| アプリ起動 | `load()` で組み立て（1 回だけ） | — |
| WebView の再読み込み | 何もしない（SDK は動き続ける） | store は `E_ALREADY_SCANNING` を受けたら「読み取り中」に合わせる。接続状態は `getConnection()` で取れる（今の app はまだ呼んでいない） |
| onPause | 両方の読み取りを止める、探すのをやめる。BLE 接続は保つ | `scanStateChange(stopped)` |
| 前面に戻る | 自動では再開しない | — |
| onDestroy | 読み取りを止め、外部カメラを切断する | `scanStateChange(stopped)`、`connectionStateChange(disconnected, requested)` |
| 画面の破棄 | — | `store.dispose()` → `removeAllListeners()` |

---

## 8. 制約・未決事項

- プレビュー（カメラ映像を画面に出す）は未決。今は値だけを返す（[12](12-two-camera-sdks.md) の「これから」）。
- Wi‑Fi のカメラは将来。足すときは `ScannerSourceAdapter` を実装した別のアダプターを作り、`ScannerSession` に渡す。`source` の値と `definitions.ts` の型も増やす。
- 外部カメラの自動再接続はしない。
- `app` は今 `getConnection()` を呼んでいない。WebView の再読み込み後に外部カメラの接続表示を合わせるなら、`ScannerPort` に足して `init` で呼ぶ。
- `app` の `capacitorScannerAdapter.ts` は今 `linkLossRate` を渡していない（ダミーの電波切れは Web 実装か、テストで確かめる）。

---

## 付録 A. Javadoc / TypeDoc の生成方法

### Java（Javadoc）

Android ライブラリのプロジェクトは、Gradle に Javadoc のタスクが最初からありません。いちばん手軽なのは JDK の `javadoc` コマンドを直接使う方法です（Windows の PowerShell の例。`ANDROID_HOME` と Capacitor の jar の場所は自分の環境に合わせる）。

```powershell
# Capacitor の classes.jar（node_modules の @capacitor/android から作った aar の中身）と android.jar をクラスパスに入れる
$cp = "$env:ANDROID_HOME\platforms\android-36\android.jar;path\to\capacitor-classes.jar"
javadoc -encoding UTF-8 -docencoding UTF-8 -charset UTF-8 -private `
  -d build\javadoc `
  -cp $cp `
  -sourcepath "plugin\android\src\main\java;sdk\src\main\java;sdk-ble\src\main\java" `
  com.example.mockscanner.plugin
```

- `-private` を付けると、`private` のフィールドや小道具のメソッドも出ます（設計の確認用）。外に配る API の資料にするなら外します。
- 2026-12-16 にこの方法（Capacitor 8.0.0 の aar と Android 14 の android-all をクラスパスに入れて）で試したところ、エラー 0 件・警告 94 件で HTML が作れました。警告をなくすなら、getter の説明と `@param` / `@return` を足します。
- Gradle に組み込みたい場合は、`plugin/android/build.gradle` に `Javadoc` 型のタスクを足し、`source = android.sourceSets.main.java.srcDirs`、`classpath` に `android.getBootClasspath()` と依存の jar を入れる形が一般的です（未実装）。

### TypeScript（TypeDoc）

`plugin/` で `npx typedoc src/index.ts --out docs-api` を実行すると、`definitions.ts` の TSDoc から HTML が作れます（TypeDoc は今は依存に入っていません。入れる場合は devDependencies に追加します）。
