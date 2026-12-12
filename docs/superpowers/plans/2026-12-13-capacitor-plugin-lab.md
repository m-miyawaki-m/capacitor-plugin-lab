# capacitor-plugin-lab 実装計画

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Java のダミー SDK を自作の Capacitor 8 プラグインで包み、Vue3 + Vuetify4 の画面に、読み取り結果をイベントとして流し続けて表示する学習用リポジトリを作る。

**Architecture:** `sdk/`（純粋な Java の jar）、`plugin/`（Capacitor プラグイン。SDK の jar を `android/libs/` に置いて包む）、`app/`（Vue アプリ）の 3 層構成にする。依存の向きは app → plugin → sdk の一方向だけ。app の中も「画面 → Pinia store → ScannerPort → Capacitor アダプター」と分け、プラグインを import してよいのはアダプターだけにする。

**Tech Stack:** Java 21 (JDK), Gradle Wrapper, JUnit 5（sdk）/ JUnit 4（plugin/android。雛形の既定）、Capacitor 8、TypeScript、Vue 3.5、Vuetify 4、Pinia、Vite、Vitest

**Spec:** `docs/superpowers/specs/2026-12-13-capacitor-plugin-lab-design.md`（実装前に必ず読むこと）

## Global Constraints

- 実行環境は **Windows** のツール（Node 22.14 / npm 11 / JDK 21 `C:\Program Files\Microsoft\jdk-21.0.8.9-hotspot` / git）。Gradle は `.\gradlew.bat`。WSL の npm と混ぜない。WSL のセッションから実行するときは `/mnt/c/Windows/System32/cmd.exe /c "..."` を `/mnt/c/...` のディレクトリから呼ぶ
- `ANDROID_HOME` は未設定。各 Android プロジェクトの `local.properties` に `sdk.dir=C\:\\Users\\miyaw\\AppData\\Local\\Android\\Sdk` を書く（コミットしない）。adb は `C:\Users\miyaw\AppData\Local\Android\Sdk\platform-tools\adb.exe`
- 実機は **USB 接続のみ**（Wi-Fi デバッグはしない）。主なエディタは VSCode、Android Studio は Quail を想定
- リポジトリ: `C:\Users\miyaw\dev\capacitor-plugin-lab`（git 初期化済み。`.gitattributes` で LF 統一、`*.bat` は CRLF）
- Capacitor 8.x、compileSdk / targetSdk 36、minSdk 24（Capacitor 8 の既定）、JDK 21、Node 22 系
- 動作確認端末: Android 13（API 33）以上
- minSdk 24 のため、Android 側の Java で `java.time` を使わない（日付は `SimpleDateFormat` を UTC で使う）
- sdk の jar は `--release 17` でコンパイルする（Android の D8 で確実に扱えるようにするため）
- アプリの版は `vue-capacitor-test` に合わせる: vue 3.5.47 / vuetify 4.3.6 / pinia 4.1.0 / @mdi/font 7.4.47 / vite 8.4.1 / @vitejs/plugin-vue 6.1.1 / vite-plugin-vuetify 2.1.3 / vitest 5.1.2 / vue-tsc 3.3.14 / typescript 6.0.3 / @vue/tsconfig 0.9.1 / @tsconfig/node22 22.0.7 / @types/node 22.20.7 / @vue/test-utils 2.6.0 / jsdom 31.0.1
- Windows の Node が 22 系でない場合は、`engines` を Windows の Node に合わせて設計書 9 章に追記する
- SDK 固有の型名や enum 名（`QR_CODE` など）を JS 側へ出さない。JS に出す `format` は `qr` / `ean13` / `code128`、`state` は `idle` / `scanning` / `stopped`
- イベント名: `scanResult` / `scanError` / `scanStateChange`
- エラーコード（SDK とプラグインで共通）: `E_LICENSE_INVALID` / `E_NOT_INITIALIZED` / `E_ALREADY_SCANNING` / `E_INVALID_ARGUMENT` / `E_SENSOR_TIMEOUT`（読み取り中のランダムエラー）/ `PERMISSION_DENIED`
- 読み取り中のエラーでは止めない。止まるのは停止操作・アプリが裏に回ったとき（onPause）・権限がないときだけ
- コミットメッセージの末尾に `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` を付ける

