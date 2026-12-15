# 08. 人が順に確かめるためのガイド

Capacitor プラグインを作って、ネイティブの SDK とつなぎ、アプリに載せるまでを、**人が 1 段ずつ確かめながら** 進めるためのガイドです。各ステップの「確認」の欄にチェックを入れながら進めてください。

前提: Windows、Node 22、JDK 21、Android SDK（platform 36）、Android 13 以上の実機（USB 接続）。

---

## 第 0 部　準備（クローンした直後に 1 回だけ）

git に入っていないファイル（`node_modules`、`dist`、`.env`、`local.properties`）を用意します。PowerShell で、リポジトリのフォルダーから順に実行します。

```powershell
git clone -b feat/initial-impl https://github.com/m-miyawaki-m/capacitor-plugin-lab.git
cd capacitor-plugin-lab

# 1. Android SDK の場所（ANDROID_HOME を設定していない場合）。<ユーザー名> は自分のものに置き換える
$sdk = 'sdk.dir=C\:\\Users\\<ユーザー名>\\AppData\\Local\\Android\\Sdk'
Set-Content plugin\android\local.properties $sdk
Set-Content app\android\local.properties $sdk
Set-Content sdk-aar\local.properties $sdk

# 2. プラグイン（app はビルド済みのプラグインを参照するので、先にこちら）
cd plugin
npm install
npm run build
cd ..

# 3. アプリ
cd app
copy .env.example .env          # ライセンスキー。ないと E_LICENSE_INVALID になる
npm install
npm run build
npx cap sync android
cd ..
```

確認:
- [ ] `plugin\dist\` と `app\dist\` ができている
- [ ] `app\.env` に `VITE_SCANNER_LICENSE_KEY=MOCK-LAB-0001` がある
- [ ] `npx cap sync android` の出力に `capacitor-mock-scanner` が出た
- [ ] `java -version` が 21 になっている（違う場合は `JAVA_HOME` を JDK 21 にする）

詳しい説明は [05-build-and-run.md](05-build-and-run.md) にあります。

---

## 第 1 部　全体像をつかむ

### 1-1. 登場するもの

| もの | 役割 | このリポジトリでの場所 |
|---|---|---|
| SDK | 実際の処理（カメラ読み取りなど）を行う、メーカーのライブラリ | `sdk/`（jar）、`sdk-aar/` → `vendor-maven/`（aar） |
| プラグイン（Android 側） | SDK を呼び、結果を JS に送る Java のコード | `plugin/android/` |
| プラグイン（JS 側） | 画面から呼ぶ API の形（型）と、ブラウザ用のダミー | `plugin/src/` |
| Capacitor Bridge | JS とネイティブの間で、呼び出しと結果を運ぶ | Capacitor 本体 |
| アプリ | Vue の画面。プラグインを呼ぶ | `app/` |

### 1-2. 値の流れ

```
画面 →（呼び出し）→ プラグインの JS → Bridge → プラグインの Java → SDK
画面 ←（イベント）← プラグインの JS ← Bridge ← プラグインの Java ← SDK（読み取るたび）
```

確認:
- [ ] [01-architecture.md](01-architecture.md) の層の図を読み、「プラグインを import してよいのは 1 ファイルだけ」の理由を説明できる
- [ ] [03-capacitor-events.md](03-capacitor-events.md) を読み、「Promise」と「イベント」の使い分けを説明できる

---

## 第 2 部　Capacitor プラグインを作る

### 2-1. 雛形を作る

**このリポジトリでは実施済みです。** 新しくプラグインを作るときの手順として読んでください。試す場合は、このリポジトリの外の空のフォルダーで実行します（中で実行すると、既存の `plugin/` とぶつかります）。

```powershell
npx @capacitor/create-plugin@0.22.0 plugin `
  --name capacitor-mock-scanner `
  --package-id com.example.mockscanner.plugin `
  --class-name MockScanner `
  --android-lang java
