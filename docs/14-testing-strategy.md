# 14. テストの手法

## 概要

- テストは **6 段**に分けます。下の段ほど速く、PC だけで何度でも回せます。上の段ほど本物に近く、手間がかかります。
  1. SDK（ダミー）の単体テスト … JUnit 5
  2. プラグインの Java（アダプター・マッパー・セッション）… JUnit 4（Android も Capacitor も不要）
  3. プラグインの JS（Web 実装）… Vitest
  4. アプリ（store・アダプター・画面・結合）… Vitest ＋ Vue Test Utils
  5. Android のビルドと、プラグイン本体の確認 … Gradle
  6. 実機での確認 … 手順表に沿って人が確かめる
- **できるだけ下の段で確かめる**のが基本です。そのために、Capacitor や端末に依存するコードを境界の 1 クラス（`MockScannerPlugin`）に集め、それ以外は PC だけで動くように作っています（[13-architecture-principles.md](13-architecture-principles.md)）。
- 偽物（フェイク）を使う場所は決まっています。**store のテストは偽のポート、アプリのアダプターのテストは偽のプラグイン、プラグインのアダプターのテストは記録用の偽のイベント**を使います。
- 時間・乱数・スレッドは、テストが不安定になる三大原因です。**偽の時計、乱数の種の固定、待ち合わせ（ラッチ）と上限時間**で扱います。
- 実機でしか確かめられないもの（権限のダイアログ、裏に回る、BLE を切る、WebView の読み込み直し）は、手順表（下の 6 章）で確かめます。

---

## 1. テストの段（ピラミッド）

```
                ▲ 本物に近い・遅い・手で行う
        ┌───────────────┐
        │ 6. 実機での確認 │  権限・裏に回る・電波切れ・機種の差
        ├───────────────┤
        │ 5. Android ビルド│  Gradle、プラグイン本体のコンパイル、Merged Manifest
        ├───────────────┤
        │ 4. アプリ        │  store / アダプター / 画面 / Web 実装との結合（63 件）
        ├───────────────┤
        │ 3. プラグイン JS │  web.ts（22 件）
        ├───────────────┤
        │ 2. プラグイン Java│ アダプター・マッパー・セッション（35 件）
        ├───────────────┤
        │ 1. SDK          │  sdk（18 件）、sdk-ble（12 件）
        └───────────────┘
                ▼ 速い・PC だけ・何度でも
```

| 段 | 対象 | 道具 | 何を確かめるか | 何を確かめないか |
|---|---|---|---|---|
| 1 | `sdk/`、`sdk-ble/` | JUnit 5 | ダミー SDK が約束どおりに結果・失敗・電波切れを出すか | プラグインとの組み合わせ |
| 2 | `plugin/android/src/test` | JUnit 4 | SDK の言葉 → 共通の言葉への翻訳、排他（同時に使わない）、裏に回ったときの振る舞い | Capacitor、権限、JS への送り方 |
| 3 | `plugin/src/*.test.ts` | Vitest（偽の時計） | Web 実装がネイティブと同じイベントを同じ順で出すか、エラーコード | ネイティブ |
| 4 | `app/tests` | Vitest ＋ Vue Test Utils ＋ Vuetify | store の判断、アダプターの翻訳、画面の表示と操作、Web 実装までつないだ流れ | ネイティブ、実機 |
| 5 | `plugin/android`、`app/android` | Gradle | ビルドが通るか、Manifest の合成、依存の衝突 | 動き |
| 6 | 実機 | 人 | 権限のダイアログ、ライフサイクル、本物の BLE、機種の差 | — |

---

## 2. 段ごとの書き方

### 2.1 SDK（段 1）

- ダミー SDK は「実物の SDK の代役」なので、**代役が約束どおりに動くこと**を確かめます。代役が間違っていると、上の段のテストがすべて間違った前提で通ってしまうからです。
- 外部カメラの SDK は、「見つかる・つながる」までの時間を引数（`stepMs`）で短くできるようにしてあります。テストでは 20ms にして速く回します。

### 2.2 プラグインの Java（段 2）

- アダプターには、**本物のダミー SDK ＋ 記録用の偽のイベント（`RecordingEvents`）**を渡します。
- `RecordingEvents` は届いたイベントを `"external:scanning"` や `"disconnected:linkLost"` のような文字列で記録するので、「どの順で何が届いたか」をそのまま比べられます。
- 確かめることの例:
  - SDK の例外が、共通のエラーコード（`E_NOT_CONNECTED` など）に直っているか
  - 端末カメラと外部カメラで、形式名やエラーコードがそろっているか（`DECODE_TIMEOUT` → `E_SENSOR_TIMEOUT`）
  - 外部カメラで始めると端末カメラが先に止まり、「stopped → scanning」の順で届くか（`ScannerSessionTest`）
  - 裏に回ったとき（`pause`）に読み取りは止まり、BLE の接続は保たれるか