## Review Focus

1. **開始ボタンの連打**: 2 回目の開始は何もしない。`E_ALREADY_SCANNING` のエラー表示を出さない（Task 5 のテスト `start は scanning 中なら何もしない`）
2. **`.env` がない、またはキーが不正な状態での起動**: SDK バージョンは表示されず、`E_LICENSE_INVALID` のメッセージが出て、開始ボタンは押せない（Task 2 と Task 5 のテスト）
3. **読み取り中にアプリが裏に回る**: ネイティブ側で止まり、画面の状態は `stopped` になる。前面に戻っても自動では再開しない。onPause は読み取っていないときも呼ばれるため、そのときの停止は何もしない（Task 4 のテスト `stop は読み取っていなければ何もしない`）
4. **間隔やエラー率に不正な値を入れる**（間隔 0、空欄、エラー率 2）: 落ちずに `E_INVALID_ARGUMENT` を表示する（Task 2 の `ScanConfig` の検証、Task 4 の変換、Task 5 の store の事前チェック）
5. **画面の再マウントや二重初期化でリスナーが重複する**: 結果が 2 件ずつ届いてはいけない（Task 5 のテスト `init を 2 回呼んでもハンドラ登録は 1 回`）

---

### Task 1: Windows 環境の確認とプラグインの雛形作成

**Files:**
- Create: `plugin/`（`npm init @capacitor/plugin` が生成するもの一式）
- Create: `.gitignore`（ルート）

**Interfaces:**
- Produces: npm パッケージ名 `capacitor-mock-scanner`、JS のプラグイン名 `MockScanner`、Android パッケージ `com.example.mockscanner.plugin`、`plugin/android/gradlew.bat`（Task 2 でコピーして使う）

- [ ] **Step 1: 環境を確認する**

Run: `node -v; npm -v; java -version; echo $env:ANDROID_HOME; git --version`
Expected: Node v22.x、java 21、ANDROID_HOME が `C:\Users\miyaw\AppData\Local\Android\Sdk`（空なら Android Studio の JBR とこの SDK パスをユーザーに確認し、ユーザー環境変数 `ANDROID_HOME` と `JAVA_HOME` を設定してもらう）。`$env:ANDROID_HOME\platforms\android-36*` が存在すること。

- [ ] **Step 2: 雛形を生成する**

`C:\Users\miyaw\dev\capacitor-plugin-lab` で `npm init @capacitor/plugin@latest plugin` を実行する。質問への答え: package name `capacitor-mock-scanner`、directory `plugin`、package id `com.example.mockscanner.plugin`、class name `MockScanner`、repo `https://example.com/capacitor-plugin-lab`、author / license は `MIT` など任意、description `Mock barcode scanner plugin for learning`。Android の言語を聞かれたら **Java** を選ぶ。生成された `@capacitor/*` が 8.x であることを `plugin/package.json` で確かめる。

- [ ] **Step 3: ルートに `.gitignore` を作る**

`node_modules/`、`dist/`、`build/`、`.gradle/`、`local.properties`、`.idea/`、`*.iml`、`.env`、`app/android/app/src/main/assets/public/`

- [ ] **Step 4: 雛形がビルドできることを確認する**

Run: `cd plugin; npm install; npm run build; cd android; .\gradlew.bat build; cd ..\..`
Expected: どちらも `BUILD SUCCESSFUL` やエラーなしで終わる（`local.properties` がないと言われたら `sdk.dir=C\:\\Users\\miyaw\\AppData\\Local\\Android\\Sdk` を `plugin/android/local.properties` に書く）

- [ ] **Step 5: Commit**

`git add .gitignore plugin; git commit -m "chore: Capacitor 8 プラグインの雛形を生成"`

---

### Task 2: ダミー SDK（sdk/）

**Files:**
- Create: `sdk/settings.gradle`、`sdk/build.gradle`、`sdk/gradlew(.bat)` と `sdk/gradle/wrapper/*`（`plugin/android` からコピー）
- Create: `sdk/src/main/java/com/example/mockscanner/sdk/` に `MockScannerSdk.java` `ScanConfig.java` `ScanListener.java` `ScanResult.java` `ScanError.java` `BarcodeFormat.java` `ScannerState.java` `ScannerException.java`
- Test: `sdk/src/test/java/com/example/mockscanner/sdk/MockScannerSdkTest.java`、`ScanConfigTest.java`

