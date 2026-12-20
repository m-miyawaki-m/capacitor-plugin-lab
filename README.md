# vue-project--261217（capacitor-plugin-lab）

Vue 3 + Vuetify 4 のアプリから、**カメラ用 SDK** と **付属機器用 SDK**（どちらも .aar）を、自作の Capacitor 8 プラグイン **ExternalReader** 1 つで使うためのリポジトリです。

- 使うアプリは 1 つ（vue-project--261217）だけ。他のアプリへの配布・npm 公開はしません。
- Capacitor は 8 に固定し、`@capacitor/core`・`@capacitor/cli`・`@capacitor/android` だけを使います（公式プラグインは使いません）。
- `android/` は 1 か所だけです。プラグインはアプリの `android/app` の中に直接置いています。
- SDK の .aar が無くても、空実装に切り替わってビルドできます。

## 構成図

```
capacitor-plugin-lab/                       = アプリ vue-project--261217
├─ src/
│  ├─ externalreader/                       プラグインの JS 側（Java と同じ名前の型）
│  │   ├─ ExternalReaderPlugin.ts           メソッドとイベントの定義
│  │   ├─ ReadResult.ts / ReadError.ts / ReadStateChange.ts / ConnectionChange.ts
│  │   ├─ DeviceInfo.ts / SdkInfo.ts / ReaderSource.ts / ReaderException.ts
│  │   ├─ ExternalReaderWeb.ts              ブラウザ用（空実装と同じ動き）
│  │   └─ index.ts                          registerPlugin('ExternalReader')
│  ├─ stores/reader.ts                      画面の状態（プラグインを呼ぶのはここだけ）
│  ├─ pages/ReaderPage.vue、components/     画面
├─ tests/                                   Vitest
├─ android/                                 ← Android Studio で開くのはここだけ
│  └─ app/
│     ├─ build.gradle                       .aar の有無で空実装に切り替え・classSpec（Javadoc）
│     ├─ libs/                              camera-sdk.aar / device-sdk.aar を置く
│     └─ src/
│        ├─ main/java/com/example/vueproject261217/
│        │  ├─ MainActivity.java            プラグインを登録
│        │  ├─ externalreader/              ExternalReaderPlugin・ReaderAdapter・ReadResult など
│        │  ├─ camera/                      CameraSdkAdapter・CameraSdkMapper
│        │  └─ device/                      DeviceSdkAdapter・DeviceSdkMapper
│        └─ stub/                           SDK の空実装（.aar が無いときだけ使う）
│           ├─ camera/java/…/CameraSdk.java
│           └─ device/java/…/DeviceSdk.java
└─ docs/                                    資料
```

```mermaid
flowchart LR
  Page["画面<br/>ReaderPage.vue"] --> Store["stores/reader.ts"]
  Store --> JS["src/externalreader<br/>ExternalReader"]
  JS == "Capacitor Bridge" ==> Plugin["ExternalReaderPlugin<br/>(externalreader/)"]
  Plugin --> CA["CameraSdkAdapter<br/>+ CameraSdkMapper"]
  Plugin --> DA["DeviceSdkAdapter<br/>+ DeviceSdkMapper"]
  CA --> CS["camera-sdk.aar<br/>（無ければ空実装）"]
  DA --> DS["device-sdk.aar<br/>（無ければ空実装）"]
```

## SDK を差し替えるとき触るファイル

| SDK | 1. 置く | 2. 書き換える | 3. 直すか消す（空実装） |
|---|---|---|---|
| カメラ用 | `android/app/libs/camera-sdk.aar` | `android/app/src/main/java/com/example/vueproject261217/camera/CameraSdkAdapter.java`<br/>`android/app/src/main/java/com/example/vueproject261217/camera/CameraSdkMapper.java` | `android/app/src/stub/camera/java/com/vendor/camerasdk/CameraSdk.java` |
| 付属機器用 | `android/app/libs/device-sdk.aar` | `android/app/src/main/java/com/example/vueproject261217/device/DeviceSdkAdapter.java`<br/>`android/app/src/main/java/com/example/vueproject261217/device/DeviceSdkMapper.java` | `android/app/src/stub/device/java/com/vendor/devicesdk/DeviceSdk.java` |
| 必要なときだけ | — | `android/app/src/main/AndroidManifest.xml`（権限）<br/>`android/app/build.gradle`（.aar のファイル名・SDK が要る依存ライブラリ） | — |

**触らなくてよいファイル**: `externalreader/` の Java、`src/externalreader/` の TypeScript、store、画面。JS に見える形（メソッド・イベント・エラーコード）を変えるときだけ、Java と TypeScript を同じ名前でそろえて直します。手順は [04-replace-sdk.md](docs/04-replace-sdk.md)。

## 最短の起動手順（Windows / PowerShell）

```powershell
copy .env.example .env
npm install
npm test
npm run dev                 # ブラウザで確認（端末なし）
npm run android             # ビルドして android/ に反映（npx cap sync android）
npx cap run android         # USB 接続した実機で実行（または Android Studio で android/ を開いて実行）
```

クラス仕様書（Javadoc）: `cd android; .\gradlew.bat classSpec` → `docs/class-spec/index.html`

## ドキュメント

1. [構成（フォルダー・クラス・JS と Java の対応）](docs/01-architecture.md)
2. [シーケンス図集（初期化・読み取り・探す／つなぐ・切り替え・電波切れ・ライフサイクル・失敗）](docs/02-sequence-diagrams.md)
3. [詳細設計（JS との約束・エラーコード・状態遷移・スレッドと排他・資料の分担）](docs/03-detailed-design.md)
4. [SDK を差し替える（.aar を入れる）](docs/04-replace-sdk.md)
5. [ビルドと実行・クラス仕様書の出力・テスト（Windows）](docs/05-build-and-run.md)
6. [Capacitor でネイティブから JS へ値を届ける方法](docs/06-capacitor-events.md)
7. [アーキテクチャの考え方（版・WebView・物理層・UI 層・外部連携）](docs/07-architecture-principles.md)
8. [Android アプリのロガーの考え方（調査段階）](docs/08-logging-approach.md)
9. [USB の実機アプリと PC の Prism モックをつなぐ（設計段階）](docs/09-prism-mock-connection.md)
10. [本番のアプリを作るときの工程別 TODO](docs/10-implementation-todo.md)
11. [Android のサンプルコードを Capacitor プラグインに変換する方法（0. 全体マップ・1. Plugin クラスの使い方）](docs/11-android-sample-to-plugin.md)
12. [Activity → Plugin 移行 マッピング表・動作確認票](docs/12-activity-to-plugin-mapping.md)（記入用 Excel: [docs/migration/activity-to-plugin-mapping.xlsx](docs/migration/activity-to-plugin-mapping.xlsx)）

## 版

Capacitor 8.7.1 / compileSdk・targetSdk 36 / minSdk 33（Android 13 以上） / JDK 21 / Node 22 / Vue 3.5 / Vuetify 4.3 / Pinia 4.1
