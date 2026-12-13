# capacitor-mock-scanner

ダミーのバーコードスキャナー SDK（Java）を包む Capacitor 8 プラグインです（学習用）。
読み取りを始めると、結果がイベントとして届き続けます。

- Android: `android/` の Java 実装が SDK（jar または aar）を呼びます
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

await MockScanner.addListener('scanResult', (r) => console.log(r.format, r.value));
await MockScanner.addListener('scanStateChange', (s) => console.log('state', s.state));
await MockScanner.initialize({ licenseKey: 'MOCK-LAB-0001' });

const perm = await MockScanner.requestPermissions();
if (perm.camera === 'granted') {
  await MockScanner.startScan({ intervalMs: 1000, errorRate: 0.1 });
}

// 止める・後片付け
await MockScanner.stopScan();
await MockScanner.removeAllListeners();
```

失敗すると Promise が reject され、`error.code` で原因が分かります（`E_LICENSE_INVALID` など。下の API を参照）。
詳しい説明は [../docs/06-usage.md](../docs/06-usage.md) にあります。

## SDK の形（jar / aar）の切り替え

Android 側は Gradle のプロパティ `mockScannerSdk` で、使う SDK の形を切り替えられます（既定は `jar`）。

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
* [`checkPermissions()`](#checkpermissions)
* [`requestPermissions()`](#requestpermissions)
* [`addListener('scanResult', ...)`](#addlistenerscanresult-)
* [`addListener('scanError', ...)`](#addlistenerscanerror-)
* [`addListener('scanStateChange', ...)`](#addlistenerscanstatechange-)
* [`removeAllListeners()`](#removealllisteners)
* [Interfaces](#interfaces)
* [Type Aliases](#type-aliases)

</docgen-index>

<docgen-api>
<!--Update the source file JSDoc comments and rerun docgen to update the docs below-->

ダミーのバーコードスキャナー SDK を包む Capacitor プラグイン。

呼ぶ順番:
1. `addListener()` で結果・エラー・状態のイベントを受け取る準備をする（先に登録しておく）
2. `initialize()` でライセンスキーを渡す
3. `checkPermissions()` / `requestPermissions()` でカメラ権限を確かめる
4. `startScan()` で読み取りを始める（結果は `scanResult` イベントで届き続ける）
5. `stopScan()` で止める
6. 画面を閉じるときは `removeAllListeners()` で後片付けする

### getSdkInfo()

```typescript
getSdkInfo() => any
```

SDK のバージョンを返す。`initialize()` の前でも呼べる。

Android では SDK のバージョン（例: `1.0.0`）、ブラウザでは `1.0.0-web` を返す。

**Returns:** <code>any</code>

--------------------


### initialize(...)

```typescript
initialize(options: { licenseKey: string; }) => any
```

ライセンスキーを渡して SDK を初期化する。`startScan()` の前に 1 回呼ぶ。

キーは APK に埋め込まれるので秘密にはならない（パッケージ名との結び付きで守る前提）。

失敗: `E_LICENSE_INVALID`（キーが空、または `MOCK-` で始まらない）

| Param         | Type                                 |
| ------------- | ------------------------------------ |
| **`options`** | <code>{ licenseKey: string; }</code> |

**Returns:** <code>any</code>

--------------------


### startScan(...)

```typescript
startScan(options?: StartScanOptions | undefined) => any
```

読み取りを始める。成功すると `scanStateChange`（`scanning`）が届き、
その後 `intervalMs` ごとに `scanResult`（ときどき `scanError`）が届き続ける。

Android では、アプリが裏に回ると自動で止まる（`scanStateChange` で `stopped` が届く）。
前面に戻っても自動では再開しない。

失敗:
`PERMISSION_DENIED`（カメラの権限がない。先に `requestPermissions()` を呼ぶ）/
`E_NOT_INITIALIZED`（`initialize()` をまだ呼んでいない）/
`E_ALREADY_SCANNING`（すでに読み取り中）/
`E_INVALID_ARGUMENT`（オプションの値が範囲外）

| Param         | Type                                                          |
| ------------- | ------------------------------------------------------------- |
| **`options`** | <code><a href="#startscanoptions">StartScanOptions</a></code> |

**Returns:** <code>any</code>

--------------------


### stopScan()

```typescript
stopScan() => any
```

読み取りを止める。止まると `scanStateChange`（`stopped`）が届く。
読み取っていないときに呼んでも何もしない（エラーにならない）。

**Returns:** <code>any</code>

--------------------


### checkPermissions()

```typescript
checkPermissions() => any
```

カメラ権限の現在の状態を返す。ダイアログは出さない。ブラウザでは常に `granted`。

**Returns:** <code>any</code>

--------------------


### requestPermissions()

```typescript
requestPermissions() => any
```

カメラ権限を求めるダイアログを出し、その結果を返す。すでに許可されていればダイアログは出ない。
Android で「今後表示しない」を選んで拒否された後は、ダイアログを出さずに `denied` を返す
（その場合は端末の設定アプリで許可してもらう）。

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

状態の変化（`scanning` / `stopped`）を受け取る。アプリが裏に回って止まったときもここに届く。

| Param              | Type                                                                                      |
| ------------------ | ----------------------------------------------------------------------------------------- |
| **`eventName`**    | <code>'scanStateChange'</code>                                                            |
| **`listenerFunc`** | <code>(event: <a href="#scanstatechangeevent">ScanStateChangeEvent</a>) =&gt; void</code> |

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


#### StartScanOptions

`startScan()` のオプション。

| Prop             | Type                | Description                                                            | Default           |
| ---------------- | ------------------- | ---------------------------------------------------------------------- | ----------------- |
| **`intervalMs`** | <code>number</code> | 結果を出す間隔（ミリ秒）。100 以上。                                                   | <code>1000</code> |
| **`errorRate`**  | <code>number</code> | 1 回ごとにエラー（`scanError`）を出す確率。0〜1。 0 にするとエラーは出ない。異常系を試すためのダミー SDK 専用の設定。 | <code>0.1</code>  |


#### PermissionStatus

カメラ権限の状態。

| Prop         | Type                                                        | Description                                       |
| ------------ | ----------------------------------------------------------- | ------------------------------------------------- |
| **`camera`** | <code><a href="#permissionstate">PermissionState</a></code> | `granted`（許可）/ `denied`（拒否）/ `prompt`（まだ聞いていない）など |


#### ScanResultEvent

`scanResult` イベントで届く、1 回分の読み取り結果。

| Prop            | Type                                              | Description                                         |
| --------------- | ------------------------------------------------- | --------------------------------------------------- |
| **`value`**     | <code>string</code>                               | 読み取った値。例: `A8F3K2QZ`、`4901234567894`、`LAB-000123`   |
| **`format`**    | <code><a href="#scanformat">ScanFormat</a></code> | バーコードの形式                                            |
| **`scannedAt`** | <code>string</code>                               | 読み取った時刻（ISO 8601、UTC）。例: `2026-12-13T00:00:00.123Z` |


#### PluginListenerHandle

| Prop         | Type                      |
| ------------ | ------------------------- |
| **`remove`** | <code>() =&gt; any</code> |


#### ScanErrorEvent

`scanError` イベントで届く、読み取り中の一時的なエラー。
このエラーが来ても読み取りは止まらない。

| Prop          | Type                | Description           |
| ------------- | ------------------- | --------------------- |
| **`code`**    | <code>string</code> | 例: `E_SENSOR_TIMEOUT` |
| **`message`** | <code>string</code> | 人が読むためのメッセージ          |


#### ScanStateChangeEvent

`scanStateChange` イベントで届く、状態の変化。

| Prop        | Type                                                          |
| ----------- | ------------------------------------------------------------- |
| **`state`** | <code><a href="#scannerstatename">ScannerStateName</a></code> |


### Type Aliases


#### PermissionState

<code>'prompt' | 'prompt-with-rationale' | 'granted' | 'denied'</code>


#### ScanFormat

JS に出すバーコード形式の名前。

SDK 固有の名前（Java の `BarcodeFormat.QR_CODE` など）はここに出さない。
実物の SDK に差し替えても、この名前は変えない（Android 側の `ScanResultMapper` で変換する）。

<code>'qr' | 'ean13' | 'code128'</code>


#### ScannerStateName

スキャナーの状態。

- `idle`: まだ一度も開始していない
- `scanning`: 読み取り中（結果が届き続ける）
- `stopped`: 停止した（`stopScan()`、またはアプリが裏に回ったとき）

<code>'idle' | 'scanning' | 'stopped'</code>

</docgen-api>