```

- **雛形を作るツールの版を指定する。** 最新版は Capacitor 9 向けの雛形を作ります（2026 年 12 月時点）。Capacitor 8 にするなら `0.22.0` を使います。
- PowerShell で `--description "..."` のように空白を含む値を渡すと、引用符が崩れることがあります。生成された `package.json` を必ず見てください。

確認:
- [ ] `plugin/package.json` の `@capacitor/core` と `@capacitor/android` が `^8` になっている
- [ ] iOS を使わないなら、`ios/`、`Package.swift`、`*.podspec` を消し、`package.json` の `files` と `capacitor.ios` からも外した

### 2-2. JS の API（契約）を決める：`plugin/src/definitions.ts`

ここが **画面とネイティブの約束** です。実物の SDK に替えても変えないつもりで決めます。

決めること:
- メソッド名、引数、戻り値
- イベント名と、イベントで届くデータの形
- 失敗したときの `code`（例: `E_NOT_INITIALIZED`、`PERMISSION_DENIED`）
- SDK 固有の名前を出さない（`QR_CODE` ではなく `qr`）

確認:
- [ ] 全メソッドに「何をするか・呼ぶ順番・失敗コード」のコメントがある
- [ ] `npm run build` を実行すると、コメントから `plugin/README.md` の API の章が作られる

### 2-3. ブラウザ用のダミーを書く：`plugin/src/web.ts`

端末なしで画面を作るためのものです。ネイティブと同じイベントを流します。

- `registerPlugin` の `web:` に渡す読み込み関数は、**同じインスタンスを返すように** します（[03 のハマりどころ](03-capacitor-events.md#ハマりどころweb-実装が複数できてしまう)）。

確認:
- [ ] `npm test`（Vitest）が通る

### 2-4. Android 側を書く：`plugin/android/src/main/java/...`

| クラス | 書くこと | Capacitor に依存してよいか |
|---|---|---|
| `MockScannerPlugin` | `@CapacitorPlugin`、`@PluginMethod`、`notifyListeners`、権限、`handleOnPause` | ○（ここだけ） |
| `ScannerSdkAdapter` | SDK の呼び出しとコールバックの受け取り | × |
| `ScanResultMapper` | SDK の型 → JS 用の形 | × |

- 権限は `@CapacitorPlugin(permissions = @Permission(alias = "camera", strings = { Manifest.permission.CAMERA }))` で宣言し、`plugin/android/src/main/AndroidManifest.xml` にも `<uses-permission>` を書きます。
- `checkPermissions` と `requestPermissions` は、基底クラスの標準の実装がそのまま使えます。
- `java.time` は API 26 以上の機能なので、minSdk 24 ではそのままでは使えません（日付は `SimpleDateFormat`）。core library desugaring を有効にすれば使えますが、アプリ側でも設定が必要です。（2026-12-15 追記: Android 13 以上だけを対象にしたので、今の minSdk は 33 です。`java.time` もそのまま使えます）

確認:
- [ ] `cd plugin\android` → `.\gradlew.bat build test` が `BUILD SUCCESSFUL`
- [ ] Capacitor の import（`com.getcapacitor`）が `MockScannerPlugin.java` にしかない

---

## 第 3 部　SDK とつなぐ

### 3-1. どの形で SDK が届いたかを確かめる

| 届いた形 | やること | 詳しく |
|---|---|---|
| jar | `plugin/android/libs/` に置き、`implementation files('libs/x.jar')` | このリポジトリの既定 |
| aar（Maven リポジトリあり） | プラグインに `implementation 'グループ:名前:版'`、プラグインとアプリの両方にリポジトリを書く | [07 の 2・3 章](07-jar-and-aar.md) |
| aar（ファイルだけ） | ローカルの Maven リポジトリの形にしてから、上と同じ | [07 の 5 章](07-jar-and-aar.md) |

確認:
- [ ] aar を `libs/` に置いて `files()` で参照していない（**ビルドエラーになる**）
- [ ] aar の場合、メーカーのドキュメントで「依存ライブラリ」「必要な権限」「minSdk」を書き出した

### 3-2. jar ⇔ aar を切り替えて確かめる（このリポジトリで練習）

jar も aar（`vendor-maven/`）もコミット済みなので、そのまま試せます。SDK のソースを変えたときだけ、作り直しが必要です（`sdk` で `.\gradlew.bat copyJarToPlugin`、`sdk-aar` で `.\gradlew.bat publishReleasePublicationToVendorRepository`）。

端末を USB でつないでから、jar → aar の順に、ビルド・権限の確認・端末へのインストールを行います。

```powershell
cd app\android
$aapt2 = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.1.0\aapt2.exe"   # 36.1.0 は入っている版に合わせる

