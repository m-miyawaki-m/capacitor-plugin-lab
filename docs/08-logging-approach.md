# 08. Android アプリのロガーの考え方（調査・導入はまだ）

Capacitor のアプリでログをどう扱うかを調べた記録です。**まだ何も導入していません。** 導入するとしたらどれを選ぶかを決めるための材料です。

- 調査日：2026-12-13
- 確認した Capacitor：8.7.1（`node_modules/@capacitor/android` のソース）

---

## 1. ロガーは「ログを取得する道具」ではない

Timber のようなロガーは、アプリがログを **書く** ときの窓口です。端末からログを **取得する** 道具ではありません。ログの扱いを3つの層に分けると、違いがわかります。

| 層 | 役割 | Android の例 | Web（Vue）の例 |
| --- | --- | --- | --- |
| ① 書く窓口 | アプリのコードが呼ぶ API。レベルとタグを付ける | Timber、`android.util.Log` | consola、loglevel、`console` |
| ② 出力先 | 書かれたログをどこへ流すか | Timber の Tree（Logcat、ファイル、Crashlytics など） | consola の reporter（コンソール、サーバー送信など） |
| ③ 集める・見る | 出たログを人が読む、回収する | Logcat（Android Studio、`adb logcat`）、Crashlytics の管理画面 | ブラウザの開発者ツール、Sentry など |

ロガーを入れる価値は、①の窓口を1つにまとめておくことで、**②の出力先を後から1か所で差し替えられる** ことです。

- 開発中だけ出し、本番では止める
- 本番ではエラーだけサーバーへ送る
- テストでは出力を記録して検証する

現場の端末からログを回収したい場合、①と②だけでは足りません。ファイルに書く出力先やサーバーへ送る出力先を用意し、さらに③の回収方法（ファイルを吸い上げる、サーバーで受ける）を決める必要があります。

---

## 2. Capacitor アプリには、ログの出どころが2つある

| 出どころ | 書き方 | Logcat への出方 |
| --- | --- | --- |
| ネイティブ（プラグインや SDK の Java） | `android.util.Log`、Capacitor の `Logger`、Timber など | そのまま出る |
| WebView（Vue） | `console.log` など | Capacitor が `Capacitor/Console` というタグで Logcat へ転送する |

### 2.1 Vue の `console` が Logcat に出るしくみ（ソースで確認）

- `BridgeWebChromeClient.onConsoleMessage` が WebView の `console` の出力を受け取ります。
- 受け取った出力は、`Logger.tags("Console")`（= `Capacitor/Console`）のタグで、`File: ... - Line ... - Msg: ...` の形に整えて出します。
- `console.error` は Error、`console.warn` は Warning、それ以外は Debug のレベルで出ます。

### 2.2 `loggingBehavior` の設定（ソースで確認）

`capacitor.config.ts` の `loggingBehavior`（または `android.loggingBehavior`）で、Capacitor の `Logger` を通るログ全体を切り替えます。

| 値 | 動き |
| --- | --- |
| `debug`（既定） | デバッグビルドのときだけ出す |
| `production` | リリースビルドでも出す |
| `none` | 出さない |

このリポジトリの `capacitor.config.ts` には指定がないので、既定の `debug` です。つまり **何も入れなくても、デバッグビルドなら Vue のログもネイティブのログも Logcat で見られます。** リリースビルドでは、Vue の `console` は Logcat に出ません。

### 2.3 Capacitor の `Logger`（ソースで確認）

`com.getcapacitor.Logger` は、Capacitor 本体とプラグインが使うログの窓口です。

- `verbose` / `debug` / `info` / `warn` / `error` があり、中では `android.util.Log` を呼びます。
- `Logger.tags("ExternalReader")` のように書くと、`Capacitor/ExternalReader` というタグになります。
- 上の `loggingBehavior` に従って、出すかどうかを判断します。

---

## 3. ネイティブ側の定番（デファクトスタンダード）

| ライブラリ | 向いている場面 |
| --- | --- |
| **Timber** | Android だけのアプリ。もっとも広く使われている。Tree を植えて出力先をまとめて管理する。Sentry などにも Timber との連携がある |
| SLF4J + logback-android | ファイルや SQLite にも残したいとき。Java のサーバー開発と同じ書き方ができる。ライブラリが重く、設定が多い |
| Kermit / Napier | Kotlin Multiplatform（Android と iOS でコードを共有する）のとき |
| `android.util.Log` | 標準の API。依存は増えないが、本番で止める処理などは自分で用意する |

Timber の最新版は、調査時点では確認できませんでした（5.0.1 という表記はありますが、日付が不明です）。導入するときに Maven Central で確認します。

---

## 4. 3つの方針の比較

