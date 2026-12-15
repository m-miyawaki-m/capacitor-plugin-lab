# 12. 2 つのカメラ SDK（端末カメラ・外部 BLE カメラ）を 1 つのプラグインで扱う

## 概要

- 同じメーカーから、**端末カメラ用**と**外部接続（BLE）カメラ用**の 2 つの SDK（aar）が届く想定です。どちらも QR コードやバーコードを読み取り、値をスマホに返します。
- **1 つのプラグインの中に、SDK ごとのアダプターを 2 つ並べる**形にしました（adapter1 = 端末カメラ、adapter2 = 外部カメラ）。
- **2 つのカメラは同時には使いません。** ネイティブ側の `ScannerSession` が「読み取るカメラは常に 1 つ」を守ります。
- JS からは、同じ `startScan` / `scanResult` に `source`（`builtin` / `external`）を付けて使います。外部カメラだけ「探す・接続・切断」のメソッドとイベントが増えます。
- 対象は **Android 13 以上**（minSdk 33）です。iOS は作りません。
- プレビュー（映像の表示）は今回は作らず、**読み取った値を受け取るだけ**にしています（プレビューの方式は下の「これから」を参照）。

## なぜ 1 つのプラグインにしたか

最初は「SDK ごとに別のプラグイン」も考えましたが、次の条件がそろったので 1 つにしました。

| 条件 | 1 つのプラグインにすると |
|---|---|
| 同時には使わない | 排他をネイティブの 1 か所（`ScannerSession`）で守れる。状態が 1 本で済む |
| 同じメーカーの SDK | 依存の衝突が起きにくい。ライセンスや結果の形も近い |
| Android だけ | iOS の依存（SPM / CocoaPods）を考えなくてよい |
| プレビューを後で足すかもしれない | 映像を置く入れ物を 1 つにできる（カメラを切り替えても同じ入れ物） |

別のプラグインにしたほうがよいのは、「SDK のメーカーが違う」「片方の SDK を載せないアプリがある」「iOS も作る」といった場合です。

## 構成

```
JS（definitions.ts / web.ts）
═══════════════ Capacitor Bridge ═══════════════
MockScannerPlugin（境界：PluginCall・notifyListeners・権限・onPause。Capacitor を知るのはここだけ）
  └ ScannerSession（読み取るカメラは常に 1 つ。別のカメラで始めるときは先に今のカメラを止める）
       ├ ScannerSourceAdapter（共通の形: initialize / start / stop / pause / close）
       │    ├ BuiltinScannerAdapter（adapter1）→ ScanResultMapper → MockScannerSdk（端末カメラの SDK）
       │    └ BleScannerAdapter（adapter2）    → BleResultMapper  → MockBleCameraSdk（外部カメラの SDK）
       │          └ 外部カメラだけのメソッド: startDiscovery / connect / disconnect
       └ ScannerEvents（アダプター → 境界への口）
```

| クラス | 役割 |
|---|---|
| `ScannerSourceAdapter` | 2 つのアダプターの共通の形。境界とセッションはこれだけを見る |
| `SourceAdapterException` | 2 つの SDK の例外（`ScannerException` / `BleCameraException`）を、プラグイン共通の形に直したもの |
| `ScanResultMapper` / `BleResultMapper` | SDK の型 → JS に出す形。形式名（`qr` など）とエラーコードを**両方のカメラでそろえる**のがここの仕事 |
| `ScannerSession` | 排他（同時に使わない）と、onPause / onDestroy の後片付けをまとめる |

2 つの SDK はわざと型の名前を変えています（`BarcodeFormat.QR_CODE` と `Symbology.QR`、`ScanListener` と `TriggerListener` など）。同じメーカーでも SDK ごとに API が違うのはよくあることで、その違いはマッパーとアダプターの中に閉じ、JS には同じ形で出します。

## JS の API

| 種類 | 名前 | 端末 | 外部 |
|---|---|---|---|
| メソッド | `getSdkInfo()` → `{ builtin: { version }, external: { version } }` | ○ | ○ |
| メソッド | `initialize({ source, licenseKey })`（SDK ごとにキーが別） | ○ | ○ |
| メソッド | `startScan({ source, intervalMs?, errorRate?, linkLossRate? })` | ○ | ○（接続後） |
| メソッド | `stopScan()`（どちらのカメラでも止める。接続は切らない） | ○ | ○ |
| メソッド | `startDiscovery()` / `stopDiscovery()` | | ○ |
| メソッド | `connect({ deviceId })` / `disconnect()` / `getConnection()` | | ○ |
| メソッド | `checkPermissions()` / `requestPermissions({ permissions })`（`camera` / `bluetooth`） | ○ | ○ |
| イベント | `scanResult`（`value, format, scannedAt, source, deviceId?`） | ○ | ○ |
| イベント | `scanError`（一時的。読み取りは続く）、`scanStateChange`（`source, state`） | ○ | ○ |
| イベント | `deviceFound`、`discoveryFinish`、`connectionStateChange`（`state, deviceId, reason?`） | | ○ |

