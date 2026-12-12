# capacitor-plugin-lab 設計書

- 作成日: 2026-12-13
- 状態: 承認済み（2026-12-13）

## 1. 目的（なぜ作るか）

ハイブリッドアプリ（Vue3 + Vuetify4 + Capacitor 8）で、**ネイティブの SDK（Java）を自作の Capacitor プラグイン経由で呼び出し、結果を画面に出す**ための手順と考え方を学ぶ。

将来、カメラで読み取る実物の SDK を組み込む予定がある。ただしその SDK の API はまだ分からない。そこで、**読み取るたびに結果が届き続ける**形のダミー SDK を Java で作り、本番と同じ層構造で組んでおく。実物の SDK が届いたときに、差し替える場所がはっきりしている状態をゴールとする。

このリポジトリは学習用の資料も兼ねる。コードに加えて、アーキテクチャと層構造の考え方を `docs/` にまとめる。

## 2. ゴール・やらないこと

### ゴール
- G1: ダミー SDK（純粋な Java）が、一定間隔で「読み取り結果」を出し続ける。ログも出す。
- G2: 自作の Capacitor 8 プラグインがダミー SDK を包み、結果を JS 側にイベントとして流す。
- G3: Vue3 + Vuetify4 の画面で「開始／停止」を操作し、届いた結果を一覧で表示する。
- G4: ブラウザ（`vite dev`）でも、ダミーの Web 実装でイベントが流れて画面を確認できる。
- G5: Android 13（API 33）以上の実機またはエミュレータで、G3 が動く。
- G6: `docs/` に層構造・データの流れ・差し替え方法・Capacitor のイベント方式の比較をまとめる。

### やらないこと
- 実際にカメラを起動することや、映像を解析すること（ダミー SDK は乱数で結果を作る）
- iOS 対応（`ios/` フォルダは作らない。docs で「iOS ではどこに何を書くか」に軽く触れるだけ）
- npm への公開、Google Play への公開
- 実物の SDK の API を想像して作り込むこと

### 失敗とみなすこと（動いても失敗）
- 画面のコンポーネントがプラグインを直接呼んでいて、SDK の差し替えが画面側まで波及する。
- SDK 固有の型（Java のクラス名や値の形）がプラグインの外、つまり JS 側にそのまま漏れる。

## 3. 前提・制約

| 項目 | 値 |
|---|---|
| Capacitor | 8.x（`@capacitor/core`, `@capacitor/android`, `@capacitor/cli`） |
| Android | compileSdk / targetSdk 36、minSdk は Capacitor 8 の既定値（24） |
| 動作確認端末 | Android 13（API 33）以上 |
| JDK | 21（Windows 側。Android Studio に同梱の JBR 21 でもよい） |
| Node | 22 系（`vue-capacitor-test` と同じく `>=22 <23`。Capacitor 8 の要件も 22 以上） |
| 画面 | Vue 3.5 + Vuetify 4 + Pinia + TypeScript + Vite。版は `../vue-capacitor-test/package.json` に揃える |
| Android SDK | Windows 側にのみある（`C:\Users\miyaw\AppData\Local\Android\Sdk`, platform android-36.1, build-tools 36.1.0） |
| Gradle | 各 Gradle プロジェクトに Gradle Wrapper（`gradlew.bat`）を置く |

**開発環境（ユーザー決定 2026-12-13）:** 実際の開発と同じく **Windows 上で開発・ビルドする**。エディタは主に VSCode。Android Studio は Windows に入っており、エミュレータや logcat などに使う。
- リポジトリは Windows のファイルシステム上に置く（案: `C:\Users\miyaw\dev\capacitor-plugin-lab`）。
- Node / npm / Gradle / JDK はすべて Windows 側のものを使う。node_modules には OS ごとに異なるバイナリ（esbuild など）が入るため、WSL と Windows で npm を混ぜない。
- 実装と動作確認は、Windows 上の Claude Code のセッションで行う。WSL のセッションは設計と計画づくりまでを担当する。
- Windows 側に必要なもの（Node 22、JDK 21、Android SDK 36）がそろっているかは、計画の最初の手順で確かめる。

## 4. 作り方の検討（Approaches）