# ① jar
.\gradlew.bat installDebug -PmockScannerSdk=jar
& $aapt2 dump permissions app\build\outputs\apk\debug\app-debug.apk
#   → 端末でアプリを開き、別のターミナルで adb logcat -s System.out を見ながら「開始」

# ② aar
.\gradlew.bat installDebug -PmockScannerSdk=aar
& $aapt2 dump permissions app\build\outputs\apk\debug\app-debug.apk
#   → もう一度アプリを開き直して「開始」
```

`installDebug` は端末に入れるだけで、起動はしません。端末でアプリを開いてください。

確認:
- [ ] それぞれのビルドの出力に `[capacitor-mock-scanner] SDK = jar` / `SDK = aar` と出る
- [ ] ②のときだけ、権限の一覧に `android.permission.VIBRATE` が増える（`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` はどちらでも出る。androidx が追加するもの）
- [ ] logcat の `[MockScannerSdk] initialized ...` の行に、①では `packaging jar`、②では `packaging aar` と出る
- [ ] どちらでも、プラグインの Java と JS は 1 行も変えていない

`npx cap run android` で起動する場合は `-P` を渡せないので、`app/android/gradle.properties` の最後の行（`#mockScannerSdk=aar`）の `#` を外してから実行します。

---

## 第 4 部　アプリに載せて実機で確かめる

### 4-1. ビルドの順番

```
sdk（jar）または sdk-aar（aar） → plugin（npm run build） → app（npm run build） → npx cap sync android → APK
```

| 変えた場所 | やり直す範囲 |
|---|---|
| SDK | jar: `copyJarToPlugin` / aar: `publish...` → `npx cap sync android` → APK |
| プラグインの Java | APK だけ（アプリの Gradle がプラグインも一緒にビルドする） |
| プラグインの TS | `plugin` で `npm run build` → `app` で `npm run build` → `npx cap sync android` |
| 画面 | `app` で `npm run build` → `npx cap sync android` |

確認:
- [ ] 画面を変えたのに実機の表示が変わらないときは、`npm run build` と `npx cap sync` を忘れていないか見る

### 4-2. 実機で確かめる項目

`adb devices` で端末が `device` と出てから、`npx cap run android` で起動します（SDK の形は `app/android/gradle.properties` の設定に従います。既定は jar）。

- [ ] アプリバーに `SDK v1.0.0` と出る
- [ ] 開始でカメラ権限のダイアログが出る → 許可すると結果が 1 秒ごとに増える
- [ ] 開始を素早く 2 回押しても、エラーが出ない
- [ ] ときどき `E_SENSOR_TIMEOUT` が出ても、読み取りは続く
- [ ] 停止で止まり、状態が `STOPPED` になる
- [ ] 読み取り中にホームへ戻り、アプリに戻ると `STOPPED` になっている（自動では再開しない）
- [ ] 権限を拒否すると「許可を求める」ボタンが出る（試すときは、設定アプリでアプリの権限をいったん外す）
- [ ] `adb logcat -s System.out` に `[MockScannerSdk]` のログが流れる

---