**Interfaces:**
- Produces（パッケージ `com.example.mockscanner.sdk`）:
  - `public final class MockScannerSdk`: `public static final String VERSION = "1.0.0"`、`MockScannerSdk()`、`MockScannerSdk(java.util.Random random)`、`String getVersion()`、`void initialize(String licenseKey) throws ScannerException`、`boolean isInitialized()`、`void startScan(ScanConfig config, ScanListener listener) throws ScannerException`、`void stopScan()`、`boolean isScanning()`
  - `public final class ScanConfig`: `ScanConfig(long intervalMs, double errorRate)`（`intervalMs < 100` または `errorRate` が 0〜1 の外なら `IllegalArgumentException`）、`static ScanConfig defaults()`（1000, 0.1）、getter `getIntervalMs()` / `getErrorRate()`
  - `public interface ScanListener`: `void onScanned(ScanResult r)`、`void onError(ScanError e)`、`void onStateChanged(ScannerState s)`
  - `public final class ScanResult`: `getRawValue(): String`、`getFormat(): BarcodeFormat`、`getTimestampMillis(): long`
  - `public final class ScanError`: `getCode(): String`、`getMessage(): String`
  - `public enum BarcodeFormat { QR_CODE, EAN_13, CODE_128 }`、`public enum ScannerState { IDLE, SCANNING, STOPPED }`
  - `public class ScannerException extends Exception`: `ScannerException(String code, String message)`、`getCode(): String`
  - jar: `plugin/android/libs/mock-scanner-sdk.jar`（Gradle タスク `copyJarToPlugin`）

- [ ] **Step 1: Gradle の設定と Wrapper を用意する**

`plugin/android/gradlew`、`gradlew.bat`、`gradle/wrapper/` を `sdk/` にコピーする。`build.gradle`: plugin `java-library`、`java.toolchain.languageVersion = 21`、`compileJava.options.release = 17`、`jar.archiveFileName = 'mock-scanner-sdk.jar'`、JUnit 5（`org.junit.jupiter:junit-jupiter` 5.11 系と `junit-platform-launcher`）、`test.useJUnitPlatform()`、`copyJarToPlugin`（`Copy` タスク。`jar` に依存し、`../plugin/android/libs` へコピー）。

- [ ] **Step 2: 失敗するテストを書く**

`ScanConfigTest`:
- `defaults は 1000ms と 0.1`
- `intervalMs が 99 なら IllegalArgumentException`、`errorRate が -0.1 や 1.1 なら IllegalArgumentException`、`100ms と 0.0 と 1.0 は受け付ける`

`MockScannerSdkTest`（待ち合わせは `CountDownLatch` で最大 3 秒）:
- `getVersion は 1.0.0`
- `initialize は空白キーで E_LICENSE_INVALID`、`MOCK- で始まらないキーで E_LICENSE_INVALID`、`MOCK-LAB-0001 で isInitialized が true`
- `未初期化で startScan すると E_NOT_INITIALIZED`
- `startScan で onStateChanged(SCANNING) が来て、errorRate 0 なら onScanned が 3 回以上届く`（interval 100ms）
- `errorRate 1.0 なら onScanned は来ず onError(E_SENSOR_TIMEOUT) が届き、isScanning は true のまま`
- `読み取り中に startScan すると E_ALREADY_SCANNING`
- `stopScan で onStateChanged(STOPPED) が来て isScanning が false、その後 onScanned は来ない`（stop 後 300ms 待って件数が増えないこと）
- `読み取っていないときの stopScan は何もしない`（例外なし、コールバックなし）
- `値の形`: 固定シードの `Random(42)` で集めた結果で、QR_CODE は `[A-Z0-9]{8}`、EAN_13 は `\d{13}`、CODE_128 は `LAB-\d{6}` に一致する

- [ ] **Step 3: テストが失敗することを確認する**

Run: `cd sdk; .\gradlew.bat test`
Expected: コンパイルエラーで FAIL