| | A. Timber を入れる | B. 入れない（標準の API を直接使う） | C. Vue + Vuetify 側で実現する |
| --- | --- | --- | --- |
| 中身 | ネイティブ側に Timber を入れる。Vue は `console` のまま、または JS のロガー | `android.util.Log` か Capacitor の `Logger` を使う。必要なら薄い自作ラッパーを作る | JS のロガー（自作か consola）でログをまとめて管理する。Vuetify でアプリ内にログ画面を作る |
| メリット | ・本番で止める、ファイルやサーバーへ送るといった切り替えが1か所でできる<br>・タグを自動で付けられる<br>・定番なので情報が多い | ・依存が増えない<br>・プラグインとして配るとき、利用する側に Timber を強制しない<br>・Capacitor の `Logger` なら `loggingBehavior` にそろう<br>・覚えることが少ない | ・ブラウザでも実機でも同じしくみで動く<br>・端末の画面でログを見られる（PC につながない現場で便利）<br>・Vue とテストの知識だけで完結する |
| デメリット | ・ネイティブ側にしか効かない（Vue のログは別に管理する）<br>・プラグインに入れると、アプリ側にも依存が伝わる | ・`android.util.Log` を直接使う場合、リリースで止める処理を自分で書く（書き忘れると本番にログが残る）<br>・出力先を増やすとき、呼び出し側を全部直すことになる | ・ネイティブ側（プラグインや SDK）のログは拾えない<br>・**Vuetify はログの機能を持たない。** 担うのは画面だけで、しくみは自分で作る<br>・ログを端末に保存するには、別に Capacitor のプラグインが必要 |

---

## 5. 方向性の考え方

| 場所 | 向いているもの | 理由 |
| --- | --- | --- |
| ExternalReader の Java（`android/app/src/main/java/.../externalreader`・`camera`・`device`） | Capacitor の `Logger`（まずは） | 追加のライブラリが要らず、`loggingBehavior` にもそろう。アプリの中のクラスなので、後から Timber に替えるのも容易 |
| それ以外のネイティブ部分（`android/app/`） | Timber（必要になったら） | Android の定番の形。出力先の切り替えをここに集める |
| Vue 側（`src/`） | まずは `console` と Capacitor の転送 | 開発中はこれで足りる。現場の端末でログを見たい、回収したいという要件が出たら C を検討する |

ハンディターミナルのような業務アプリでは、最終的に「**現場で起きた問題のログを、どう回収するか**」で選ぶものが決まります。導入を決める前に、次の点を要件として決めておきます。

- [ ] リリースビルドでもログを残すか（残すなら、どのレベルから）
- [ ] 現場の端末のログを、誰が、どうやって回収するか（USB、ファイルの書き出し、サーバー送信）
- [ ] ログに出してはいけない情報（個人情報、トークン、読み取った値など）
- [ ] Vue とネイティブのログを、1本の時系列で見る必要があるか

---

## 6. 案：フロントとプラグインのログを、フロントからまとめて送る

要件を「フロント（Vue）とプラグイン（Java）の不具合を1か所で管理し、フロントからサーバーへ送る」とした場合の構成案です。**設計段階で、実装はしていません。** クラスやファイルの名前は仮のものです。

この要件では、5 の結論が1点変わります。Capacitor の `Logger` は Logcat に書くだけで、出力先を足せません。プラグインのログを JS へも流すため、プラグイン側に専用の窓口（下の図の `PluginLog`）を置きます。これは Timber の Tree と同じ考え方です。

### 6.1 全体図

```mermaid
flowchart TB
    subgraph PLUGIN["android/app（Java）"]
        direction TB
        SDKAD["CameraSdkAdapter・DeviceSdkAdapter など<br/>プラグインの処理"]
        PLOG["PluginLog（新設）<br/>ログの窓口"]
        CRASH["CrashRecorder（新設）<br/>落ちる直前にファイルへ書く"]
        MP["ExternalReaderPlugin<br/>Capacitor との境界"]
        SDKAD -- "PluginLog.w(...)" --> PLOG
        PLOG -- "Logcat にも出す" --> LOGCAT[("Logcat")]
        PLOG --> MP
        CRASH -- "クラッシュ記録ファイル" --> FILE[("端末内のファイル")]
        FILE -- "次の起動時に読む" --> MP
    end

    MP == "イベント 'log'<br/>（Capacitor Bridge）" ==> SRC

    subgraph APP["Vue + Vuetify（src/）"]
        direction TB
        SRC["pluginLogSource.ts（新設）<br/>プラグインのログを受け取る"]
        VUE["画面・Store・API の処理<br/>logger.error(...)"]
        LOGGER["logger（新設）<br/>JS のロガー。出力先を束ねる"]
        SRC --> LOGGER
        VUE --> LOGGER
        LOGGER -- "出力先 1" --> CONSOLE["console<br/>（開発時。Logcat にも転送される）"]
        LOGGER -- "出力先 2" --> QUEUE[("送信待ちの箱<br/>IndexedDB など<br/>件数の上限あり")]
        LOGGER -- "出力先 3" --> VIEW["ログ画面（Vuetify）<br/>現場で端末から見る"]
        QUEUE --> SENDER["logSender.ts（新設）<br/>通信できるときにまとめて送る<br/>失敗したら箱に残す"]
    end

    SENDER == "POST /api/logs" ==> SERVER

    subgraph BACK["サーバー"]
        SERVER["ログを受け取る API<br/>（開発中は Prism のモック）"]
    end
```