## 第 5 部　懸念点（実物の SDK を組み込む前に確認すること）

### 5-1. SDK・メーカーとの調整

| 懸念 | なぜ問題か | 確認すること |
|---|---|---|
| 配布の形（jar / aar / Maven） | 組み込み方とビルドの設定が変わる | Maven リポジトリがあるか、認証が必要か |
| 依存ライブラリと、その版 | AndroidX・Kotlin・CameraX の版が Capacitor やアプリとぶつかる | 依存の一覧と、必須の版 |
| minSdk / targetSdk | アプリの minSdk 24 より高いとビルドできない | SDK の要求する版 |
| 必要な権限 | aar の権限がアプリに自動で入る。ストアの審査や利用者への説明に関わる | 権限の一覧、外してよいもの |
| ライセンスキー | APK から読めるので秘密にはならない | パッケージ名に結び付いているか、期限、更新の手順 |
| カメラのプレビュー表示 | WebView の上か下に、ネイティブの View を重ねる必要がある | SDK が View を出すのか、画像だけ返すのか |
| スレッド | コールバックがどのスレッドで来るか。UI スレッドが必要な処理があるか | ドキュメント、サンプルコード |
| ライフサイクル | 裏に回ったとき・画面回転・別アプリがカメラを使用中のときの振る舞い | onPause / onResume で必要な処理 |
| ネイティブライブラリ（`.so`） | CPU の種類が合わないと動かない。エミュレータでは動かないことがある | 対応する ABI |
| 難読化 | リリースビルドで SDK のクラスが消えて落ちる | `consumer-rules` が aar に入っているか |
| iOS | Android だけで済むか。iOS 版の SDK はあるか | 今回は対象外 |

### 5-2. このリポジトリの作りの上での懸念

| 懸念 | 今の状態 |
|---|---|
| JS の API（`definitions.ts`）を変えると、アプリ側に波及する | 実物に替えても変えない前提で作ってある。形式が増えたら `ScanFormat` に追加する |
| ブラウザ用のダミーと実機で、振る舞いが少し違う | 数値でない間隔などを、Android は既定値で動かし、ブラウザはエラーにする（アプリが事前に確認しているので画面からは起きない） |
| 実機での確認がまだ | 第 4 部のチェックを実施する |

---

## 第 6 部　ビルド時の注意

| 注意 | 内容 |
|---|---|
| Gradle の版を勝手に上げない | Capacitor 8 は Gradle 8.14.3 + AGP 8.13。VSCode が「Upgrade Gradle to 9.x」を勧めてきても押さない。Gradle 9.6 以降では AGP 8 が動かない |
| ビルドに使う Java は 21 | `java -version` で 21 になっているか。Java 25 では Gradle 8.14 が動かない |
| WSL と Windows の npm を混ぜない | node_modules の中身が OS ごとに違う。このリポジトリは Windows の npm で入れている |
| `local.properties` | `ANDROID_HOME` がないときは、各 Android プロジェクトに `sdk.dir=...` を書く（git に入れない） |
| `npx cap sync` を忘れない | 画面やプラグインの TS を変えたら、`npm run build` → `npx cap sync android` |
| `app/android/build.gradle` は自分で管理する | `cap sync` で上書きされない。aar 用のリポジトリはここに書く |
| `capacitor.settings.gradle` は手で直さない | `cap sync` のたびに作り直される（先頭に「DO NOT EDIT」とある） |
| `vendor-maven/` は手で編集しない | 中のファイルにはチェックサムが付いているので、編集すると合わなくなる。作り直すときは `sdk-aar` の publish を使う（`maven-metadata.xml` やチェックサムが更新されるので、まとめてコミットする）。git では改行を変換しない設定にしてある（`.gitattributes`） |
| PowerShell で `npm run dev -- --host` が効かない | PowerShell が `--` を取り除くことがある。`npx vite --host 127.0.0.1` のように直接起動する |
| aar を `libs/` に置かない | `Direct local .aar file dependencies are not supported` でビルドが止まる |