| 案 | 内容 | 評価 |
|---|---|---|
| **A（採用）** | `sdk/` `plugin/` `app/` の三つを一つのリポジトリにまとめる | 層の境目がフォルダで見える。実物の SDK は .jar/.aar で渡されることが多く、`sdk/` を差し替えるだけで済む。ビルド設定はやや増える |
| B | プラグインをアプリの `android/` の中に直接書く（ローカルプラグイン） | 最も手早い。ただし層があいまいになり再利用もできず、学習目的に合わない |

ユーザーが **A** を選んだ。

## 5. 全体構成

```
capacitor-plugin-lab/
├─ sdk/                       … ダミーSDK（Gradle java-library。Android非依存）
│   └─ build → mock-scanner-sdk.jar
├─ plugin/                    … Capacitor プラグイン（npm パッケージ "capacitor-mock-scanner"）
│   ├─ src/                   … TS: definitions.ts / index.ts / web.ts
│   └─ android/
│       ├─ libs/mock-scanner-sdk.jar   … sdk/ のビルド成果物をコピー（ベンダー提供 jar の置き場を再現）
│       └─ src/main/java/.../  … ScannerPlugin / ScannerSdkAdapter / mapper
├─ app/                       … Vue3 + Vuetify4 アプリ（plugin を file:../plugin で参照）
│   └─ android/               … npx cap add android で生成
└─ docs/                      … 学習資料
```

```
[画面 Vue/Vuetify] → [composable / store] → [ScannerPort(インターフェース)] → [CapacitorScannerAdapter]
        ↑ 状態を表示            ↑ 状態を持つ            ↑ 画面側が依存するのはここまで
────────────────────────── JS / ネイティブの境界（Capacitor Bridge）──────────────────────────
[ScannerPlugin (@CapacitorPlugin)] → [ScannerSdkAdapter] → [MockScannerSdk (jar)]
   PluginCall の解釈・イベント送出       SDK の型 ⇄ プラグインの型の変換     ベンダー SDK の代役
```

依存の向きは常に「上から下」。下の層は上の層を知らない。

## 6. 各層の設計

### 6.1 sdk/（ダミー SDK, Java）

ベンダーが提供する SDK を想定する。Capacitor のことも Android のことも知らない。

- パッケージ: `com.example.mockscanner.sdk`
- 公開 API（案）:
  - `String getVersion()`
  - `void initialize(String licenseKey)`: キーが空なら `ScannerException` を投げる
  - `void startScan(ScanConfig config, ScanListener listener)`: 別スレッドで `intervalMs` ごとに結果を出す
  - `void stopScan()`
  - `boolean isScanning()`
  - `ScanListener`: `onScanned(ScanResult)`, `onError(ScanError)`, `onStateChanged(ScannerState)`
  - `ScanResult`: `rawValue`（ランダムな数字列や文字列）, `format`（`QR` / `EAN_13` / `CODE_128` など SDK 独自の enum）, `timestampMillis`
  - `ScanConfig`: `intervalMs`（既定 1000）, `errorRate`（0〜1。たまにエラーを出して異常系を学ぶため。既定 0.1）
  - `ScannerState`: `IDLE` / `SCANNING` / `STOPPED`
- ログ: `System.out.println("[MockScannerSdk] ...")`。Android では logcat の `System.out` タグに出る。
- テスト: JUnit 5 で、開始・停止・コールバックが呼ばれること・未初期化での例外を確認する。
- 成果物: `./gradlew jar`（または `gradle jar`）で jar を作り、`plugin/android/libs/` にコピーするタスク（またはスクリプト）を用意する。

### 6.2 plugin/（Capacitor プラグイン）

`npm init @capacitor/plugin@latest` の雛形から作る（Capacitor 8 対応版）。