- [ ] **Step 4: 実装する**

`ScheduledExecutorService`（スレッド 1 本）で `intervalMs` ごとに、`random.nextDouble() < errorRate` ならエラー、そうでなければ形式をランダムに選んで結果を出す。主な動作には `System.out.println("[MockScannerSdk] ...")` でログを出す（initialize、start、stop、結果ごと）。`isScanning` は `volatile` または `AtomicBoolean` で持つ。

- [ ] **Step 5: テストが通ることを確認し、jar をコピーする**

Run: `.\gradlew.bat test copyJarToPlugin; cd ..`
Expected: `BUILD SUCCESSFUL`、`plugin\android\libs\mock-scanner-sdk.jar` ができる

- [ ] **Step 6: Commit**（jar もコミットする。ベンダー提供の jar を置く場所の再現のため）

`git add sdk plugin/android/libs; git commit -m "feat(sdk): 結果を流し続けるダミー SDK を追加"`

---

### Task 3: プラグインの JS 側（definitions / index / web）

**Files:**
- Modify: `plugin/src/definitions.ts`、`plugin/src/index.ts`、`plugin/src/web.ts`
- Modify: `plugin/package.json`（devDependency に vitest 5.1.2 と jsdom 31.0.1、script `"test": "vitest run"`、`files` に `android/libs/`）
- Test: `plugin/src/web.test.ts`

**Interfaces:**
- Produces（`capacitor-mock-scanner` から export）: 設計書 6.2 の `MockScannerPlugin`、`ScanResultEvent`、`ScanErrorEvent`、`ScanStateChangeEvent { state: 'idle' | 'scanning' | 'stopped' }`、`PermissionStatus { camera: PermissionState }`、`StartScanOptions { intervalMs?: number; errorRate?: number }`、`MockScanner`（`registerPlugin<MockScannerPlugin>('MockScanner', { web: () => import('./web').then(m => new m.MockScannerWeb()) })`）
- 失敗時は `code` と `message` を持つエラーで reject する（ネイティブ側の `call.reject(message, code)` と同じ形）

- [ ] **Step 1: 失敗するテストを書く**（`vi.useFakeTimers()` を使う）

- `getSdkInfo は { version: '1.0.0-web' }`
- `initialize は 'MOCK-' で始まらないと code E_LICENSE_INVALID で reject`
- `未初期化の startScan は code E_NOT_INITIALIZED で reject`
- `startScan で scanStateChange{state:'scanning'} が届き、errorRate 0 で 1000ms 進めるごとに scanResult が 1 件届く`。`format` は `qr|ean13|code128` のどれか、`scannedAt` は `new Date(x).toISOString() === x`
- `既定値（intervalMs 1000、errorRate 0.1）が使われる`（`Math.random` を固定して確認）
- `intervalMs 50 なら E_INVALID_ARGUMENT で reject`
- `読み取り中の startScan は E_ALREADY_SCANNING`
- `stopScan で scanStateChange{state:'stopped'}、以後 scanResult は来ない`
- `checkPermissions と requestPermissions は { camera: 'granted' }`

- [ ] **Step 2: 失敗を確認する** — Run: `cd plugin; npm test` → Expected: FAIL

- [ ] **Step 3: `definitions.ts` / `index.ts` / `web.ts` を実装する**

`MockScannerWeb extends WebPlugin implements MockScannerPlugin`。イベントは `this.notifyListeners(eventName, data)`。エラーは `Object.assign(new Error(message), { code })` を作る小さな関数を使う。雛形の `echo` は削除する。

- [ ] **Step 4: 通ることを確認する** — Run: `npm test; npm run build` → Expected: PASS、`dist/` が生成される

- [ ] **Step 5: Commit** — `git commit -m "feat(plugin): JS API とブラウザ用ダミー実装"`

---

### Task 4: プラグインの Android 側（Java）

