# capacitor-mock-scanner

同じメーカーの 2 つのダミー SDK（端末カメラ用と、外部接続の BLE カメラ用）を、1 つにまとめて包む Capacitor 8 プラグインです（学習用）。
QR コードやバーコードを読み取ると、値がイベントとして届き続けます。2 つのカメラを同時には使いません。

- Android: `android/` の Java 実装が 2 つの SDK を呼びます（Android 13 以上）
  - adapter1 `BuiltinScannerAdapter` … 端末カメラの SDK（jar または aar）
  - adapter2 `BleScannerAdapter` … 外部接続（BLE）カメラの SDK（jar）
  - `ScannerSession` … 「読み取るカメラは常に 1 つ」を守る
- ブラウザ: `src/web.ts` のダミー実装が同じイベントを流します（端末なしで画面を作るため）

## 組み込み方（このリポジトリの app の場合）

```bash
# 1. このプラグインを先にビルドする（plugin/ で）
npm install
npm run build

# 2. app/package.json に "capacitor-mock-scanner": "file:../plugin" を書いてから（app/ で）
npm install
npm run build
npx cap sync android      # Android プロジェクトにプラグインを登録する（MainActivity への登録は不要）
```

npm で公開した場合は `npm install capacitor-mock-scanner` → `npx cap sync` になります。

## 使い方（最小の例）

```ts
import { MockScanner } from 'capacitor-mock-scanner';

await MockScanner.addListener('scanResult', (r) => console.log(r.source, r.format, r.value));
await MockScanner.addListener('scanStateChange', (s) => console.log(s.source, s.state));

// 端末カメラ
await MockScanner.initialize({ source: 'builtin', licenseKey: 'MOCK-LAB-0001' });
const perm = await MockScanner.requestPermissions({ permissions: ['camera'] });
if (perm.camera === 'granted') {
  await MockScanner.startScan({ source: 'builtin', intervalMs: 1000, errorRate: 0.1 });
}

// 外部カメラ（BLE）: 探す → つなぐ → connected が届いてから読み取る
await MockScanner.addListener('deviceFound', (d) => console.log('found', d.deviceId, d.name));
await MockScanner.addListener('connectionStateChange', async (c) => {
  if (c.state === 'connected') await MockScanner.startScan({ source: 'external' });
});
await MockScanner.initialize({ source: 'external', licenseKey: 'BLE-LAB-0001' });
await MockScanner.requestPermissions({ permissions: ['bluetooth'] });
await MockScanner.startDiscovery();
await MockScanner.connect({ deviceId: 'AA:BB:CC:00:00:01' });

// 止める・後片付け
await MockScanner.stopScan();
await MockScanner.disconnect();
await MockScanner.removeAllListeners();
```

失敗すると Promise が reject され、`error.code` で原因が分かります（`E_LICENSE_INVALID` など。下の API を参照）。
詳しい説明は [../docs/06-usage.md](../docs/06-usage.md) にあります。

## SDK の形（jar / aar）の切り替え

Android 側は Gradle のプロパティ `mockScannerSdk` で、端末カメラの SDK の形を切り替えられます（既定は `jar`）。
外部カメラの SDK は今は jar だけです（`../sdk-ble` の `copyJarToPlugin` で `android/libs` に置かれます）。

```powershell
.\gradlew.bat assembleDebug -PmockScannerSdk=aar
```

詳しくは [../docs/07-jar-and-aar.md](../docs/07-jar-and-aar.md) を見てください。

## API

<docgen-index>