- `MockScannerPlugin`（Capacitor の境界）はこの段では試しません。境界に判断を書かないようにしているのはこのためです。

### 2.3 プラグインの JS（段 3）

- Web 実装は `setInterval` / `setTimeout` で動くので、**偽の時計**（`vi.useFakeTimers()` と `vi.advanceTimersByTime()`）で時間を進めます。実時間を待たないので速く、結果も毎回同じです。
- 乱数は `vi.spyOn(Math, 'random').mockReturnValue(...)` で固定します（例: 既定の `errorRate` が 0.1 であることを、乱数を 0.05 に固定して確かめる）。
- `index.test.ts` は `registerPlugin` 経由で呼び、「読み込み前に同時に呼ばれても同じインスタンスに届く」ことを確かめます。

### 2.4 アプリ（段 4）

| テスト | 偽物 | 確かめること |
|---|---|---|
| `scannerStore.test.ts` | `FakeScannerPort`（偽のポート） | 開始してよいかの判断、連打、権限の拒否、選んでいるカメラと動いているカメラ、電波切れのエラー |
| `capacitorScannerAdapter.test.ts` | 偽のプラグイン（`vi.fn()`） | 引数の詰め方、戻り値の取り出し方、日時の変換、エラーの形、権限の選び方 |
| `ScannerPage.test.ts` | `FakeScannerPort` を持つ store | ボタンの有効・無効、表示、外部カメラの「探す → 接続 → 開始」の操作 |
| `webPluginIntegration.test.ts` | なし（本物の Web 実装までつなぐ） | store → アダプター → プラグインの JS までが、実際につながって動くか |

- `FakeScannerPort` は、**呼ばれ方を記録し、テストからイベントを起こせる**偽物です（`emitState('scanning', 'external')`、`emitConnection({ state: 'disconnected', reason: 'linkLost' })` など）。ネイティブで起きる順番をテストの中で再現できます。
- 画面のテストでは `data-testid` で要素を探します。見た目の文言や CSS のクラスで探すと、デザインの変更でテストが壊れるためです。
- 結合テストは本物の時間で動くので、待ち時間に余裕を持たせ、件数は「1 件以上」のように幅を持たせて比べます。

### 2.5 Android のビルド（段 5）

- `plugin` で `npm run verify:android`（Gradle の build と test）を実行します。プラグイン本体のコンパイル、Java のテスト（段 2）がまとめて走ります。
- Android Studio の **Merged Manifest** で、権限（`CAMERA`、`BLUETOOTH_SCAN`、`BLUETOOTH_CONNECT`）と、メーカーの aar が持ち込んだものを確かめます。
- メーカーの aar を入れたら、`./gradlew :app:dependencies` で依存の版がぶつかっていないかを見ます。

---

## 3. 時間・乱数・スレッドの扱い

テストが「たまに落ちる」原因のほとんどはこの 3 つです。

| 原因 | 扱い方 | 使っている場所 |
|---|---|---|
| 時間 | JS は偽の時計で進める。Java は SDK の待ち時間を短くできるようにし（`stepMs`）、待ち合わせには必ず上限時間を付ける | `web.test.ts`、`MockBleCameraSdkTest` |
| 乱数 | 種を固定した `Random` を SDK に渡す。JS は `Math.random` を固定する。確率は 0 か 1 にして「必ず起きる」「必ず起きない」にする | `new Random(1)`、`errorRate: 0`、`linkLossRate: 1` |
| スレッド | 結果を待つときは `CountDownLatch` と上限時間（3 秒）で待つ。`Thread.sleep` で「たぶん終わった」を待たない | `RecordingEvents` |

---

## 4. 偽物の使い分け

| 偽物 | 本物の代わりにするもの | 置き場所 |
|---|---|---|
| ダミー SDK（`MockScannerSdk`、`MockBleCameraSdk`） | メーカーの SDK とハードウェア | `sdk/`、`sdk-ble/` |
| `RecordingEvents` | プラグイン本体（JS への送信） | `plugin/android/src/test` |
| Web 実装（`MockScannerWeb`） | ネイティブのプラグイン全体 | `plugin/src/web.ts` |
| 偽のプラグイン（`createFakePlugin`） | プラグインの JS | `app/tests/capacitorScannerAdapter.test.ts` |
| `FakeScannerPort` | アダプター＋プラグイン＋ネイティブ | `app/tests/fakeScannerPort.ts` |
| Prism のモック | API サーバー | [09-prism-mock-connection.md](09-prism-mock-connection.md) |

- **偽物は契約に合わせて作る。** 偽物が本物と違う振る舞いをすると、テストが通っても実機で動きません。契約（`definitions.ts`）を変えたら、Web 実装・偽のプラグイン・`FakeScannerPort` を同じ PR で直します。
- **1 つのテストで偽物は 1 種類にする。** store のテストで偽のポートと偽のプラグインを両方使うと、何を確かめているのかがぼやけます。