**Files:**
- Modify: `plugin/android/build.gradle`（`implementation files('libs/mock-scanner-sdk.jar')`）
- Modify: `plugin/android/src/main/AndroidManifest.xml`（`<uses-permission android:name="android.permission.CAMERA" />`）
- Delete: 雛形の `MockScanner.java`
- Create: `plugin/android/src/main/java/com/example/mockscanner/plugin/` に `ScanResultDto.java` `ScanResultMapper.java` `ScannerEvents.java` `ScannerSdkAdapter.java`
- Modify: `.../MockScannerPlugin.java`
- Test: `plugin/android/src/test/java/com/example/mockscanner/plugin/ScanResultMapperTest.java`、`ScannerSdkAdapterTest.java`

**Interfaces:**
- Consumes: Task 2 の SDK API 全部
- Produces:
  - `final class ScanResultDto`: `value`、`format`、`scannedAt`（すべて String、getter あり）
  - `final class ScanResultMapper`: `static ScanResultDto toDto(ScanResult r)`、`static String toFormatName(BarcodeFormat f)`（`qr` / `ean13` / `code128`）、`static String toStateName(ScannerState s)`（`idle` / `scanning` / `stopped`）、`static String toIso8601Utc(long millis)`（`yyyy-MM-dd'T'HH:mm:ss.SSS'Z'`、UTC）
  - `interface ScannerEvents`: `void onResult(ScanResultDto r)`、`void onError(String code, String message)`、`void onStateChange(String state)`
  - `final class ScannerSdkAdapter`: `ScannerSdkAdapter(MockScannerSdk sdk, ScannerEvents events)`、`String getVersion()`、`void initialize(String licenseKey) throws ScannerException`、`void start(long intervalMs, double errorRate) throws ScannerException`（`IllegalArgumentException` は `ScannerException("E_INVALID_ARGUMENT", ...)` に変換）、`void stop()`、`boolean isScanning()`
  - Capacitor に依存するのは `MockScannerPlugin` だけ。ほかのクラスは Android にも Capacitor にも依存しない

- [ ] **Step 1: 失敗するテストを書く**（JUnit 4）

`ScanResultMapperTest`:
- `QR_CODE は qr、EAN_13 は ean13、CODE_128 は code128`
- `IDLE/SCANNING/STOPPED は idle/scanning/stopped`
- `toIso8601Utc(0) は 1970-01-01T00:00:00.000Z`、`toIso8601Utc(1765584000123L) は 2025-12-13T00:00:00.123Z`
- `toDto は rawValue をそのまま value にする`

`ScannerSdkAdapterTest`（`ScannerEvents` の記録用の偽物を使う。実物の `MockScannerSdk` に `new Random(1)` を渡す）:
- `start 後に onStateChange("scanning") と onResult が届き、format は小文字の名前`（errorRate 0、interval 100）
- `errorRate 1.0 なら onError("E_SENSOR_TIMEOUT", ...)`
- `start(50, 0.1) は E_INVALID_ARGUMENT の ScannerException`
- `stop は読み取っていなければ何もしない`（例外なし、イベントなし）
- `stop で onStateChange("stopped")`

- [ ] **Step 2: 失敗を確認する** — Run: `cd plugin\android; .\gradlew.bat test` → Expected: FAIL（コンパイルエラー）

- [ ] **Step 3: マッパーとアダプターを実装する**

- [ ] **Step 4: `MockScannerPlugin` を実装する**

- `@CapacitorPlugin(name = "MockScanner", permissions = @Permission(alias = "camera", strings = { Manifest.permission.CAMERA }))`
- `load()` で `new ScannerSdkAdapter(new MockScannerSdk(), events)` を作る。`events` は `notifyListeners("scanResult" | "scanError" | "scanStateChange", JSObject)` を呼ぶ（SDK のスレッドからそのまま呼んでよい）
- `@PluginMethod`: `getSdkInfo`（`{version}`）、`initialize`（`licenseKey` 必須。なければ `E_LICENSE_INVALID`）、`startScan`（最初に `getPermissionState("camera") != PermissionState.GRANTED` なら `call.reject("カメラの許可がありません", "PERMISSION_DENIED")`。`intervalMs` の既定は 1000、`errorRate` の既定は 0.1）、`stopScan`
- `checkPermissions` / `requestPermissions` は基底クラス `Plugin` の標準実装を使う（上書きしない）
- `ScannerException` は `call.reject(e.getMessage(), e.getCode())` にする
- `handleOnPause()` と `handleOnDestroy()` で `adapter.stop()` を呼ぶ

