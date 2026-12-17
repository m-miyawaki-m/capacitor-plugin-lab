# 05. ビルドと実行（Windows）

## 概要

- プロジェクトは 1 つだけです。コマンドはリポジトリの直下で打ち、**Android Studio で開くのは `android/`** の 1 か所だけです。
- SDK の .aar が無くても、空実装でビルド・実行できます（画面のバージョン表示が `-stub` になります）。
- クラス仕様書（Javadoc）は `android` で `.\gradlew.bat classSpec` を実行すると `docs/class-spec/index.html` に出力されます。

## 必要なもの

| もの | 版 | 確認コマンド |
|---|---|---|
| Node.js | 22 系（22.14 以上） | `node -v` |
| JDK | 21（Android Studio 付属のものでよい） | `java -version` |
| Android SDK | platform 36、build-tools 36.x、platform-tools | Android Studio の SDK Manager |
| 実機 | Android 13（API 33）以上、USB 接続 | `adb devices` |

`ANDROID_HOME` を設定していない場合は、`android/local.properties` を作ります（git には入れません）。

```properties
sdk.dir=C\:\\Users\\<ユーザー名>\\AppData\\Local\\Android\\Sdk
```

## どのフォルダーを開くか

| 使う道具 | 開くフォルダー | 用途 |
|---|---|---|
| VSCode | リポジトリの直下 | Vue・TypeScript・資料の編集、`npm` のコマンド |
| Android Studio | `android/` | Java の編集、実機での実行、Logcat、Gradle の同期 |

`npx cap open android` でも `android/` が開きます。プラグイン用・SDK 用の別の Gradle プロジェクトはありません。

## 初回のセットアップ

```powershell
copy .env.example .env      # SDK のライセンスキー（届くまでは例の値のままでよい）
npm install
npm test                    # Vitest（store・画面・ブラウザ用実装）
npm run android             # = npm run build && npx cap sync android
```

## ブラウザで画面を作る

```powershell
npm run dev
```

`src/externalreader/ExternalReaderWeb.ts`（空実装と同じ動き）が使われます。端末は要りません。

## USB 接続した実機で動かす

1. 端末の「開発者向けオプション」で **USB デバッグ** を有効にし、USB でつないで許可する。
2. `adb devices` で `device` と表示されることを確かめる。
3. 次のどちらかで実行する。

   ```powershell
   npm run android
   npx cap run android --target <adb devices に出た ID>
   ```

   または Android Studio で `android/` を開き、実行ボタンを押す（先に `npm run android` で Web の成果物を入れておく）。

4. ログを見る: Android Studio の Logcat で `Capacitor` を絞り込む。PC の Chrome で `chrome://inspect` を開くと、WebView のコンソールも見られる。

### 確認すること（空実装のとき）

| # | 操作 | 期待 |
|---|---|---|
| 1 | 起動 | 右上に `カメラ 0.0.0-stub / 付属機器 0.0.0-stub` |
| 2 | カメラを選んで「開始」 | カメラの権限ダイアログ → 許可すると `STUB-CAMERA-0001` が 1 件増える |
| 3 | 「停止」 | 状態が「停止中」 |
| 4 | 付属機器を選んで「探す」 | Bluetooth の権限ダイアログ → `Stub Device` が出る |
| 5 | 「接続」→「開始」 | 接続済みになり、`STUB-DEVICE-0001` が 1 件増える |
| 6 | 読み取り中にホームへ戻る → 戻る | 状態が「停止中」になっている（自動では再開しない） |
| 7 | 権限を拒否して「開始」 | 「許可を求める」ボタンと `PERMISSION_DENIED` が出る |

## 変更したときにやること

| 変えた場所 | やること |
|---|---|
| `src/`（Vue・TS） | `npm run android` → 実行 |
| `android/app/src/main/java/`（Java） | Android Studio で実行（または `npx cap run android`） |
| `android/app/libs/` に .aar を置いた・外した | Android Studio で Gradle を同期（[04](04-replace-sdk.md)） |
| `capacitor.config.ts` | `npx cap sync android` |

`npx cap sync` は `android/capacitor.settings.gradle` と `android/app/capacitor.build.gradle` を書き直します。この 2 つは手で編集しません（ExternalReader はアプリの中のクラスなので、ここには何も足されません。登録は `MainActivity` で行っています）。

## クラス仕様書（Javadoc）を出力する

```powershell
cd android
.\gradlew.bat classSpec
start ..\docs\class-spec\index.html
```

`npm run docs:java` でも同じです。

- 対象は `com.example.vueproject261217` 以下（ExternalReader プラグイン・camera・device）。package-private まで載せます。SDK の空実装は載せません。
- 書き方の誤り（閉じていないタグなど）は警告になります。説明の書き漏れは警告にしません。
- 出力（`docs/class-spec/`）は生成物なのでコミットしません。
- 設定は `android/app/build.gradle` の末尾（`classSpec` タスク）にあります。

## テスト

| 種類 | コマンド | 確かめること |
|---|---|---|
| store | `npm test`（`tests/readerStore.test.ts`） | 初期化の順番、権限、切り替え、電波切れ、エラーの出し方 |
| 画面 | `npm test`（`tests/ReaderPage.test.ts`） | ボタンからプラグインが呼ばれ、イベントが画面に出る |
| ブラウザ用実装 | `npm test`（`tests/externalReaderWeb.test.ts`） | 空実装と同じ約束で動く |
| 型 | `npm run typecheck` | Vue と TS の型 |
| Java | Android Studio でビルド（または `.\gradlew.bat assembleDebug`） | コンパイルが通る |
| 実機 | 上の「確認すること」 | 権限・ライフサイクル・付属機器 |