---

## 5. 契約（JS とネイティブ）がずれないようにする

JS（`definitions.ts`、`web.ts`）と Java（`MockScannerPlugin`）は、別々の言語で同じ約束（メソッド名・イベント名・キー名・エラーコード）を実装しています。ここがずれると、段 1〜4 がすべて通っても実機で動きません。

- 今の対策: 変更するときは 3 か所（`definitions.ts`、`web.ts`、`MockScannerPlugin.java`）を同じ PR で直す。PR の説明に「契約の変更あり」と書く。
- 追加できる対策（案）:
  - イベント名とエラーコードを 1 つの JSON にまとめ、TS と Java の両方のテストでその JSON と一致することを確かめる
  - `npm run build` で作られる `dist/docs.json`（docgen の出力）の差分を、レビューで見る

---

## 6. 実機での確認（段 6）

### 6.1 準備

- `cd plugin && npm run build`、`cd app && npm run build && npx cap sync android`、`npx cap run android`（[05-build-and-run.md](05-build-and-run.md)）
- `app/.env` に両方のライセンスキーがあること（`.env.example` 参照）
- Logcat と `chrome://inspect` を開いておく

### 6.2 確認する手順

| # | 操作 | 期待すること |
|---|---|---|
| 1 | 初めて起動し、端末カメラで「開始」 | カメラの許可ダイアログが出る。許可すると結果が届き続ける |
| 2 | 許可ダイアログで「許可しない」 | 「許可を求める」ボタンが出る。もう一度押すとダイアログが出る |
| 3 | 2 回拒否する（または「今後表示しない」） | ダイアログが出ずに拒否のまま。設定アプリで許可すると使える |
| 4 | 外部カメラを選び「探す」 | Bluetooth の許可ダイアログが出る。許可すると 3 台が順に見つかる |
| 5 | 1 台に「接続」→「開始」 | 接続中 → 接続済み。結果に Bluetooth のアイコンが付く |
| 6 | 外部カメラで読み取り中に、端末カメラを選んで「開始」 | 外部カメラが止まり、端末カメラで読み取りが始まる。接続は保たれる |
| 7 | 読み取り中にホームボタンで裏に回し、戻す | 止まっている（STOPPED）。外部カメラは接続済みのまま。自動では再開しない |
| 8 | `linkLossRate` を上げて外部カメラで読み取る（開発用） | 止まり、「接続が切れました」が出て、未接続に戻る |
| 9 | 外部カメラに接続したまま、開発用のライブリロードで WebView を読み込み直す | 画面の表示がネイティブの状態とずれない（今は表示が未接続に戻る。`getConnection()` で取り直す処理は今後の課題） |
| 10 | 端末の Bluetooth を OFF にする | 実物の SDK では切断が届くこと（ダミーでは再現しない。実物の SDK で確認する） |
| 11 | 画面を回転させる | 読み取りが止まらず、表示も崩れない |
| 12 | 長時間（10 分以上）読み取る | 一覧は 100 件で止まり、動きが重くならない |

### 6.3 機種の組み合わせ

実物の SDK では、次の組み合わせで 6.2 を行うのがおすすめです。

- Android の版: 対象のいちばん古い版（13）と、いちばん新しい版
- メーカー: 現場で使う機種を最低 1 台ずつ
- WebView: 古い版が入った端末が残っていれば 1 台（`minWebViewVersion` を決めるため）

---

## 7. コマンド一覧（Windows / PowerShell）

| 段 | 場所 | コマンド |
|---|---|---|
| 1 | `sdk/`、`sdk-ble/` | `.\gradlew.bat test` |
| 2・5 | `plugin/` | `npm run verify:android`（`android/` で Gradle の build と test） |
| 3 | `plugin/` | `npm test` |
| 4 | `app/` | `npm test`、型の確認は `npm run typecheck` |
| 6 | `app/` | `npm run build; npx cap sync android; npx cap run android` |

変更した段だけを回し、PR を出す前に段 1〜5 をすべて回します。

## 8. これからの課題

- **CI**: 今は GitHub Actions がありません。段 1〜4 は Linux でも動くので、PR ごとに自動で回す設定を足すと、壊れたことにすぐ気づけます。段 5 は Android SDK を入れる手順が必要です。
- **プラグイン本体のテスト**: `MockScannerPlugin` の権限チェックやイベントの詰め方は、今は実機でしか確かめていません。Robolectric を使うと、端末なしで Capacitor の境界も試せます。
- **画面の自動操作**: 実機の手順（6.2）の一部は、Maestro や Appium などで自動化できます。権限ダイアログやライフサイクルを含む流れが安定してから検討します。
