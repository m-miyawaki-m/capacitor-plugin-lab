# 04. SDK を差し替える（.aar を入れる）

## 概要

- 触るのは **SDK 1 つにつき 3〜4 ファイル** です。プラグイン本体・JS・画面は触りません。
  1. `android/app/libs/` に .aar を置く（`camera-sdk.aar` / `device-sdk.aar`）
  2. その SDK の **Adapter** を、本物の API の呼び方に合わせて書き換える
  3. その SDK の **Mapper** を、本物の値の表し方に合わせて書き換える
  4. 空実装（`android/app/src/stub/...`）を、本物と同じ形に直すか削除する
- .aar を置くと、`android/app/build.gradle` が自動で空実装を外し、.aar を依存に足します。
- JS に見える形（メソッド・イベント・エラーコード）を変えずに済めば、ここで作業は終わりです。

## SDK を差し替えるとき触るファイル

| SDK | 置くファイル | 書き換えるファイル | 空実装（直すか消す） |
|---|---|---|---|
| カメラ用 | `android/app/libs/camera-sdk.aar` | `android/app/src/main/java/com/example/vueproject261217/camera/CameraSdkAdapter.java`<br/>`.../camera/CameraSdkMapper.java` | `android/app/src/stub/camera/java/com/vendor/camerasdk/CameraSdk.java` |
| 付属機器用 | `android/app/libs/device-sdk.aar` | `android/app/src/main/java/com/example/vueproject261217/device/DeviceSdkAdapter.java`<br/>`.../device/DeviceSdkMapper.java` | `android/app/src/stub/device/java/com/vendor/devicesdk/DeviceSdk.java` |
| 共通（必要なときだけ） | — | `android/app/src/main/AndroidManifest.xml`（権限）<br/>`android/app/build.gradle`（.aar の名前を変えたいとき・SDK が別のライブラリを要るとき） | — |

触らないファイル: `externalreader/` の Java、`src/externalreader/` の TypeScript、`src/stores/`、画面。

## 手順

### 1. .aar を置く

```
android/app/libs/camera-sdk.aar   ← メーカーのファイル名が違っても、この名前にして置く
android/app/libs/device-sdk.aar
```

Gradle を同期すると、次のように出ます（Android Studio の Build ウィンドウ、または `gradlew` の出力）。

```
[ExternalReader] camera SDK = camera-sdk.aar
[ExternalReader] device SDK = 空実装 (src/stub/device/java)
```

- 名前を変えたくないときは、`android/app/build.gradle` の `sdkAars` のファイル名を書き換えます。
- .aar が別のライブラリ（例: `androidx.camera`）に依存しているときは、メーカーの資料にある依存を `android/app/build.gradle` の `dependencies` に足します（ローカルの .aar は依存を自動では連れてこないため）。

### 2. Adapter を書き換える

本物の SDK の資料を見ながら、SDK を呼んでいる部分だけを直します。**public のメソッドの形（`ReaderAdapter` の形と、付属機器の `findDevices` / `connect` / `disconnect`）は変えません。**

| Adapter で直すところ | カメラ（`CameraSdkAdapter`） | 付属機器（`DeviceSdkAdapter`） |
|---|---|---|
| import | `com.vendor.camerasdk.*` → 本物のパッケージ | `com.vendor.devicesdk.*` → 本物のパッケージ |
| SDK を作る | `new CameraSdk(context)` | `new DeviceSdk(context)` |
| 初期化 | `sdk.init(key)` | `sdk.init(key)` |
| 開始・停止 | `startScan(callback)` / `stopScan()` | `startTrigger(callback)` / `stopTrigger()` |
| 探す・つなぐ | — | `discover(...)` / `connect(...)` / `disconnect()` |
| コールバック | `ScanCallback` | `DiscoveryCallback` / `ConnectionCallback` / `DataCallback` |

守ること:

- SDK の例外・エラー番号は、必ず Mapper で `ReaderException` / `ReadError` に直す（SDK の型をプラグインに漏らさない）。
- `readStateChange` は、アダプターの `reading` を変えたときに 1 回だけ送る。
- 本物の SDK がコールバックを UI スレッドで呼んでも、そのまま `listener` に渡してよい。
- 本物の SDK が Activity を要る場合は、`ExternalReaderPlugin.load()` で `getActivity()` を渡すようにコンストラクタを変える（プラグインで変わるのはこの 1 行だけ）。

### 3. Mapper を書き換える

| Mapper で直すところ | 例 |
|---|---|
| 形式（`toFormat`） | SDK の番号・名前 → `qr` / `ean13` / `code128` / `datamatrix` / `unknown` |
| 時刻 | SDK の時刻の形 → ISO 8601（UTC） |
| エラー（`toReaderException` / `toReadError`） | SDK のエラー番号 → `ReaderException` の定数 |
| 切断の理由（付属機器） | SDK の理由 → `requested` / `linkLost` |

新しい形式やエラーが要るときだけ、下の [「JS に見える形を変えるとき」](#js-に見える形を変えるとき) に進みます。

### 4. 空実装を直す（または消す）

.aar を置いている間、空実装はビルドに入りません。ただし .aar が無い人・環境（別の PC、CI）では空実装が使われるので、Adapter が呼ぶメソッドがそろっていないとビルドが失敗します。

- .aar をリポジトリにコミットして全員が使う → 空実装は消してよい（`android/app/build.gradle` の切り替えはそのままでよい）。
- .aar を配らない人がいる → 空実装を本物の SDK と同じパッケージ・クラス・メソッドの形に直す（中身は空でよい。Adapter が呼ぶものだけでよい）。

### 5. 確かめる

1. Android Studio で `android/` を開き、Gradle を同期する（上のログで .aar が選ばれたことを確かめる）
2. `npm run android`（ビルドして `npx cap sync android`）→ 実機で実行
3. 画面右上の SDK のバージョンが `-stub` でなくなっていること
4. 読み取り・切り替え・付属機器の電波切れ・アプリを裏に回す、を実機で試す（[02](02-sequence-diagrams.md) の流れどおりにイベントが届くか）

## JS に見える形を変えるとき

本物の SDK に合わせて、新しい値（形式・エラーコード・結果の項目）を JS に出したくなったら、次をまとめて同じ PR で直します。

| 変えるもの | Java | TypeScript | 文書 |
|---|---|---|---|
| 形式を足す | `ReadResult.FORMAT_*` | `ReadResult.ts` の `ReadFormat` | [03](03-detailed-design.md) の 2 章 |
| エラーコードを足す | `ReaderException` の定数 | `ReaderException.ts` の `ReaderErrorCode` | [03](03-detailed-design.md) の 3 章 |
| 結果の項目を足す | `ReadResult` のフィールドと `toJSObject()` | `ReadResult.ts` の interface | [03](03-detailed-design.md) の 2 章 |
| メソッドを足す | `ExternalReaderPlugin` の `@PluginMethod` | `ExternalReaderPlugin.ts`、`ExternalReaderWeb.ts` | [02](02-sequence-diagrams.md)・[03](03-detailed-design.md) |