- `connect()` は「つなぎに行き始めた」ときに解決します。つながったかどうかは `connectionStateChange`（`connecting` → `connected`）で届きます。BLE の接続は時間がかかり、失敗もするので、Promise で待たせずイベントで知らせる形にしました。
- 読み取り中に電波が切れると、`scanStateChange`（`stopped`）の後に `connectionStateChange`（`disconnected`、`reason: 'linkLost'`）が届きます。アプリはこれを見て「接続が切れました」と出します。
- 外部カメラだけが返す形式（`datamatrix`）もあります。`ScanFormat` は両方の和にしてあります。

## 権限（Android 13 以上）

| 権限の名前（エイリアス） | Manifest | 使うカメラ |
|---|---|---|
| `camera` | `CAMERA` | 端末カメラ |
| `bluetooth` | `BLUETOOTH_SCAN`（`neverForLocation`）、`BLUETOOTH_CONNECT` | 外部カメラ |

- どちらも Capacitor の `@Permission` に載せているので、標準の `checkPermissions` / `requestPermissions` がそのまま使えます。
- 権限の最後の確認は、境界クラスが `startScan`（カメラごと）、`startDiscovery`、`connect` の中で行います。
- 位置情報は求めないので `BLUETOOTH_SCAN` に `neverForLocation` を付けています。**実物の SDK がビーコンで位置を推定する場合は外す必要があります**（SDK の Manifest も Merged Manifest で確認してください）。
- 将来 Wi‑Fi のカメラを足すときは、`NEARBY_WIFI_DEVICES`（同じく `neverForLocation`）を別のエイリアスで足します。

## ライフサイクル

| 場面 | 端末カメラ | 外部カメラ |
|---|---|---|
| アプリが裏に回った（`handleOnPause`） | 止める | 読み取りと「探す」は止める。**接続は保つ**（つなぎ直しが遅いため） |
| 前面に戻った | 自動では再開しない | 同じ。切れていたら `connectionStateChange` で分かる |
| `handleOnDestroy` | 止める | 止めて切断する |
| 別のカメラで `startScan` | 先に止まる（`stopped` が届く） | 同じ |

## アプリ側

- `ScannerPort` に `source` を足し、外部カメラ用のメソッド（`startDiscovery` / `connect` など）とイベントを足しました。ポートは 1 つのままです。
- store は「選んでいるカメラ（`selectedSource`）」と「読み取り中のカメラ（`activeSource`）」を分けて持ちます。排他はネイティブが守るので、store は届いた状態を映すだけです。
- 外部カメラは、つながるまで「開始」を押せません。電波が切れると `E_LINK_LOST`（アプリの中だけのコード）を出します。
- ライセンスキーは SDK ごとに別です。`.env` に `VITE_EXTERNAL_SCANNER_LICENSE_KEY=BLE-LAB-0001` を足してください（`.env.example` 参照）。

## 外部カメラのダミー SDK（`sdk-ble/`）

- 本物の BLE 通信はしません。3 台のカメラが 300ms ごとに 1 台ずつ「見つかり」、`connect` から 300ms で「つながり」ます。
- `linkLossRate`（ダミー専用）を 0 より大きくすると、読み取り中にときどき接続が切れます。抜けたときの画面の動きを試すためのものです。
- 端末カメラの SDK と同じく、jar を `plugin/android/libs` に置いて使います（`.\gradlew.bat copyJarToPlugin`）。**メーカーから aar で届いたら**、端末カメラと同じように Maven の座標で読み込む形に置き換えます（[07-jar-and-aar.md](07-jar-and-aar.md)）。

## 実物の SDK に差し替えるとき

| 書き換える場所 | 端末カメラ | 外部カメラ |
|---|---|---|
| 依存 | `plugin/android/build.gradle` の端末カメラの行 | 同じファイルの外部カメラの行 |
| SDK の呼び方 | `BuiltinScannerAdapter` | `BleScannerAdapter` |
| 型の変換・エラーコード | `ScanResultMapper` | `BleResultMapper` |
| 変えないもの | `ScannerSourceAdapter`、`ScannerSession`、`MockScannerPlugin`、JS の API、app | 同じ |

## これから

1. **プレビュー**: 実物の SDK が映像を「View で出す」のか「フレームで渡す」のかを確かめてから決めます。View で出すなら、WebView の後ろに入れ物を 1 つ置き、開いているアダプターが View を差し込む形がおすすめです（`ScannerSourceAdapter` に「プレビューに対応しているか」を返すメソッドを足す）。BLE は帯域が細いので、外部カメラのプレビューは出せない可能性があります。
2. **Wi‑Fi のカメラ**: `BleScannerAdapter` と同じ形の `WifiScannerAdapter` を足し、`ScannerSession` に渡します。メーカーの SDK が 1 つで BLE と Wi‑Fi の両方を扱うなら、`BleScannerAdapter` の中で接続方式を選ぶ形でもよいです。
3. **Capacitor 9**: minSdk 26 以上が必須になりますが、このリポジトリはすでに 33 です。release で R8 が既定になるので、メーカーの aar の keep ルール（`consumer-rules.pro`）を確認してください。