---

## 第 7 部　ビルド環境：VSCode だけの場合と Android Studio もある場合

| 項目 | VSCode だけ | Android Studio もある |
|---|---|---|
| 必要なもの | JDK 21、Android SDK のコマンドラインツール（`sdkmanager`）を自分で入れる | Android Studio に JDK（JBR）と SDK Manager が付いてくる |
| SDK・ビルドツールの追加 | `sdkmanager "platforms;android-36" "build-tools;36.1.0" "platform-tools"` | SDK Manager の画面で選ぶ |
| 環境変数 | `ANDROID_HOME`、`JAVA_HOME`、PATH（platform-tools）を自分で設定する（なければ `local.properties`） | Android Studio のボタンで実行する分には不要。ターミナルから `gradlew.bat` や `npx cap run` を使うなら、VSCode だけの場合と同じく `JAVA_HOME` や `adb` の PATH が必要 |
| ビルド | `.\gradlew.bat assembleDebug` | 同じコマンド、またはボタン |
| 実機での実行 | `adb devices` → `npx cap run android` | 実行ボタン（端末を選ぶ） |
| エミュレータ | `avdmanager` と `emulator` のコマンドで作る・起動する | Device Manager の画面で作る・起動する |
| ログ | `adb logcat -s System.out`（文字で絞り込む） | Logcat の画面（タグ・アプリ・レベルで絞り込み、色分け） |
| Java の補完・エラー表示 | 弱い。Android SDK のクラスを読み込めないと補完されない（WSL 経由ではとくに） | 強い。Capacitor と Android のクラスも補完される |
| Java のブレークポイント | 設定が難しい | そのまま使える（Debug 実行） |
| JS（WebView）のデバッグ | Chrome の `chrome://inspect` | 同じ（Chrome を使う） |
| マニフェストのマージ結果 | `aapt2 dump permissions` などのコマンドで見る | Merged Manifest のタブで、どこから来たかまで見える |
| APK の中身 | `aapt2`、`unzip` のコマンドで見る | APK Analyzer の画面 |
| Gradle の同期エラー | ターミナルの出力を読む | Build の画面に整理されて出る |
| 向いている作業 | TS・Vue の画面、npm、git、ドキュメント | Android 側の Java、権限・マニフェストの調査、実機のデバッグ |

**おすすめの分担:** 普段は VSCode で画面とプラグインの TS を書き、Android 側の Java を書くときや、実機で原因を調べるときだけ `npx cap open android` で Android Studio を開きます。

---

## 付録　困ったとき

| 症状 | 見るところ |
|---|---|
| `adb devices` に端末が出ない / `unauthorized` | USB デバッグがオンか、端末側で許可したか。ドライバー（SDK Manager の Google USB Driver、またはメーカーのドライバー） |
| ブラウザで開始はできるが停止が効かない | Web 実装が複数できていないか（[03 のハマりどころ](03-capacitor-events.md#ハマりどころweb-実装が複数できてしまう)） |
| `Could not find com.example.mockscanner:mock-scanner-sdk` | アプリの `allprojects.repositories` に vendor のリポジトリがあるか（[07 の 3 章](07-jar-and-aar.md)） |
| `Direct local .aar file dependencies are not supported` | aar を `libs/` に置いていないか（[07 の 4 章](07-jar-and-aar.md)） |
| `Can't use Java 25 and Gradle 8.14.3` | 読み込みに使う Java を 21 にする（VSCode なら `java.import.gradle.java.home`） |
| AGP が `Gradle internal API that was removed in Gradle 9.6.0` で失敗 | Gradle Wrapper ではなく、別の Gradle 9 で動いている。`gradlew.bat` を使う。VSCode の Gradle 拡張機能なら自動検出を止める |
| 画面を変えたのに実機に反映されない | `npm run build` → `npx cap sync android` をしたか |
