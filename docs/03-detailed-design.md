# 03. 詳細設計（JS との約束・状態遷移・スレッドと排他・資料の分担）

## 概要

- JS と Java の約束（メソッド・イベント・エラーコード）を表にまとめます。ここに書いた名前は、Java の定数と TypeScript の型の両方に同じ値で書いてあります。
- 状態は「読み取り（`reading` / `stopped`）」と「付属機器の接続（`connected` / `disconnected`）」の 2 つだけです。正解はネイティブ側にあり、画面はイベントを映すだけです。
- クラスごとの細かい仕様（引数・戻り値・例外）は Javadoc に書き、`classSpec` タスクでクラス仕様書として出力します。この文書には、クラスをまたぐ約束だけを書きます。

---

## 1. メソッド

| JS（`ExternalReaderPlugin.ts`） | Java（`@PluginMethod`） | 解決するとき | 主な失敗（`code`） |
|---|---|---|---|
| `getSdkInfo()` → `SdkInfo` | `getSdkInfo` | すぐ | — |
| `initialize({ source, licenseKey })` | `initialize` | 初期化できたとき | `E_LICENSE_INVALID` / `E_INVALID_SOURCE` |
| `startRead({ source })` | `startRead` | 読み取りを **始めた** とき（結果はイベント） | `PERMISSION_DENIED` / `E_NOT_INITIALIZED` / `E_ALREADY_READING` / `E_NOT_CONNECTED` / `E_INVALID_SOURCE` |
| `stopRead()` | `stopRead` | すぐ（読み取っていなくても成功） | — |
| `findDevices()` → `{ devices: DeviceInfo[] }` | `findDevices` | 探し **終わった** とき | `PERMISSION_DENIED` / `E_NOT_INITIALIZED` |
| `connect({ deviceId })` | `connect` | **つながった** とき | `PERMISSION_DENIED` / `E_INVALID_ARGUMENT` / `E_ALREADY_CONNECTED` / `E_DEVICE_NOT_FOUND` / `E_NOT_INITIALIZED` |
| `disconnect()` | `disconnect` | すぐ（つながっていなくても成功） | — |
| `checkPermissions()` / `requestPermissions({ permissions })` | Capacitor の基底クラス（`@Permission` の宣言で動く） | — | — |
| `addListener(...)` / `removeAllListeners()` | Capacitor の基底クラス | — | — |

権限の名前は `camera`（Android の `CAMERA`）と `bluetooth`（`BLUETOOTH_SCAN` と `BLUETOOTH_CONNECT` の両方）です。`startRead` / `findDevices` / `connect` はプラグイン側でも権限を確かめます。

## 2. イベント

イベント名は `ReaderListener` のメソッド名から `on` を取って先頭を小文字にしたものです。中身は各クラスの `toJSObject()` です。

| イベント名 | Java の定数 | 中身（TS の型 = Java のクラス） | 届くとき |
|---|---|---|---|
| `readResult` | `EVENT_READ_RESULT` | `ReadResult { value, format, readAt, source, deviceId? }` | 読み取れたとき |
| `readError` | `EVENT_READ_ERROR` | `ReadError { source, code, message }` | 一時的に読み取れなかったとき（読み取りは続く） |
| `readStateChange` | `EVENT_READ_STATE_CHANGE` | `ReadStateChange { source, state }` | 始めた・止まったとき |
| `connectionChange` | `EVENT_CONNECTION_CHANGE` | `ConnectionChange { state, deviceId, reason? }` | つながった・切れたとき |

- `deviceId` は付属機器の結果にだけ付きます（カメラではキーごと省きます）。`reason` は切れたときだけ付きます。
- `format` は `qr` / `ean13` / `code128` / `datamatrix` / `unknown`。SDK 固有の名前・番号はマッパーがここにそろえます。
- `readAt` は ISO 8601（UTC）の文字列です。

## 3. エラーコード

### 3.1 メソッドの失敗（`ReaderException`。reject の `code`）

| code | 意味 | 主に出す場所 |
|---|---|---|
| `E_NOT_INITIALIZED` | `initialize()` がまだ | マッパー（SDK のエラー番号から） |
| `E_LICENSE_INVALID` | ライセンスキーが不正 | マッパー |
| `E_ALREADY_READING` | すでに読み取り中 | アダプター・マッパー |
| `E_INVALID_ARGUMENT` | 引数が足りない（`deviceId` が空など） | アダプター |
| `E_INVALID_SOURCE` | `source` が `camera` / `device` 以外 | プラグイン |
| `E_NOT_CONNECTED` | 付属機器につながっていない | アダプター・マッパー |
| `E_ALREADY_CONNECTED` | すでにつながっている（つなぎに行っている） | アダプター |
| `E_DEVICE_NOT_FOUND` | 機器が見つからない・つながらなかった | アダプター・マッパー |
| `PERMISSION_DENIED` | 権限がない | プラグイン |
| `E_SDK_ERROR` | 上のどれにも当てはまらない SDK のエラー（メッセージに SDK の番号を入れる） | マッパー |