### 6.2 層ごとの役割

| 場所 | 部品（仮の名前） | 役割 |
| --- | --- | --- |
| Java | `PluginLog` | プラグインのログの窓口。Logcat に出し、同時に JS へイベントで渡す |
| Java | `CrashRecorder` | 例外でアプリが落ちる直前に、内容を端末内のファイルへ書く |
| Java（境界） | `ExternalReaderPlugin` | イベント `log` を JS に送る。起動時に、前回のクラッシュ記録を渡す |
| 契約 | `src/externalreader/`（Java と 1 対 1） | イベント `log` の型（レベル、タグ、メッセージ、時刻）を足す。Java 側に同じ名前のクラスを足す |
| Vue（受け口） | `pluginLogSource.ts` | プラグインのイベントを受け取り、`logger` に渡す |
| Vue（窓口） | `logger` | 画面・Store・プラグインのログを1か所で受け、出力先に配る |
| Vue（出力先） | console / 送信待ちの箱 / ログ画面 | 開発時の確認、送信、現場での確認 |
| Vue（送信） | `logSender.ts` | 箱にたまったログを、通信できるときにまとめて送る |
| サーバー | `POST /api/logs` | 受け取って保存する。開発中は `openapi.yaml` に定義して Prism で受ける |

### 6.3 クラッシュしたときの流れ

ネイティブでアプリが落ちると、WebView も一緒に止まります。そのため、その場ではフロントから送れません。「書いておいて、次の起動時に送る」流れにします。

```mermaid
sequenceDiagram
    autonumber
    participant SDK as SDK / プラグインの処理
    participant CR as CrashRecorder
    participant F as 端末内のファイル
    participant MP as ExternalReaderPlugin
    participant JS as Vue（logger / logSender）
    participant SV as サーバー

    Note over SDK,SV: 1回目の起動：アプリが落ちる
    SDK->>CR: 想定外の例外
    CR->>F: 例外の内容と時刻を書く
    Note over SDK,JS: アプリが終了（WebView も止まる）

    Note over SDK,SV: 2回目の起動：前回の分を送る
    JS->>MP: getPendingCrashReports()
    MP->>F: 記録を読む
    MP-->>JS: クラッシュの記録
    JS->>JS: 送信待ちの箱に入れる
    JS->>SV: POST /api/logs
    SV-->>JS: 受け取り完了
    JS->>MP: clearCrashReports()
    MP->>F: 記録を消す
```

### 6.4 既製のサービスを使う場合との違い

Sentry などのエラー収集サービスを使う場合、送るのは各層の SDK です。フロントが送るわけではありません。

| | 自作（6.1 の構成） | 既製のサービス（Sentry など） |
| --- | --- | --- |
| 送る主体 | フロントがまとめて送る | JS とネイティブの SDK が、それぞれ直接送る |
| 作るもの | 6.2 の部品すべてと、受け取る API | 初期化の設定だけ（管理画面は最初からある） |
| クラッシュ | 6.3 の仕組みを自分で作る | SDK が拾い、次の起動時に送る |
| 送り先 | 自社のサーバー | 外部のサービス（業務アプリでは許可が必要なことが多い） |

Sentry や Crashlytics の Capacitor 8 への対応状況は、まだ確認していません。

### 6.5 決めること

- [ ] 外部のサービスを使ってよいか（使えるなら 6.4 の右の列、使えないなら 6.1 の構成）
- [ ] 送るレベル（例：warn 以上だけ送る）と、箱にためる件数の上限
- [ ] ログに含めてはいけない値（読み取ったコード、個人情報、トークン）
- [ ] ログ画面を現場の作業者に見せるか、管理者だけにするか

---

## 参考

- [JakeWharton/timber（GitHub）](https://github.com/JakeWharton/timber)
- [Sentry: Timber integration](https://docs.sentry.io/platforms/android/timber)
- [Android Developers: JavaScript コンソールログを使用してデバッグする](https://developer.android.com/develop/ui/views/layout/webapps/debug-javascript-console-logs?hl=ja)
- [Managing Logging in a Multi-Module Android Application](https://proandroiddev.com/managing-logging-in-a-multi-module-android-application-eb966fb7fedc)
- [slf4j-timber](https://github.com/arcao/slf4j-timber)
- [Touchlab: Headless Kermit](https://touchlab.co/headless-kermit)
- [AOSP: Understanding logging](https://source.android.com/docs/core/tests/debug/understanding-logging)
- Capacitor 8.7.1 のソース：`com/getcapacitor/Logger.java`、`CapConfig.java`、`BridgeWebChromeClient.java`