- [ ] **Step 5: 通ることを確認する** — Run: `.\gradlew.bat build test` → Expected: `BUILD SUCCESSFUL`、テストはすべて PASS

- [ ] **Step 6: Commit** — `git commit -m "feat(plugin): Android 実装（アダプター・マッパー・権限・ライフサイクル）"`

---

### Task 5: アプリの雛形、ドメイン、store

**Files:**
- Create: `app/package.json`、`app/index.html`、`app/vite.config.ts`、`app/vitest.config.ts`、`app/tsconfig*.json`、`app/src/env.d.ts`、`app/src/plugins/vuetify.ts`、`app/.env.example`、`app/tests/setup.ts`
- Create: `app/src/domain/scanner.ts`、`app/src/stores/scanner.ts`
- Test: `app/tests/scannerStore.test.ts`、`app/tests/fakeScannerPort.ts`

**Interfaces:**
- Produces:
```ts
// src/domain/scanner.ts
export type ScannerState = 'idle' | 'scanning' | 'stopped'
export interface ScanItem { id: number; value: string; format: string; scannedAt: Date }
export type ScanItemInput = Omit<ScanItem, 'id'>
export interface ScannerError { code: string; message: string }
export interface ScanOptions { intervalMs: number; errorRate: number }
export interface ScannerPort {
  initialize(licenseKey: string): Promise<{ sdkVersion: string }>
  ensurePermission(): Promise<boolean>
  start(options: ScanOptions): Promise<void>   // 失敗時は ScannerError の形で reject
  stop(): Promise<void>
  onResult(cb: (item: ScanItemInput) => void): void
  onError(cb: (e: ScannerError) => void): void
  onStateChange(cb: (s: ScannerState) => void): void
  dispose(): Promise<void>
}
export const isScannerError: (e: unknown) => e is ScannerError
// src/stores/scanner.ts
export const MAX_RESULTS = 100
export function defineScannerStore(port: ScannerPort): /* Pinia の useStore */
// state: state, sdkVersion: string | null, results: ScanItem[]（新しい順）, lastError: ScannerError | null,
//        permissionDenied: boolean, options: ScanOptions（{ intervalMs: 1000, errorRate: 0.1 }）
// getter: canStart（sdkVersion あり かつ state !== 'scanning'）
// actions: init(licenseKey), start(), stop(), requestPermission(), clear(), dispose()
```

- [ ] **Step 1: 雛形を作る**

`vue-capacitor-test` の構成をまねる（`package.json` の版は Global Constraints のとおり。orval・axios・tanstack query・prism・vue-router・zod は入れない）。`vitest.config.ts` は `environment: 'jsdom'`、`setupFiles: ['./tests/setup.ts']`、`server.deps.inline: ['vuetify']`。`tests/setup.ts` は ResizeObserver と visualViewport の代わりだけを置く。`.env.example` は `VITE_SCANNER_LICENSE_KEY=MOCK-LAB-0001`。`dependencies` に `"capacitor-mock-scanner": "file:../plugin"`、`@capacitor/core` 8.x。
Run: `cd app; npm install; npx vue-tsc -b` → Expected: エラーなし

- [ ] **Step 2: 失敗するテストを書く**（`FakeScannerPort` は呼ばれた回数と登録されたハンドラを記録し、テストからイベントを発火できるものにする）

- `init は sdkVersion を設定する`
- `init が E_LICENSE_INVALID で失敗したら lastError に入り、sdkVersion は null、canStart は false`
- `init を 2 回呼んでもハンドラ登録は 1 回`（onResult / onError / onStateChange の登録がそれぞれ 1 回）
- `結果は新しい順に並び、id は連番で、101 件目で最も古いものが消えて 100 件になる`
- `scanError は lastError に入り、state は scanning のまま`
- `scanStateChange で state が変わる`
- `start は ensurePermission が false なら port.start を呼ばず、permissionDenied が true、lastError.code が PERMISSION_DENIED`
- `start は scanning 中なら何もしない`（port.start は呼ばれない）
- `start は intervalMs が 100 未満、NaN、または errorRate が 0〜1 の外なら port.start を呼ばず、lastError.code が E_INVALID_ARGUMENT`
- `start が E_NOT_INITIALIZED で reject したら lastError に入る`
- `requestPermission が true を返したら permissionDenied が false に戻り、lastError がクリアされる`
- `clear で results が空になる`

