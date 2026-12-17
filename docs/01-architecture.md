# 01. 構成（フォルダー・クラス・JS と Java の対応）

## 概要

- このリポジトリは **アプリ 1 つ（vue-project--261217）** だけでできています。`android/` は 1 か所だけで、プラグイン用・サンプル用の `android/` はありません。
- ネイティブの処理は **ExternalReader プラグイン 1 つ** にまとめ、アプリの `android/app/src/main/java` の中に直接置いています（npm のプラグインにはしません）。
- 外部 SDK は 2 つ（**カメラ用 SDK** と **付属機器用 SDK**、どちらも .aar）。SDK ごとに **Adapter（呼び方）と Mapper（値の変換）を 1 組ずつ** 持ちます。
- .aar は `android/app/libs/` に置きます。置いていない SDK は **空実装**（`android/app/src/stub/`）に自動で切り替わるので、SDK が届く前でもビルドできます。
- JS 側（`src/externalreader/`）の型は、Java のクラスと **同じ名前・同じファイル名** にしてあります。

## 前提

| 項目 | 決めたこと |
|---|---|
| 使うアプリ | vue-project--261217 の 1 つだけ。他のアプリへの配布・npm 公開はしない |
| Capacitor | 8 に固定。使うのは `@capacitor/core`・`@capacitor/cli`・`@capacitor/android` だけ（公式プラグインは使わない） |
| 対象 | Android のみ。minSdk 33（Android 13）以上、compileSdk・targetSdk 36 |
| 外部 SDK | カメラ用 SDK・付属機器用 SDK の 2 つ（.aar）。同時には使わない |
| 付属機器のつなぎ方 | BLE（Android 12 以上の新しい権限 `BLUETOOTH_SCAN`・`BLUETOOTH_CONNECT` だけを扱う） |
| プレビュー | 出さない（値だけを受け取る）。必要になったら別途検討 |

## フォルダー構成

```
capacitor-plugin-lab/                     ← アプリ vue-project--261217 そのもの
├─ package.json / capacitor.config.ts     Vue と Capacitor の設定
├─ src/
│  ├─ externalreader/                     ★ プラグインの JS 側（Java の externalreader/ と 1 対 1）
│  ├─ stores/reader.ts                    画面の状態（ExternalReader を呼ぶのはここだけ）
│  ├─ pages/ReaderPage.vue                画面
│  └─ components/                         画面の部品
├─ tests/                                 Vitest（store・画面・ブラウザ用実装）
├─ android/                               ★ Android Studio で開くのはここ（1 か所だけ）
│  └─ app/
│     ├─ build.gradle                     .aar の有無で空実装に切り替える・クラス仕様書（classSpec）
│     ├─ libs/                            ★ camera-sdk.aar / device-sdk.aar を置く
│     └─ src/
│        ├─ main/java/com/example/vueproject261217/
│        │  ├─ MainActivity.java          プラグインを登録する
│        │  ├─ externalreader/            ★ プラグイン本体と共通の型
│        │  ├─ camera/                    ★ CameraSdkAdapter・CameraSdkMapper
│        │  └─ device/                    ★ DeviceSdkAdapter・DeviceSdkMapper
│        └─ stub/                         SDK の空実装（.aar が無いときだけ使う）
│           ├─ camera/java/com/vendor/camerasdk/CameraSdk.java
│           └─ device/java/com/vendor/devicesdk/DeviceSdk.java
└─ docs/                                  資料（この文書など）。class-spec/ は classSpec の出力先
```

## 全体の形

```mermaid
flowchart TB
  subgraph Vue["Vue（WebView）"]
    Page["pages/ReaderPage.vue<br/>components/*.vue"] --> Store["stores/reader.ts"]
    Store --> JS["src/externalreader/<br/>ExternalReader（registerPlugin）"]
  end
  JS == "Capacitor Bridge" ==> Plugin
  subgraph Native["android/app（Java）"]
    Plugin["externalreader/<br/>ExternalReaderPlugin"]
    Plugin --> CA["camera/<br/>CameraSdkAdapter"]
    Plugin --> DA["device/<br/>DeviceSdkAdapter"]
    CA --- CM["camera/<br/>CameraSdkMapper"]
    DA --- DM["device/<br/>DeviceSdkMapper"]
    CA -. "ReaderListener" .-> Plugin
    DA -. "ReaderListener" .-> Plugin
  end
  CA --> CSDK["libs/camera-sdk.aar<br/>（無ければ stub/camera）"]
  DA --> DSDK["libs/device-sdk.aar<br/>（無ければ stub/device）"]
```

## 層ごとの役割と「知ってよいもの」