**JS 側の公開 API（definitions.ts）**
```ts
export interface MockScannerPlugin {
  getSdkInfo(): Promise<{ version: string }>;
  initialize(options: { licenseKey: string }): Promise<void>;
  startScan(options?: { intervalMs?: number; errorRate?: number }): Promise<void>;
  stopScan(): Promise<void>;
  checkPermissions(): Promise<PermissionStatus>;   // { camera: PermissionState }
  requestPermissions(): Promise<PermissionStatus>;
  addListener(eventName: 'scanResult', fn: (r: ScanResultEvent) => void): Promise<PluginListenerHandle>;
  addListener(eventName: 'scanError',  fn: (e: ScanErrorEvent) => void): Promise<PluginListenerHandle>;
  addListener(eventName: 'scanStateChange', fn: (s: { state: 'idle'|'scanning'|'stopped' }) => void): Promise<PluginListenerHandle>;
  removeAllListeners(): Promise<void>;
}
export interface ScanResultEvent { value: string; format: string; scannedAt: string /* ISO8601 */ }
export interface ScanErrorEvent  { code: string; message: string }
```
- `format` は SDK の enum 名をそのまま出さない。プラグインで決めた文字列（`qr` / `ean13` / `code128`）に変換する（失敗条件 2 への対策）。
- 権限: 実物のカメラ SDK では必ず必要になるため、`@CapacitorPlugin(permissions = @Permission(alias = "camera", strings = Manifest.permission.CAMERA))` を宣言し、`startScan` の前に許可を確認する流れを作る。ダミーはカメラを使わないが、流れの学習のために入れる。

**Android 側（Java）**
- `MockScannerPlugin.java`（`@CapacitorPlugin(name = "MockScanner")`）: `PluginCall` から引数を取り出し、アダプターを呼び、`notifyListeners` でイベントを送る。Capacitor に依存するのはこのクラスだけ。
- `ScannerSdkAdapter.java`: SDK を持ち、`ScanListener` を実装する。SDK の型をプラグイン内部の型（または `JSObject` を作る mapper）に変換する。実物の SDK に差し替えるときに書き換えるのは主にこのクラス。
- `ScanResultMapper.java`: SDK の `ScanResult` を、プラグイン内部の素の Java 型（`ScanResultDto`: value / format / scannedAt の文字列）に変換する。Android にも Capacitor にも依存させないので、通常の JUnit でテストできる。`JSObject` への詰め替えは `MockScannerPlugin` で 1〜2 行で行う。
- 権限の責任分担: **`startScan` はプラグイン内でカメラ権限を確認し、未許可なら `PERMISSION_DENIED` というコードで reject する**（実物の SDK に替えてもこの約束は変えない）。権限を求めるダイアログを出すのは画面側の操作（下記 6.3 の adapter の `ensurePermission()`）とする。
- スレッド: SDK のコールバックは別スレッドから来る。`notifyListeners` はどのスレッドから呼んでもよいので、そのまま呼ぶ。docs にはこの点（UI スレッドが必要になる場面との違い）を書く。
- ライフサイクル: `handleOnPause` で読み取りを止め、`handleOnDestroy` で後片付けする。再開は画面側の操作に任せる。
- `plugin/android/build.gradle` に `implementation files('libs/mock-scanner-sdk.jar')` を書く。

**Web 側（web.ts）**
- `WebPlugin` を継承し、`setInterval` でダミー結果を `notifyListeners` する。ブラウザで画面を作り込むため。

### 6.3 app/（Vue3 + Vuetify4）

- `vue-capacitor-test` と同じ構成（Vite, Vuetify4, Pinia, TS, Vitest）で新しく作る。API 通信関連（orval, axios, tanstack query, prism）は持ち込まない。
- 層:
  - `src/domain/scanner.ts`: アプリ内での型（`ScanItem`）と `ScannerPort` インターフェース（initialize（SDK バージョンを返す）/ ensurePermission（許可されたかを返す）/ start / stop / onResult / onError / onStateChange / dispose）
  - 権限が拒否されたとき: store の `lastError` に「カメラの許可がありません」を入れ、開始ボタンの横に「許可を求める」ボタンを出す。状態は `idle` のまま。
  - ライセンスキーはダミーの固定値を `.env`（`VITE_SCANNER_LICENSE_KEY`）から読む。
  - `src/infrastructure/capacitorScannerAdapter.ts`: `ScannerPort` を `capacitor-mock-scanner` で実装する。プラグインを import してよいのはここだけ。
  - `src/stores/scanner.ts`（Pinia）: 状態（state, results 最大 100 件, lastError）と操作
  - `src/components/` `src/pages/`: Vuetify で画面を作る。store だけを見る。
- 画面（1 画面）:
  ```
  ┌──────────────────────────────┐
  │ Mock Scanner   SDK v1.0.0    │  ← アプリバー（SDK バージョン）
  ├──────────────────────────────┤
  │ 状態: ● SCANNING              │  ← チップで状態表示
  │ [ 開始 ]  [ 停止 ]  [ クリア ] │
  │ 間隔(ms) [1000]  エラー率 [0.1]│
  ├──────────────────────────────┤
  │ ⚠ E_SENSOR: 一時的な読み取り失敗│  ← 直近のエラー（スナックバー）
  │ 12:00:03  QR       A8F3K2    │
  │ 12:00:02  EAN13    4901234.. │  ← 新しい順の一覧
  └──────────────────────────────┘
  ```