* [`getSdkInfo()`](#getsdkinfo)
* [`initialize(...)`](#initialize)
* [`startScan(...)`](#startscan)
* [`stopScan()`](#stopscan)
* [`startDiscovery()`](#startdiscovery)
* [`stopDiscovery()`](#stopdiscovery)
* [`connect(...)`](#connect)
* [`disconnect()`](#disconnect)
* [`getConnection()`](#getconnection)
* [`checkPermissions()`](#checkpermissions)
* [`requestPermissions(...)`](#requestpermissions)
* [`addListener('scanResult', ...)`](#addlistenerscanresult-)
* [`addListener('scanError', ...)`](#addlistenerscanerror-)
* [`addListener('scanStateChange', ...)`](#addlistenerscanstatechange-)
* [`addListener('deviceFound', ...)`](#addlistenerdevicefound-)
* [`addListener('discoveryFinish', ...)`](#addlistenerdiscoveryfinish-)
* [`addListener('connectionStateChange', ...)`](#addlistenerconnectionstatechange-)
* [`removeAllListeners()`](#removealllisteners)
* [Interfaces](#interfaces)
* [Type Aliases](#type-aliases)

</docgen-index>

<docgen-api>
<!--Update the source file JSDoc comments and rerun docgen to update the docs below-->

2 つのカメラ（端末カメラと外部接続の BLE カメラ）のダミー SDK を、1 つにまとめて包む Capacitor プラグイン。

呼ぶ順番（端末カメラ）:
1. `addListener()` で結果・エラー・状態のイベントを受け取る準備をする（先に登録しておく）
2. `initialize({ source: 'builtin', licenseKey })`
3. `requestPermissions({ permissions: ['camera'] })`
4. `startScan({ source: 'builtin' })` → `scanResult` が届き続ける
5. `stopScan()`

呼ぶ順番（外部カメラ）:
1. `addListener()`（`deviceFound`、`connectionStateChange` も）
2. `initialize({ source: 'external', licenseKey })`
3. `requestPermissions({ permissions: ['bluetooth'] })`
4. `startDiscovery()` → `deviceFound` で見つかったカメラが届く
5. `connect({ deviceId })` → `connectionStateChange`（`connected`）を待つ
6. `startScan({ source: 'external' })` → `scanResult` が届き続ける
7. `stopScan()`、`disconnect()`

画面を閉じるときは `removeAllListeners()` で後片付けする。

### getSdkInfo()

```typescript
getSdkInfo() => any
```

2 つの SDK のバージョンを返す。`initialize()` の前でも呼べる。

Android では SDK のバージョン（例: 端末カメラ `1.0.0`、外部カメラ `2.0.0`）、ブラウザでは末尾に `-web` が付く。

**Returns:** <code>any</code>

--------------------


### initialize(...)

```typescript
initialize(options: InitializeOptions) => any
```

指定したカメラの SDK を、ライセンスキーを渡して初期化する。使うカメラごとに 1 回呼ぶ。

キーは APK に埋め込まれるので秘密にはならない（パッケージ名との結び付きで守る前提）。

失敗: `E_LICENSE_INVALID` / `E_INVALID_SOURCE`

| Param         | Type                                                            |
| ------------- | --------------------------------------------------------------- |
| **`options`** | <code><a href="#initializeoptions">InitializeOptions</a></code> |

**Returns:** <code>any</code>

--------------------


### startScan(...)

```typescript
startScan(options: StartScanOptions) => any
```

指定したカメラで読み取りを始める。成功すると `scanStateChange`（`scanning`）が届き、
その後 `intervalMs` ごとに `scanResult`（ときどき `scanError`）が届き続ける。

もう一方のカメラが読み取り中なら、先にそちらを止める（`scanStateChange` で `stopped` が届く）。

Android では、アプリが裏に回ると自動で止まる（`stopped` が届く）。前面に戻っても自動では再開しない。
外部カメラは、接続が切れたときにも止まる。

失敗:
`PERMISSION_DENIED`（端末カメラは `camera`、外部カメラは `bluetooth` の権限がない）/
`E_NOT_INITIALIZED` / `E_ALREADY_SCANNING` / `E_INVALID_ARGUMENT` / `E_INVALID_SOURCE` /
`E_NOT_CONNECTED`（外部カメラにつながっていない）

| Param         | Type                                                          |
| ------------- | ------------------------------------------------------------- |
| **`options`** | <code><a href="#startscanoptions">StartScanOptions</a></code> |

**Returns:** <code>any</code>

--------------------


### stopScan()

```typescript
stopScan() => any
```

読み取りを止める（どちらのカメラでも）。止まると `scanStateChange`（`stopped`）が届く。
読み取っていないときに呼んでも何もしない（エラーにならない）。外部カメラの接続は切らない。

**Returns:** <code>any</code>

--------------------


### startDiscovery()

```typescript
startDiscovery() => any
```

外部カメラを探し始める。見つかるたびに `deviceFound` が届き、探し終わると `discoveryFinish` が届く。
探している途中に呼ぶと、最初から探し直す。

失敗: `PERMISSION_DENIED`（`bluetooth`）/ `E_NOT_INITIALIZED`（外部カメラの `initialize()` がまだ）

**Returns:** <code>any</code>

--------------------


### stopDiscovery()

```typescript
stopDiscovery() => any
```

外部カメラを探すのをやめる。探していなければ何もしない。

**Returns:** <code>any</code>

--------------------


### connect(...)

```typescript
connect(options: { deviceId: string; }) => any
```

外部カメラにつなぎに行く。この Promise は「つなぎに行き始めた」ときに解決する。
つながったかどうかは `connectionStateChange`（`connecting` → `connected`）で届く。

失敗: `PERMISSION_DENIED`（`bluetooth`）/ `E_NOT_INITIALIZED` / `E_INVALID_ARGUMENT` /
`E_DEVICE_NOT_FOUND` / `E_ALREADY_CONNECTED`

| Param         | Type                               |
| ------------- | ---------------------------------- |
| **`options`** | <code>{ deviceId: string; }</code> |

**Returns:** <code>any</code>

--------------------


### disconnect()

```typescript
disconnect() => any
```

外部カメラとの接続を切る。読み取り中なら先に止める。
`connectionStateChange`（`disconnected`、`reason: 'requested'`）が届く。つながっていなければ何もしない。

**Returns:** <code>any</code>

--------------------


### getConnection()

```typescript
getConnection() => any
```

外部カメラの今の接続状態を返す（WebView を読み込み直したときに画面を合わせるため）。

**Returns:** <code>any</code>

--------------------


### checkPermissions()

```typescript
checkPermissions() => any
```

権限の現在の状態を返す。ダイアログは出さない。ブラウザでは常に `granted`。

**Returns:** <code>any</code>

--------------------


### requestPermissions(...)

```typescript
requestPermissions(options?: { permissions?: {} | undefined; } | undefined) => any
```

権限を求めるダイアログを出し、その結果を返す。`permissions` を省略すると両方を求める。
すでに許可されていればダイアログは出ない。
Android で「今後表示しない」を選んで拒否された後は、ダイアログを出さずに `denied` を返す
（その場合は端末の設定アプリで許可してもらう）。

| Param         | Type                               |
| ------------- | ---------------------------------- |
| **`options`** | <code>{ permissions?: {}; }</code> |

**Returns:** <code>any</code>

--------------------


### addListener('scanResult', ...)

```typescript
addListener(eventName: 'scanResult', listenerFunc: (event: ScanResultEvent) => void) => any
```

読み取り結果を受け取る。`startScan()` の前に登録しておく。
戻り値の `remove()` で、この登録だけを外せる。

| Param              | Type                                                                            |
| ------------------ | ------------------------------------------------------------------------------- |
| **`eventName`**    | <code>'scanResult'</code>                                                       |
| **`listenerFunc`** | <code>(event: <a href="#scanresultevent">ScanResultEvent</a>) =&gt; void</code> |

**Returns:** <code>any</code>

--------------------


### addListener('scanError', ...)

```typescript
addListener(eventName: 'scanError', listenerFunc: (event: ScanErrorEvent) => void) => any
```

読み取り中の一時的なエラーを受け取る。エラーが来ても読み取りは続く。

| Param              | Type                                                                          |
| ------------------ | ----------------------------------------------------------------------------- |
| **`eventName`**    | <code>'scanError'</code>                                                      |
| **`listenerFunc`** | <code>(event: <a href="#scanerrorevent">ScanErrorEvent</a>) =&gt; void</code> |

**Returns:** <code>any</code>

--------------------


### addListener('scanStateChange', ...)

```typescript
addListener(eventName: 'scanStateChange', listenerFunc: (event: ScanStateChangeEvent) => void) => any
```

読み取りの状態の変化（`scanning` / `stopped`）を受け取る。アプリが裏に回って止まったときもここに届く。

| Param              | Type                                                                                      |
| ------------------ | ----------------------------------------------------------------------------------------- |
| **`eventName`**    | <code>'scanStateChange'</code>                                                            |
| **`listenerFunc`** | <code>(event: <a href="#scanstatechangeevent">ScanStateChangeEvent</a>) =&gt; void</code> |

**Returns:** <code>any</code>

--------------------


### addListener('deviceFound', ...)

```typescript
addListener(eventName: 'deviceFound', listenerFunc: (event: DeviceFoundEvent) => void) => any
```

外部カメラを探しているあいだ、見つかったカメラを 1 台ずつ受け取る。

| Param              | Type                                                                              |
| ------------------ | --------------------------------------------------------------------------------- |
| **`eventName`**    | <code>'deviceFound'</code>                                                        |
| **`listenerFunc`** | <code>(event: <a href="#devicefoundevent">DeviceFoundEvent</a>) =&gt; void</code> |

**Returns:** <code>any</code>

--------------------


### addListener('discoveryFinish', ...)

```typescript
addListener(eventName: 'discoveryFinish', listenerFunc: () => void) => any
```

外部カメラを探し終わった（時間切れ、または `stopDiscovery()`）ことを受け取る。

| Param              | Type                           |
| ------------------ | ------------------------------ |
| **`eventName`**    | <code>'discoveryFinish'</code> |
| **`listenerFunc`** | <code>() =&gt; void</code>     |

**Returns:** <code>any</code>

--------------------


### addListener('connectionStateChange', ...)

```typescript
addListener(eventName: 'connectionStateChange', listenerFunc: (event: ConnectionStateChangeEvent) => void) => any
```

外部カメラの接続状態の変化を受け取る。電波が切れたときは `reason: 'linkLost'` で届く。

| Param              | Type                                                                                                  |
| ------------------ | ----------------------------------------------------------------------------------------------------- |
| **`eventName`**    | <code>'connectionStateChange'</code>                                                                  |
| **`listenerFunc`** | <code>(event: <a href="#connectionstatechangeevent">ConnectionStateChangeEvent</a>) =&gt; void</code> |

**Returns:** <code>any</code>

--------------------


### removeAllListeners()

```typescript
removeAllListeners() => any
```

このプラグインのリスナーをすべて外す。画面を閉じるときに呼ぶ。

**Returns:** <code>any</code>

--------------------


### Interfaces


#### SdkInfo

SDK のバージョン。

| Prop           | Type                              |
| -------------- | --------------------------------- |
| **`builtin`**  | <code>{ version: string; }</code> |
| **`external`** | <code>{ version: string; }</code> |


#### InitializeOptions

`initialize()` のオプション。

| Prop             | Type                                                    | Description               |
| ---------------- | ------------------------------------------------------- | ------------------------- |
| **`source`**     | <code><a href="#scannersource">ScannerSource</a></code> | どちらのカメラの SDK を初期化するか      |
| **`licenseKey`** | <code>string</code>                                     | その SDK のライセンスキー（SDK ごとに別） |


#### StartScanOptions

`startScan()` のオプション。

| Prop               | Type                                                    | Description                                                            | Default           |
| ------------------ | ------------------------------------------------------- | ---------------------------------------------------------------------- | ----------------- |
| **`source`**       | <code><a href="#scannersource">ScannerSource</a></code> | どちらのカメラで読み取るか                                                          |                   |
| **`intervalMs`**   | <code>number</code>                                     | 結果を出す間隔（ミリ秒）。100 以上。                                                   | <code>1000</code> |
| **`errorRate`**    | <code>number</code>                                     | 1 回ごとにエラー（`scanError`）を出す確率。0〜1。 0 にするとエラーは出ない。異常系を試すためのダミー SDK 専用の設定。 | <code>0.1</code>  |
| **`linkLossRate`** | <code>number</code>                                     | 外部カメラだけ。1 回ごとに接続が切れる確率。0〜1。 切れた場合の動きを試すためのダミー SDK 専用の設定。               | <code>0</code>    |


#### ConnectionInfo

外部カメラの今の接続。

| Prop           | Type                                                                | Description                   |
| -------------- | ------------------------------------------------------------------- | ----------------------------- |
| **`state`**    | <code><a href="#connectionstatename">ConnectionStateName</a></code> |                               |
| **`deviceId`** | <code>string</code>                                                 | つながっている（つなぎに行っている）カメラ。ないときは省略 |


#### PermissionStatus

権限の状態。

| Prop            | Type                                                        | Description                                              |
| --------------- | ----------------------------------------------------------- | -------------------------------------------------------- |
| **`camera`**    | <code><a href="#permissionstate">PermissionState</a></code> | 端末カメラ用。`granted`（許可）/ `denied`（拒否）/ `prompt`（まだ聞いていない）など |
| **`bluetooth`** | <code><a href="#permissionstate">PermissionState</a></code> | 外部カメラ用（Android の `BLUETOOTH_SCAN` と `BLUETOOTH_CONNECT`） |


#### ScanResultEvent

`scanResult` イベントで届く、1 回分の読み取り結果。両方のカメラで同じ形。

| Prop            | Type                                                    | Description                                         |
| --------------- | ------------------------------------------------------- | --------------------------------------------------- |
| **`value`**     | <code>string</code>                                     | 読み取った値。例: `A8F3K2QZ`、`4901234567894`、`LAB-000123`   |
| **`format`**    | <code><a href="#scanformat">ScanFormat</a></code>       | バーコードの形式                                            |
| **`scannedAt`** | <code>string</code>                                     | 読み取った時刻（ISO 8601、UTC）。例: `2026-12-13T00:00:00.123Z` |
| **`source`**    | <code><a href="#scannersource">ScannerSource</a></code> | 読み取ったカメラ                                            |
| **`deviceId`**  | <code>string</code>                                     | 外部カメラのときだけ。読み取ったカメラの `deviceId`                     |


#### PluginListenerHandle

| Prop         | Type                      |
| ------------ | ------------------------- |
| **`remove`** | <code>() =&gt; any</code> |


#### ScanErrorEvent

`scanError` イベントで届く、読み取り中の一時的なエラー。
このエラーが来ても読み取りは止まらない。

| Prop          | Type                                                    | Description                         |
| ------------- | ------------------------------------------------------- | ----------------------------------- |
| **`source`**  | <code><a href="#scannersource">ScannerSource</a></code> |                                     |
| **`code`**    | <code>string</code>                                     | 例: `E_SENSOR_TIMEOUT`（両方のカメラで同じコード） |
| **`message`** | <code>string</code>                                     | 人が読むためのメッセージ                        |


#### ScanStateChangeEvent

`scanStateChange` イベントで届く、読み取りの状態の変化。

| Prop         | Type                                                          |
| ------------ | ------------------------------------------------------------- |
| **`source`** | <code><a href="#scannersource">ScannerSource</a></code>       |
| **`state`**  | <code><a href="#scannerstatename">ScannerStateName</a></code> |


#### DeviceFoundEvent

`deviceFound` イベントで届く、見つかった外部カメラ。

| Prop           | Type                | Description                                          |
| -------------- | ------------------- | ---------------------------------------------------- |
| **`deviceId`** | <code>string</code> | `connect()` に渡す ID（BLE のアドレス）。例: `AA:BB:CC:00:00:01` |
| **`name`**     | <code>string</code> | カメラの名前                                               |
| **`rssi`**     | <code>number</code> | 電波の強さ（dBm。0 に近いほど強い）。例: `-48`                        |


#### ConnectionStateChangeEvent

`connectionStateChange` イベントで届く、外部カメラの接続状態の変化。

| Prop           | Type                                                                | Description          |
| -------------- | ------------------------------------------------------------------- | -------------------- |
| **`state`**    | <code><a href="#connectionstatename">ConnectionStateName</a></code> |                      |
| **`deviceId`** | <code>string</code>                                                 |                      |
| **`reason`**   | <code><a href="#disconnectreason">DisconnectReason</a></code>       | `disconnected` のときだけ |


### Type Aliases


#### ScannerSource

読み取りに使うカメラ。

- `builtin`: 端末のカメラ（ネイティブでは adapter1 = `BuiltinScannerAdapter`）
- `external`: 外部接続の BLE カメラ（ネイティブでは adapter2 = `BleScannerAdapter`）。先に `connect()` が必要

2 つのカメラを同時には使わない。別のカメラで `startScan()` すると、今のカメラは自動で止まる。

<code>'builtin' | 'external'</code>


#### ConnectionStateName

外部カメラの接続状態。

<code>'disconnected' | 'connecting' | 'connected'</code>


#### PermissionState

<code>'prompt' | 'prompt-with-rationale' | 'granted' | 'denied'</code>


#### ScannerPermissionType

権限の名前。`requestPermissions({ permissions: ['bluetooth'] })` のように使う。

<code>'camera' | 'bluetooth'</code>


#### ScanFormat

JS に出すバーコード形式の名前。両方のカメラで同じ名前を使う。

SDK 固有の名前（Java の `BarcodeFormat.QR_CODE`、`Symbology.DATA_MATRIX` など）はここに出さない。
実物の SDK に差し替えても、この名前は変えない（Android 側の `ScanResultMapper` / `BleResultMapper` で変換する）。
`datamatrix` は外部カメラだけが返す。

<code>'qr' | 'ean13' | 'code128' | 'datamatrix'</code>


#### ScannerStateName

読み取りの状態。

- `idle`: まだ一度も開始していない
- `scanning`: 読み取り中（結果が届き続ける）
- `stopped`: 停止した（`stopScan()`、別のカメラで開始した、アプリが裏に回った、外部カメラが切れた）

<code>'idle' | 'scanning' | 'stopped'</code>


#### DisconnectReason

切断の理由。

- `requested`: `disconnect()` を呼んだ（またはアプリの終了）
- `linkLost`: 電波が届かなくなった・カメラの電源が切れた

<code>'requested' | 'linkLost'</code>

</docgen-api>