### 3.2 読み取り中のエラー（`ReadError.code`）

| code | 意味 |
|---|---|
| `E_READ_FAILED` | 一時的に読み取れなかった（SDK の `ERROR_TIMEOUT` / `ERROR_READ`） |
| `E_SDK_ERROR` | それ以外の SDK のエラー |

### 3.3 画面だけのコード（store が作る）

| code | 意味 |
|---|---|
| `E_LINK_LOST` | `connectionChange` で `reason: 'linkLost'` が届いた |
| `UNKNOWN` | `{ code, message }` の形でない失敗 |

## 4. 状態遷移

### 4.1 読み取り（SDK ごと。同時に `reading` になれるのは 1 つだけ）

```mermaid
stateDiagram-v2
  [*] --> stopped
  stopped --> reading: startRead()
  reading --> stopped: stopRead()
  reading --> stopped: 別の SDK で startRead()
  reading --> stopped: アプリが裏に回った（handleOnPause）
  reading --> stopped: 付属機器が切れた（device のみ）
  reading --> reading: startRead() → E_ALREADY_READING（状態は変わらない）
```

### 4.2 付属機器の接続

```mermaid
stateDiagram-v2
  [*] --> disconnected
  disconnected --> connecting: connect()
  connecting --> connected: SDK の onConnected（connect() が解決）
  connecting --> disconnected: SDK の onDisconnected（connect() が E_DEVICE_NOT_FOUND で reject）
  connected --> disconnected: disconnect()（reason: requested）
  connected --> disconnected: 電波切れ（reason: linkLost）
```

`connecting` は JS にはイベントで出しません（`connect()` の Promise が待っている間が `connecting`）。画面は `connecting` を store の `connecting` フラグで表します。

## 5. スレッドと排他

| どこで | 何をするか |
|---|---|
| `@PluginMethod` | Capacitor のプラグイン用スレッドで呼ばれる（UI スレッドではない） |
| SDK のコールバック | SDK 内部のスレッドから届く。アダプターはそのまま `ReaderListener` に渡し、プラグインは `notifyListeners()` で送る（どのスレッドからでも呼べる） |
| アダプターの公開メソッド | `synchronized`。JS からの呼び出しと SDK からの接続の知らせが同時に来ても、状態（`reading`・`connectedDeviceId`）が崩れない |
| プラグインの `startRead` / `stopRead` / `handleOnPause` | `synchronized (this)` で「もう一方を止めてから始める」をひとまとまりにする |

- SDK のコールバックはプラグインのロックを取らないので、ロックの順番による行き詰まり（デッドロック）は起きません。
- 状態の知らせ（`readStateChange`）はアダプターが自分のフラグを変えたときに 1 回だけ送ります。`stopRead()` を 2 回呼んでも `stopped` は 1 回です。

## 6. ライフサイクル

| きっかけ | プラグインがすること |
|---|---|
| アプリの起動（`load()`） | 2 つのアダプターを作る（SDK もここで作られる）。WebView を読み込み直しても呼ばれない |
| 裏に回った（`handleOnPause()`） | 両方の読み取りを止める。付属機器の接続は保つ。前面に戻っても自動では再開しない |
| 終わる（`handleOnDestroy()`） | 両方を `close()`（カメラは止める、付属機器は止めて切断） |
| WebView の読み込み直し（開発中のライブリロードなど） | ネイティブは動き続ける。store は `E_ALREADY_READING` を「読み取り中」として受け止める |

## 7. 資料の分担（手書きの設計書と Javadoc）

| 書くこと | どこに書くか | 出力 |
|---|---|---|
| 構成・クラスをまたぐ約束・状態遷移・シーケンス | この `docs/`（Markdown、Mermaid） | GitHub でそのまま読める |
| クラスごとの仕様（引数・戻り値・例外・スレッド） | Java の Javadoc コメント | `cd android && .\gradlew.bat classSpec` → `docs/class-spec/index.html` |
| JS の型の説明 | `src/externalreader/*.ts` の TSDoc コメント | エディターの補完で読む |

- クラス仕様書は生成物なのでコミットしません（`.gitignore` 済み）。必要なときに出力します。
- 約束（メソッド名・イベント名・エラーコード）を変えたら、Java・TypeScript・この文書の表を同じ PR で直します。