- [ ] **Step 3: 失敗を確認する** — Run: `npm test` → Expected: FAIL

- [ ] **Step 4: `domain/scanner.ts` と `stores/scanner.ts` を実装する**（setup 形式の `defineStore('scanner', () => ...)`）

- [ ] **Step 5: 通ることを確認する** — Run: `npm test; npx vue-tsc -b` → Expected: PASS

- [ ] **Step 6: Commit** — `git commit -m "feat(app): ScannerPort と scanner store"`

---

### Task 6: Capacitor アダプターと画面

**Files:**
- Create: `app/src/infrastructure/capacitorScannerAdapter.ts`、`app/src/composition.ts`、`app/src/components/ScannerControls.vue`、`app/src/components/ScanResultList.vue`、`app/src/pages/ScannerPage.vue`、`app/src/App.vue`、`app/src/main.ts`
- Test: `app/tests/capacitorScannerAdapter.test.ts`、`app/tests/ScannerPage.test.ts`

**Interfaces:**
- Consumes: Task 3 の `MockScanner` とイベント型、Task 5 の `ScannerPort` と `defineScannerStore`
- Produces: `createCapacitorScannerPort(plugin: MockScannerPlugin = MockScanner): ScannerPort`、`composition.ts` の `useScannerStore`（`defineScannerStore(createCapacitorScannerPort())`）。`capacitor-mock-scanner` を import するのは `capacitorScannerAdapter.ts` だけ

- [ ] **Step 1: 失敗するテストを書く**

`capacitorScannerAdapter.test.ts`（偽の `MockScannerPlugin` を引数で渡す）:
- `initialize は plugin.initialize の後に getSdkInfo を呼び、{ sdkVersion } を返す`
- `scanResult の scannedAt（ISO 文字列）は Date に変換される`
- `start は { intervalMs, errorRate } をそのまま渡す`。`plugin が {code,message} 付きエラーで reject したら同じ code と message の ScannerError で reject`。`code のないエラーは code UNKNOWN`
- `ensurePermission は checkPermissions が granted なら requestPermissions を呼ばずに true、prompt なら requestPermissions の結果で決める、denied なら requestPermissions を呼んで結果で決める`
- `dispose は removeAllListeners を呼ぶ`

`ScannerPage.test.ts`（`@/composition` を `vi.mock` して、FakeScannerPort を持つ store に差し替える）:
- `マウント時に VITE_SCANNER_LICENSE_KEY で init し、SDK バージョンが表示される`
- `開始ボタンを押すと port.start が呼ばれ、scanning 中は開始ボタンが disabled`
- `結果が届くと一覧に値と形式が出る`
- `permissionDenied のとき「許可を求める」ボタンが出る`
- `lastError のメッセージが表示される`

- [ ] **Step 2: 失敗を確認する** — Run: `npm test` → Expected: FAIL

- [ ] **Step 3: アダプター、composition、画面を実装する**

画面は設計書 6.3 の図のとおり。アプリバー（タイトル `Mock Scanner` と SDK バージョン）、状態チップ、開始・停止・クリアのボタン、間隔とエラー率の入力欄（`v-text-field type=number`）、エラーのスナックバー、権限が拒否されたときの「許可を求める」ボタン、結果一覧（時刻 `HH:mm:ss`・形式・値）。`ScannerPage` は `onMounted` で `init`、`onUnmounted` で `dispose` を呼ぶ。

- [ ] **Step 4: 通ることを確認する** — Run: `npm test; npx vue-tsc -b; npm run build` → Expected: PASS、`dist/` が生成される

- [ ] **Step 5: ブラウザで確認する（ユーザー）** — Run: `copy .env.example .env; npm run dev`。ユーザーに、開始で結果が 1 秒ごとに増えること、ときどきエラーが表示されること、停止で止まることを確認してもらう

- [ ] **Step 6: Commit** — `git commit -m "feat(app): Capacitor アダプターとスキャナー画面"`

