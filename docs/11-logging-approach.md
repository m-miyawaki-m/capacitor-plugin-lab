# 11. Android アプリのロガーの考え方（調査・導入はまだ）

Capacitor のアプリでログをどう扱うかを調べた記録です。**まだ何も導入していません。** 導入するとしたらどれを選ぶかを決めるための材料です。

- 調査日：2026-12-13
- 確認した Capacitor：8.7.1（`app/node_modules/@capacitor/android` のソース）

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

このリポジトリの `app/capacitor.config.ts` には指定がないので、既定の `debug` です。つまり **何も入れなくても、デバッグビルドなら Vue のログもネイティブのログも Logcat で見られます。** リリースビルドでは、Vue の `console` は Logcat に出ません。

### 2.3 Capacitor の `Logger`（ソースで確認）

`com.getcapacitor.Logger` は、Capacitor 本体とプラグインが使うログの窓口です。

- `verbose` / `debug` / `info` / `warn` / `error` があり、中では `android.util.Log` を呼びます。
- `Logger.tags("MockScanner")` のように書くと、`Capacitor/MockScanner` というタグになります。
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
| 自作プラグインの Java（`plugin/`） | Capacitor の `Logger` | プラグインは配られる部品なので、アプリにライブラリを強制しない。`loggingBehavior` にもそろう |
| アプリ本体のネイティブ部分（`app/android/`） | Timber（必要になったら） | Android の定番の形。出力先の切り替えをここに集める |
| Vue 側（`app/src/`） | まずは `console` と Capacitor の転送 | 開発中はこれで足りる。現場の端末でログを見たい、回収したいという要件が出たら C を検討する |

ハンディターミナルのような業務アプリでは、最終的に「**現場で起きた問題のログを、どう回収するか**」で選ぶものが決まります。導入を決める前に、次の点を要件として決めておきます。

- [ ] リリースビルドでもログを残すか（残すなら、どのレベルから）
- [ ] 現場の端末のログを、誰が、どうやって回収するか（USB、ファイルの書き出し、サーバー送信）
- [ ] ログに出してはいけない情報（個人情報、トークン、読み取った値など）
- [ ] Vue とネイティブのログを、1本の時系列で見る必要があるか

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
