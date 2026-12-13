# 04. 実物の SDK に差し替える手順

## 変える場所・変えない場所

| 場所 | 変えるか | 内容 |
|---|---|---|
| `sdk/` | 不要になる | ダミーなので削除するか、残して比較用にする |
| `plugin/android/libs/` | **変える** | ベンダーの jar を置く（aar はここに置かない。[07](07-jar-and-aar.md)） |
| `plugin/android/build.gradle` | **変える** | 依存の書き方（ファイル名、Maven リポジトリ） |
| `app/android/build.gradle` | aar を Maven で使うときだけ変える | `allprojects.repositories` にメーカーの Maven リポジトリを追加する |
| `plugin/android/src/main/AndroidManifest.xml` | 確認する | SDK が求める権限を追加する |
| `ScannerSdkAdapter.java` | **変える** | SDK の初期化、開始、停止、コールバックの受け方 |
| `ScanResultMapper.java` | **変える** | SDK の結果の型を `ScanResultDto` に変換する |
| `MockScannerPlugin.java` | 少し変えることがある | 権限の別名、カメラプレビューの View を貼る処理など |
| `plugin/src/definitions.ts` | **変えない**（できるだけ） | JS の契約。変えると app に波及する |
| `plugin/src/web.ts` | そのまま | ブラウザでの開発用 |
| `app/` 全体 | **変えない** | ScannerPort より上は SDK を知らない |

## 手順

1. **SDK を置く**
   - jar の場合: `plugin/android/libs/` に置き、`build.gradle` を `implementation files('libs/<vendor>.jar')` にする。
   - aar の場合: `libs/` に置いて `files()` で参照すると、プラグインのビルド、および `app/android` で `.\gradlew.bat assembleDebug` を実行したときのビルドが失敗します（`Direct local .aar file dependencies are not supported`。このリポジトリで実際に確認済み）。メーカーの Maven リポジトリ、またはローカルの Maven リポジトリの形にして参照します。このリポジトリでは実際に jar と aar を切り替えられるようにしてあります。手順と落とし穴は [07-jar-and-aar.md](07-jar-and-aar.md) を見てください。
2. **権限を確認する**: SDK のドキュメントにある権限を `AndroidManifest.xml` と `@CapacitorPlugin(permissions = ...)` に追加する。
3. **ScannerSdkAdapter を書き換える**: `initialize` / `start` / `stop` / `isScanning` / `getVersion` の中身を、実物の SDK の呼び出しに置き換える。SDK のコールバックを受けて、`ScannerEvents` の 3 つのメソッドを呼ぶ。
4. **ScanResultMapper を書き換える**: SDK の形式名を `qr` / `ean13` / `code128` などの JS 用の名前へ変換する。新しい形式が増えた場合は、`definitions.ts` の `ScanFormat` にも追加する（契約の変更になるので、意識して行う）。
5. **テストを直す**: `ScanResultMapperTest` と `ScannerSdkAdapterTest` を実物の SDK に合わせる。SDK が Android に依存していて JUnit で動かない場合は、アダプターのテストを Android 端末上のテスト（`androidTest`）に移す。
6. **ビルドと確認**: `npx cap sync android` を実行してから、端末で確認する（[05-build-and-run.md](05-build-and-run.md)）。

## ライセンスキーについて

- 今回のダミー SDK は `initialize(licenseKey)` で `MOCK-` で始まるキーだけを受け付けます。
- 値は `app/.env` の `VITE_SCANNER_LICENSE_KEY` から読みます（`.env` は git に入れず、`.env.example` をコピーして作る）。
- **`.env` の値はビルド時にアプリの JS に埋め込まれるため、APK を分解すれば読めます。秘密にはなりません。** 実物の SDK のキーは、多くの場合アプリのパッケージ名と結び付けて発行されます。そのため「埋め込んでも他のアプリでは使えない」ことが前提です。本当に秘密にしたい値は、アプリに入れずサーバー側で扱います。

## ありがちな差異と対処

| 実物の SDK の特徴 | 対処する場所 |
|---|---|
| カメラのプレビューを画面に表示する必要がある | `MockScannerPlugin` で View を作り、WebView の下か上に重ねる（UI スレッドで行う）。JS に `showPreview` などのメソッドを追加する |
| `Activity` や `Context` を要求する | `MockScannerPlugin` から `getContext()` / `getActivity()` をアダプターに渡す |
| コールバックが UI スレッドで来る | そのままでよい（`notifyListeners` はどのスレッドからでも呼べる） |
| 初期化が非同期（コールバックで完了を知らせる） | `initialize` の `PluginCall` を保持し、完了コールバックで `call.resolve()` する |