---

### Task 7: Android プラットフォームの追加と実機確認

**Files:**
- Create: `app/capacitor.config.ts`、`app/android/`（`npx cap add android` が生成）
- Modify: `app/package.json`（`@capacitor/android` 8.x と `@capacitor/cli` 8.x）

**Interfaces:**
- Consumes: Task 4 のプラグイン（`npx cap sync` によってプロジェクト `:capacitor-mock-scanner` として組み込まれる）

- [ ] **Step 1: 設定してプラットフォームを追加する**

`capacitor.config.ts`: `appId: 'com.example.capacitorpluginlab'`、`appName: 'Plugin Lab'`、`webDir: 'dist'`。
Run: `npm install -D @capacitor/cli@8; npm install @capacitor/android@8; npm run build; npx cap add android; npx cap sync android`
Expected: sync の出力に `capacitor-mock-scanner` がプラグインとして表示される

- [ ] **Step 2: SDK のバージョン設定を確認する**

`app/android/variables.gradle` が `compileSdkVersion = 36`、`targetSdkVersion = 36`、`minSdkVersion = 24` であること（違えば直す）

- [ ] **Step 3: ビルドする**

Run: `cd android; .\gradlew.bat assembleDebug; cd ..`
Expected: `BUILD SUCCESSFUL`、`app\android\app\build\outputs\apk\debug\app-debug.apk` ができる

- [ ] **Step 4: 実機かエミュレータで確認する（ユーザー）**

端末の開発者オプションで USB デバッグを有効にし、USB で接続する。VSCode のターミナルで `adb devices` を実行して端末が `device` と表示されることを確認し、`npx cap run android --target <端末ID>` で入れて起動する（Android Studio から実行してもよい）。ログは `adb logcat -s System.out` で見る。確認項目:
1. SDK バージョン `1.0.0` が表示される
2. 開始でカメラ権限のダイアログが出る。許可すると結果が流れ始める
3. 拒否すると「許可を求める」ボタンとメッセージが出る
4. 読み取り中にホームに戻り、アプリに戻ると状態が `stopped` になっている
5. `adb logcat -s System.out`（または Android Studio の Logcat）で `[MockScannerSdk]` のログが見える

- [ ] **Step 5: Commit** — `git add app; git commit -m "feat(app): Android プラットフォームを追加"`

---

### Task 8: 学習ドキュメント

**Files:**
- Create: `README.md`、`docs/01-architecture.md`、`docs/02-data-flow.md`、`docs/03-capacitor-events.md`、`docs/04-replace-sdk.md`、`docs/05-build-and-run.md`

内容は設計書 6.4 のとおり。必ず含めること:
- 01: 層の図（設計書 5 章）、各層の責務、依存の向きを守る理由、失敗とみなすこと（設計書 2 章）
- 02: 「開始」ボタンから `scanResult` が画面に届くまでの Mermaid のシーケンス図。どのスレッドで動くか（SDK のスレッド → `notifyListeners` → WebView）
- 03: 5 つの方式の比較表（Promise / プラグインイベント / コールバック方式 / ウィンドウイベント / App プラグインの実例）と、今回プラグインイベントを選んだ理由。`retainUntilConsumed` の説明
- 04: 実物の SDK に差し替える手順。jar または aar の置き場所、`ScannerSdkAdapter` と `ScanResultMapper` の書き換え、権限、**変えなくてよい場所**（JS の API、app の全部）。ライセンスキーは APK から読めるので秘密にはならないこと
- 05: Windows での手順（VSCode でやること、Android Studio Quail でやること）、USB 接続した実機での `adb devices` と `npx cap run android`、`.env` の作り方、Task 1〜7 のコマンド、logcat の見方、sdk を変えたときの再ビルドの順番（`copyJarToPlugin` → `npx cap sync android`）
- README: 概要、構成図、ドキュメントへの案内、最短の起動手順

- [ ] **Step 1: 各ドキュメントを書く**。コード内のクラス名やファイル名と一致しているか確かめる（`git grep` で名前を照合する）
- [ ] **Step 2: Commit** — `git commit -m "docs: アーキテクチャと層構造の学習資料"`