- テスト: Vitest で store を、偽の `ScannerPort` を差し込んでテストする。

### 6.4 docs/（学習資料）

- `docs/01-architecture.md`: 全体図、層ごとの責務、依存の向き、なぜ分けるか
- `docs/02-data-flow.md`: 「開始」ボタンからイベントが画面に届くまでのシーケンス図（Mermaid）
- `docs/03-capacitor-events.md`: Capacitor でネイティブから JS へ値を届ける方法の比較（下記）と、今回イベント方式を選んだ理由
- `docs/04-replace-sdk.md`: 実物の SDK が届いたときの差し替え手順（jar/aar の置き場所、アダプターの書き換え、権限、変えなくてよい場所）
- `docs/05-build-and-run.md`: Windows での手順（VSCode でやること、Android Studio でやること）、logcat の見方
- ルートの `README.md`: 概要と、上記ドキュメントへの案内

`03-capacitor-events.md` で比べる方式:
1. Promise（`call.resolve`）: 1 回呼ぶと 1 回返る
2. プラグインイベント（`notifyListeners` と `addListener`）: 今回採用する方式。`retainUntilConsumed` にも触れる
3. コールバック方式（`@PluginMethod(returnType = RETURN_CALLBACK)` と `call.setKeepAlive(true)`）: 呼び出しごとに結果を流し続ける。Geolocation の `watchPosition` と同じ形
4. ウィンドウ／ドキュメントイベント（`bridge.triggerWindowJSEvent` など）: プラグインを通さずにアプリ全体へ知らせる
5. 例: 公式の App プラグインの `appStateChange` / `backButton`（2 の実例）

## 7. 開発の進め方と確認

- 開発は下から順に進める（sdk → plugin → app → docs）。各層のテストが通ってから次の層に進む。
- Windows のセッションで自動的に確認すること: `sdk` の JUnit、`plugin` の Android 側のビルド（`gradlew` によるコンパイルとマッパーの JUnit）、`plugin` の TS ビルド、`app` の Vitest と型チェック、`npx cap sync android`、`app/android` の `gradlew assembleDebug`。
- ユーザーが目で見て確認すること: ブラウザでのイベント表示。Android 13 以上の端末（またはエミュレータ）での開始・停止・一覧表示・エラー表示・権限ダイアログ。logcat に出る `[MockScannerSdk]` のログ。
- 05 のドキュメントには、Windows（VSCode と Android Studio）での手順を書く。

## 8. 作る人に任せること

- クラス名やファイル名の細部、Gradle タスクの書き方
- ダミーの値の作り方（どんな文字列を出すか）
- 画面の細かな見た目（上の図の要素がそろっていればよい）
- npm workspaces を使うかどうか（使わなくても `file:../plugin` で動けばよい）

## 9. 私（Claude）の判断で決めたこと（ユーザーの確認待ち）

- 新しいリポジトリ `capacitor-plugin-lab` を作り、`vue-capacitor-test` は変えない
- 結果を流す方式はプラグインイベント。ほかの方式は docs で比較する
- ブラウザ用のダミー Web 実装を用意する
- 実物で必要になるため、カメラ権限の確認の流れも入れる
- アプリの裏に回ったら読み取りを止める
- iOS はやらない
- 権限の確認はプラグインの `startScan` が最終的に守る。ダイアログを出すのは画面側から（6.2・6.3）
- マッパーは Android に依存しない形にして、通常の JUnit（Android SDK なし）でテストする
- `app` から `plugin` を参照するときは `file:../plugin` を使う。Windows で起きやすいシンボリックリンクの問題が出たときは `npm install --install-links` に切り替える
- リポジトリの置き場所は `C:\Users\miyaw\dev\capacitor-plugin-lab`
- `vue-capacitor-test` と同じ版を使うが、Windows 側の Node が 22 系でない場合は `engines` を Windows の Node に合わせる
- エラーが出ても読み取りは止めない（`scanError` を出して続ける）。止まるのは停止操作・裏に回ったとき・権限がないときだけ