| 層 | 場所 | 役割 | import してよいもの |
|---|---|---|---|
| 画面 | `src/pages/`・`src/components/` | 表示と操作だけ | store、`@/externalreader` の型 |
| store | `src/stores/reader.ts` | 状態と判断（開始してよいか、どのエラーを出すか） | `@/externalreader` |
| プラグインの JS 側 | `src/externalreader/` | 型の定義と `registerPlugin`、ブラウザ用の実装 | `@capacitor/core` |
| プラグイン本体 | `externalreader/ExternalReaderPlugin` | JS の呼び出しを受ける・イベントを送る・排他・権限・ライフサイクル | Capacitor、`externalreader/` の型、2 つのアダプター |
| アダプター | `camera/CameraSdkAdapter`・`device/DeviceSdkAdapter` | SDK の呼び方とコールバックの受け方 | その SDK、`externalreader/` の型、自分のマッパー |
| マッパー | `camera/CameraSdkMapper`・`device/DeviceSdkMapper` | SDK の値 → プラグインの値 | その SDK、`externalreader/` の型 |
| SDK | `libs/*.aar`（無ければ `stub/`） | 物理的な読み取り | — |

**SDK のクラス（`com.vendor.*`）を import してよいのは、そのSDK のアダプターとマッパーだけ** です。プラグイン本体と JS は SDK の名前を知りません。だから SDK を差し替えても、変わるのはアダプターとマッパーだけで済みます（[04-replace-sdk.md](04-replace-sdk.md)）。

## Java のクラス一覧

| パッケージ | クラス | 役割 | JS に出るか |
|---|---|---|---|
| （直下） | `MainActivity` | `registerPlugin(ExternalReaderPlugin.class)` で登録する | — |
| `externalreader` | `ExternalReaderPlugin` | プラグイン本体（`@CapacitorPlugin(name = "ExternalReader")`） | ○ |
| | `ReaderAdapter` | 2 つのアダプターの共通の形（初期化・開始・停止・片付け） | — |
| | `ReaderListener` | アダプター → プラグインの知らせ（メソッド名 = イベント名） | — |
| | `ReaderCallback<T>` | 探す・つなぐの結果を 1 回だけ返す口 | — |
| | `ReaderSource` | `camera` / `device` | ○ |
| | `ReaderException` | メソッドの失敗とエラーコードの一覧 | ○ |
| | `ReadResult` | 読み取り結果（イベント `readResult`） | ○ |
| | `ReadError` | 読み取り中の一時的なエラー（イベント `readError`） | ○ |
| | `ReadStateChange` | 読み取りの状態の変化（イベント `readStateChange`） | ○ |
| | `ConnectionChange` | 付属機器の接続の変化（イベント `connectionChange`） | ○ |
| | `DeviceInfo` | 見つかった付属機器 | ○ |
| | `SdkInfo` | 2 つの SDK のバージョン | ○ |
| `camera` | `CameraSdkAdapter` / `CameraSdkMapper` | カメラ用 SDK を包む / 値を直す | — |
| `device` | `DeviceSdkAdapter` / `DeviceSdkMapper` | 付属機器用 SDK を包む / 値を直す | — |

各クラスの詳しい仕様は Javadoc から出力したクラス仕様書（`docs/class-spec/`、[05-build-and-run.md](05-build-and-run.md#クラス仕様書javadocを出力する)）を見てください。

## JS と Java の対応（名前は 1 対 1）

| TypeScript（`src/externalreader/`） | Java（`externalreader/`） | 中身 |
|---|---|---|
| `ExternalReaderPlugin.ts` の `ExternalReaderPlugin` | `ExternalReaderPlugin` | メソッド（`@PluginMethod` と同じ名前） |
| `ReaderSource.ts` の `ReaderSource` | `ReaderSource` | `'camera' \| 'device'` |
| `ReaderException.ts` の `ReaderException`・`ReaderErrorCode` | `ReaderException` とその定数 | `{ code, message }` |
| `ReadResult.ts` の `ReadResult`・`ReadFormat` | `ReadResult` と `FORMAT_*` | 読み取り結果 |
| `ReadError.ts` の `ReadError` | `ReadError` | 一時的なエラー |
| `ReadStateChange.ts` の `ReadStateChange`・`ReadState` | `ReadStateChange` と `READING`・`STOPPED` | 状態の変化 |
| `ConnectionChange.ts` の `ConnectionChange`・`ConnectionState`・`DisconnectReason` | `ConnectionChange` とその定数 | 接続の変化 |
| `DeviceInfo.ts` の `DeviceInfo` | `DeviceInfo` | 見つかった機器 |
| `SdkInfo.ts` の `SdkInfo` | `SdkInfo` | SDK のバージョン |
| `ExternalReaderWeb.ts`（JS だけ） | — | ブラウザ用の実装（空実装と同じ動き） |
| `index.ts`（JS だけ） | — | `registerPlugin('ExternalReader')` |
| — | `ReaderAdapter`・`ReaderListener`・`ReaderCallback`（Java だけ） | ネイティブの中だけで使う |

Java の各データクラスは `toJSObject()` を持ち、そのキー名が TypeScript の interface のプロパティ名と同じです。片方を変えたら、もう片方も同じ PR で変えます。

## 次に読むもの

- 動きの順番: [02-sequence-diagrams.md](02-sequence-diagrams.md)
- JS との約束・状態遷移・スレッド: [03-detailed-design.md](03-detailed-design.md)
- SDK を差し替える: [04-replace-sdk.md](04-replace-sdk.md)
