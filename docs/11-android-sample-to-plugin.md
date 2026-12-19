# 11. Android のサンプルコードを Capacitor プラグインに変換する方法

## 概要

- メーカーの SDK に付いてくる Android のサンプルコードは、ふつう **Activity の中に全部が書かれて** います（`onCreate` で SDK を作り、ボタンで開始し、結果を `TextView` に出す）。Capacitor では、その Activity の役目を **`Plugin` クラス** が引き受けます。画面は WebView（Vue）に移ります。
- 変換は「Activity の何を、Plugin の何に置き換えるか」の対応表で考えると迷いません。この資料では項目ごとに対応をまとめます。
- 最初に **「0. 全体マップ」** で、部品とつながりを 1 枚の図で見渡せます。
- **今回まとめたのは「1. Plugin クラスの使い方」です。** 2 以降は見出しと要点だけ先に置き、順に書き足していきます。
- ExternalReader（このリポジトリのプラグイン）は、ここでの変換をすべて済ませた完成形です。各項目に、どこを見ればよいかを書いています。
- Capacitor 8.7.1 の `core` の中身（`com.getcapacitor.Plugin` と `PluginCall`）で、メソッドの有無と非推奨の印を確かめて書いています。

### 項目の一覧

| # | 項目 | サンプルコードでの書き方 | Capacitor での書き方 | 状態 |
|---|---|---|---|---|
| 1 | **Plugin クラスの使い方** | `Activity` に全部書く | `Plugin` を継承したクラスに移す | **済** |
| 2 | 権限の確認・要求 | `checkSelfPermission` / `requestPermissions` / `onRequestPermissionsResult` | `@Permission` ＋ `requestPermissionForAlias` ＋ `@PermissionCallback` | 予定 |
| 3 | 別の画面を開いて結果をもらう | `startActivityForResult` / `registerForActivityResult` | `startActivityForResult(call, intent, "名前")` ＋ `@ActivityCallback` | 予定 |
| 4 | SDK が画面（View）を出す場合 | レイアウト XML に SDK の View を置く | 別の Activity を開く / WebView の上に重ねる | 予定 |
| 5 | 結果を画面に出す | `textView.setText(...)` | `resolve` / `notifyListeners` で JS へ送り、Vue で表示 | 予定（[06](06-capacitor-events.md) に一部あり） |
| 6 | SDK の組み込み（Gradle・Manifest） | サンプルの `build.gradle` / `AndroidManifest.xml` | アプリの `android/app` に移す（[04](04-replace-sdk.md) に一部あり） | 予定 |
| 7 | JS 側の定義 | なし | `registerPlugin` と型定義（Java と同じ名前） | 予定 |

---

## 0. 全体マップ（Capacitor ＋ Java プラグイン）

Capacitor の Java プラグインを作るときに出てくる部品と、そのつながりを 1 枚にしたものです。サンプルコードを変換するときは、**サンプルの各行が、この図のどの箱に引っ越すか** を考えます。箱の中の番号は、この資料の項目番号です。

```mermaid
flowchart TB
  subgraph WEB["WebView（JS・Vue）"]
    direction TB
    UI["画面 Vue<br/>ReaderPage.vue<br/>（サンプルの layout XML・TextView・Button の代わり）⑤"]
    STORE["状態 Pinia store<br/>stores/reader.ts"]
    REG["registerPlugin('ExternalReader')<br/>externalreader/index.ts ⑦"]
    TYPES["型定義（Java と同じ名前）<br/>ExternalReaderPlugin.ts など ⑦"]
    WEBIMPL["Web 実装<br/>ExternalReaderWeb.ts<br/>（ブラウザで動かすとき）"]
    UI --> STORE --> REG
    TYPES -.型.-> REG
    REG -.ブラウザのとき.-> WEBIMPL
  end

  BRIDGE{{"Capacitor Bridge<br/>JS → Java：メソッド呼び出し（引数は JSON）<br/>Java → JS：Promise の結果・イベント"}}

  subgraph NATIVE["ネイティブ（Java・android/app）"]
    direction TB
    MAIN["MainActivity extends BridgeActivity<br/>registerPlugin(XxxPlugin.class) ①-1"]
    subgraph PLUGIN["@CapacitorPlugin(name = 'ExternalReader')<br/>ExternalReaderPlugin extends Plugin ①"]
      direction TB
      LOAD["load()<br/>（サンプルの onCreate）①-3"]
      METHOD["@PluginMethod xxx(PluginCall call)<br/>（サンプルの onClick）①-4"]
      CALL["PluginCall<br/>getString / getInt …（引数）①-5<br/>resolve / reject（1 回の結果）①-6"]
      NOTIFY["notifyListeners('readResult', …)<br/>（何度も届く結果）①-7"]
      LIFE["handleOnPause / handleOnDestroy …<br/>（サンプルの onPause など）①-8"]
      PERM["@Permission ＋ @PermissionCallback ②"]
      ACT["startActivityForResult ＋ @ActivityCallback ③"]
      CONF["getConfig()<br/>capacitor.config.ts の plugins.ExternalReader ①-10"]
      CTX["getContext() / getActivity() / getBridge()<br/>（サンプルの this）①-2"]
      METHOD --> CALL
    end
    ADAPTER["アダプター・マッパー<br/>CameraSdkAdapter / DeviceSdkAdapter<br/>（SDK の言葉 ⇄ プラグインの言葉）"]
    SDK[("メーカーの SDK（.aar）<br/>libs/*.aar ⑥")]
    MAIN --> PLUGIN
    PLUGIN --> ADAPTER --> SDK
    SDK -.コールバック.-> ADAPTER -.ReaderListener.-> NOTIFY
  end

  subgraph OS["Android OS"]
    direction LR
    MANI["AndroidManifest.xml<br/>build.gradle ⑥"]
    OSPERM["権限ダイアログ"]
    OSLIFE["Activity のライフサイクル"]
    OTHER["別の Activity<br/>（SDK の画面など）④"]
  end

  REG <==> BRIDGE <==> PLUGIN
  PERM -.-> OSPERM
  LIFE -.-> OSLIFE
  ACT -.-> OTHER
  SDK -.-> MANI
```

### 3 つの流れ

| 流れ | 道すじ | Java で書くところ | JS で書くところ |
|---|---|---|---|
| **呼び出し → 1 回の結果** | 画面 → store → `ExternalReader.startRead()` → Bridge → `@PluginMethod` → アダプター → SDK → `call.resolve()` → Bridge → `await` が終わる | `@PluginMethod`、`call.resolve` / `call.reject` | `await ExternalReader.xxx()`、`catch (e) { e.code }` |
| **何度も届く結果（イベント）** | SDK のコールバック → アダプター → `ReaderListener` → `notifyListeners` → Bridge → `addListener` の関数 → store → 画面 | `notifyListeners("名前", data)` | `ExternalReader.addListener('名前', fn)` |
| **Android 側からの割り込み** | OS（裏に回る・権限の結果・別画面の結果）→ `handleOnPause` / `@PermissionCallback` / `@ActivityCallback` → 必要なら `resolve` やイベントで JS へ | `handleOn...`、各 Callback | `requestPermissions()` の結果、イベント |

### 箱ごとの対応（サンプルコード → どこへ）

| 箱 | サンプルコードでの姿 | このリポジトリのファイル | 項目 |
|---|---|---|---|
| 画面 | `activity_main.xml`、`Button`、`TextView` | `src/pages/ReaderPage.vue` | 5 |
| 状態 | Activity のフィールド | `src/stores/reader.ts` | 5 |
| JS の入り口と型 | なし | `src/externalreader/index.ts`、`ExternalReaderPlugin.ts` ほか | 7 |
| Bridge | なし（Capacitor が用意する） | ― | ― |
| 登録 | `AndroidManifest.xml` の `<activity>` | `MainActivity.java` | 1-1 |
| Plugin クラス | `MainActivity`（`AppCompatActivity`）そのもの | `externalreader/ExternalReaderPlugin.java` | 1 |
| 権限 | `requestPermissions` / `onRequestPermissionsResult` | `ExternalReaderPlugin.java` の `@Permission` | 2 |
| 別画面の結果 | `startActivityForResult` / `onActivityResult` | （未使用） | 3 |
| アダプター・マッパー | なし（Activity から SDK を直接呼ぶ） | `camera/`、`device/` | 1-12 |
| SDK | `libs/*.aar`、`build.gradle` の依存 | `android/app/libs/`、`android/app/build.gradle` | 6 |
| 設定値 | 定数、`strings.xml` | `capacitor.config.ts`（今は未使用） | 1-10 |

- **いちばん大事な境界は Bridge です。** Bridge を通るのは JSON にできる値だけ（文字列・数・真偽・オブジェクト・配列）なので、SDK のオブジェクトや `Bitmap` はそのまま渡せません。Java 側で `JSObject` に詰め直します（ExternalReader の `toJSObject()`）。
- アダプター・マッパーの層は、Capacitor の決まりではなく、このリポジトリの設計です。SDK が 1 つで差し替える予定がなければ、Plugin から SDK を直接呼んでもかまいません。

---

## 1. Plugin クラスの使い方

### 1-0. 対応表（まずここだけ見れば変換できる）

| サンプルの Activity | Capacitor の Plugin | 補足 |
|---|---|---|
| `public class MainActivity extends AppCompatActivity` | `@CapacitorPlugin(name = "名前") public class XxxPlugin extends Plugin` | `name` が JS から見える名前 |
| `AndroidManifest.xml` に Activity を書く | `MainActivity` の `registerPlugin(XxxPlugin.class)` | アプリの中に置いたプラグインは手で登録する（1-1） |
| `onCreate()` で SDK を作る | `load()` で SDK を作る | 1 回だけ呼ばれる（1-3） |
| `this`（Context として） | `getContext()` | |
| `this`（Activity として） | `getActivity()` | |
| ボタンの `onClick` | `@PluginMethod public void xxx(PluginCall call)` | JS の `Xxx.xxx()` がそのまま呼ぶ（1-4） |
| `EditText` から値を読む | `call.getString("key")` など | JS が渡したオブジェクトのキーで読む（1-5） |
| 結果を `TextView` に出す（1 回） | `call.resolve(JSObject)` / `call.reject(msg, code)` | JS では Promise（1-6） |
| 結果を `TextView` に出す（何度も） | `notifyListeners("イベント名", JSObject)` | JS では `addListener`（1-7） |
| `onResume` / `onPause` / `onDestroy` | `handleOnResume` / `handleOnPause` / `handleOnDestroy` | 名前が `handleOn` で始まる（1-8） |
| `runOnUiThread(...)` | `getActivity().runOnUiThread(...)` または `getBridge().executeOnMainThread(...)` | `@PluginMethod` はメインスレッドで呼ばれない（1-9） |
| `Toast` / `AlertDialog` | 使わない（画面は Vue で出す） | どうしても出すならメインスレッドで（1-9） |
| `strings.xml` や定数に書いた設定 | `capacitor.config.ts` の `plugins.名前` → `getConfig()` | 1-10 |

### 1-1. クラスを作って登録する

```java
@CapacitorPlugin(name = "ExternalReader")      // JS の registerPlugin('ExternalReader') と同じ名前
public class ExternalReaderPlugin extends Plugin {
    ...
}
```

- `name` を省くとクラス名がそのまま使われます。省かずに書き、JS 側と同じ名前にそろえます。
- 権限を使うなら、ここに `permissions = { @Permission(...) }` も書きます（項目 2）。
- **npm パッケージではなくアプリの中に置いたプラグイン** は、`npx cap sync` で自動登録されません。`MainActivity` で登録します。

```java
public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(ExternalReaderPlugin.class);   // super.onCreate より前
        super.onCreate(savedInstanceState);
    }
}
```

`super.onCreate()` の後に登録すると、JS から見つからず `"ExternalReader" plugin is not implemented on android` になります。

ExternalReader では: `MainActivity.java`、`ExternalReaderPlugin.java` の先頭。

### 1-2. Activity の `this` を置き換える

サンプルコードは Activity の中なので、`this` を Context としても Activity としても使っています。Plugin は Activity ではないので、次のメソッドに置き換えます。

| 使い方 | サンプル | Plugin |
|---|---|---|
| Context が欲しい（SDK の生成、`getSystemService` など） | `this` / `getApplicationContext()` | `getContext()` |
| Activity が欲しい（`startActivity`、画面の向き、`runOnUiThread`） | `this` / `MainActivity.this` | `getActivity()` |
| WebView や Capacitor 全体が欲しい | なし | `getBridge()`（`getBridge().getWebView()` など） |

- SDK に渡すのは、ほとんどの場合 `getContext()` で足ります。SDK の説明に「Activity を渡すこと」とあるときだけ `getActivity()` を渡します。
- `getActivity()` の Activity は画面の回転などで作り直されることがあります。フィールドにずっと持たず、使うときに毎回呼びます。

### 1-3. `onCreate` の中身は `load()` に移す

```java
// サンプル
@Override
protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);      // ← 不要（画面は Vue）
    sdk = new CameraSdk(this);                    // ← load() へ
    findViewById(R.id.start).setOnClickListener(v -> startScan());  // ← @PluginMethod へ
}
```

```java
// Plugin
@Override
public void load() {
    sdk = new CameraSdk(getContext());
}
```

- `load()` はプラグインが作られたときに **1 回だけ** 呼ばれます。WebView を再読み込みしても、もう一度は呼ばれません。
- `setContentView` と `findViewById` は持ってきません。ボタンや表示は Vue の画面が受け持ちます。
- ライセンスキーを使う `init(key)` のように **失敗しうる初期化** は、`load()` ではなく `@PluginMethod`（例 `initialize`）にします。`load()` には JS へ失敗を返す手段がないためです。

ExternalReader では: `load()` はアダプターを作るだけで、SDK の初期化は `initialize` メソッドに分けています。

### 1-4. ボタンの処理を `@PluginMethod` にする

```java
// サンプル
private void startScan() {
    sdk.startScan(callback);
}
```

```java
// Plugin
@PluginMethod
public void startRead(PluginCall call) {
    sdk.startScan(callback);
    call.resolve();
}
```

- 条件は 3 つです。**`public void`**、引数は **`PluginCall` 1 つだけ**、**`@PluginMethod` を付ける**。メソッド名がそのまま JS のメソッド名になります。
- 受け取った `call` には、必ず最後に **`resolve` か `reject` のどちらかを 1 回** 呼びます。どちらも呼ばないと、JS の `await` がいつまでも終わりません。
- `@PluginMethod(returnType = PluginMethod.RETURN_CALLBACK)` という書き方もありますが、ExternalReader では使いません（[06](06-capacitor-events.md) の 3）。
- `checkPermissions` / `requestPermissions` / `addListener` / `removeAllListeners` は `Plugin` に最初からあるので、自分で書きません。

### 1-5. 引数を受け取る（`PluginCall`）

JS の `ExternalReader.initialize({ source: 'camera', licenseKey: 'abc' })` は、Java ではこう読みます。

```java
String source = call.getString("source");          // 無ければ null
String key    = call.getString("licenseKey", "");  // 無いときの値を渡せる
```

| JS の型 | 読み方 |
|---|---|
| string | `getString` |
| number（整数） | `getInt` / `getLong` |
| number（小数） | `getFloat` / `getDouble` |
| boolean | `getBoolean` |
| オブジェクト | `getObject`（`JSObject`） |
| 配列 | `getArray`（`JSArray`） |
| 全部まとめて | `getData()` |

- どれも、キーが無いと `null` を返します（`getInt` も `Integer` で返るので、`int` に入れる前に null を確かめる）。
- 必須の引数が無いときは、SDK を呼ぶ前に `call.reject("licenseKey がありません", "INVALID_ARGUMENT")` で返します。
- `hasOption()` は非推奨です。`getData().has("key")` を使います。

### 1-6. 1 回で終わる結果を返す（`resolve` / `reject`）

```java
JSObject ret = new JSObject();
ret.put("version", sdk.getVersion());
call.resolve(ret);                                 // JS: const { version } = await X.getSdkInfo()

call.reject("カメラの許可がありません", "PERMISSION_DENIED");  // JS: catch (e) { e.code }
```

- `reject` の 2 つ目（code）を付けると、JS で `error.code` で分けられます。メッセージは人が読む用、code はプログラムが見る用です。
- SDK がコールバックで後から結果を返す場合は、`call` を持ったまま待ち、コールバックの中で `resolve` します。1 回だけ返すなら `setKeepAlive` は要りません（[06](06-capacitor-events.md) の 1'）。
- SDK が対応していない機能は `call.unimplemented()`、端末で使えない機能は `call.unavailable()` で返せます。

### 1-7. 何度も届く結果を送る（`notifyListeners`）

サンプルでは、読み取るたびに `onScanned` の中で `TextView` を書き換えています。Plugin では、そこを JS へのイベントに置き換えます。

```java
// サンプル
public void onScanned(ScanData data) {
    runOnUiThread(() -> resultText.setText(data.getText()));
}
```

```java
// Plugin
public void onScanned(ScanData data) {
    JSObject ev = new JSObject();
    ev.put("text", data.getText());
    notifyListeners("readResult", ev);             // JS: X.addListener('readResult', ev => ...)
}
```

- `notifyListeners` はどのスレッドから呼んでもかまいません（`runOnUiThread` は要りません）。
- `hasListeners("readResult")` で、JS 側が受け取る準備をしているかを確かめられます。重い変換の前に確かめると無駄が省けます。
- `notifyListeners(name, data, true)` と 3 つ目に `true` を渡すと、JS がまだ `addListener` していないときのイベントを取っておき、登録されたときに渡します。ExternalReader では使っていません（状態は `stopRead` などの戻りで取り直す方針）。

ExternalReader では: SDK のコールバック → アダプター → `ReaderListener` → `ExternalReaderPlugin.onReadResult` → `notifyListeners`。

### 1-8. ライフサイクル（`onPause` など）

サンプルの Activity のライフサイクルは、Plugin では `handleOn` で始まるメソッドで受けます。どれも `protected` で、最初に `super` を呼びます。

| Activity | Plugin |
|---|---|
| `onStart` | `handleOnStart` |
| `onRestart` | `handleOnRestart` |
| `onResume` | `handleOnResume` |
| `onPause` | `handleOnPause` |
| `onStop` | `handleOnStop` |
| `onDestroy` | `handleOnDestroy` |
| `onNewIntent` | `handleOnNewIntent(Intent)` |
| `onConfigurationChanged` | `handleOnConfigurationChanged(Configuration)` |
| `onActivityResult` | 使わない（非推奨。項目 3 の `@ActivityCallback`） |
| `onRequestPermissionsResult` | 使わない（非推奨。項目 2 の `@PermissionCallback`） |

```java
@Override
protected void handleOnPause() {
    super.handleOnPause();
    sdk.stopScan();     // 裏に回ったらカメラを離す
}
```

- サンプルが `onPause` で止めて `onResume` で再開していても、そのまま真似しないほうが安全です。再開するかどうかは画面（JS）の状態で決まるので、ExternalReader では **止めるだけで、自動では再開しない** ことにしています（[02](02-sequence-diagrams.md) のライフサイクル）。
- `load()` より前にライフサイクルが呼ばれることはありませんが、フィールドが null の場合に備えて確かめておくと安心です。

### 1-9. スレッド

| どこで呼ばれるか | スレッド |
|---|---|
| `@PluginMethod` | Capacitor のプラグイン用スレッド（`CapacitorPlugins`。メインスレッドではない） |
| `load()` / `handleOn...` | メインスレッド |
| SDK のコールバック | SDK 次第（SDK の説明を見る） |

- サンプルが `onClick`（メインスレッド）から呼んでいた SDK のメソッドを、Plugin では別のスレッドから呼ぶことになります。**SDK が「メインスレッドから呼ぶこと」と決めているときは、メインスレッドに移します。**

```java
@PluginMethod
public void startRead(PluginCall call) {
    getBridge().executeOnMainThread(() -> {
        sdk.startScan(callback);
        call.resolve();
    });
}
```

- 画面（View、`Toast`、ダイアログ）を触るときもメインスレッドです。`getActivity().runOnUiThread(...)` でも同じことができます。
- 逆に、重い処理（ファイル、通信）をメインスレッドに移してはいけません。`@PluginMethod` のまま行います。
- `@PluginMethod` は、すべてのプラグインで共有する 1 本のスレッドで順番に走ります。そこで長く待つと、ほかの呼び出しも待たされます。SDK の完了を待つときは、ブロックせずにコールバックの中で `resolve` します。
- JS からの呼び出しと SDK のコールバックが同時に来ることがあるので、状態を持つなら `synchronized` で守ります（ExternalReader の `startRead` / `stopRead`、各アダプター）。

### 1-10. 設定値（`getConfig`）

サンプルで定数に書いていた設定（タイムアウトやモードなど）は、`capacitor.config.ts` に出せます。

```ts
// capacitor.config.ts
plugins: {
  ExternalReader: { scanTimeoutMs: 5000 },
},
```

```java
int timeout = getConfig().getInt("scanTimeoutMs", 3000);
```

- ライセンスキーのような秘密は、ここに書かないでください。`capacitor.config.json` はアプリの中にそのまま入ります。
- ExternalReader では今のところ使っていません（キーは `initialize` の引数）。

### 1-11. 使わないもの（非推奨）

Capacitor 8.7.1 の `Plugin` / `PluginCall` で非推奨の印が付いているもののうち、サンプルや古い記事に出てきやすいものです。

| 非推奨 | 代わり |
|---|---|
| `saveCall(call)` / `getSavedCall()` / `freeSavedCall()` | `call` をフィールドに持つ、または `call.setKeepAlive(true)` ＋ `getBridge().saveCall(call)` |
| `hasPermission(...)` / `hasRequiredPermissions()` | `getPermissionState("alias")` |
| `pluginRequestPermission(...)` / `handleRequestPermissionsResult(...)` | `requestPermissionForAlias(...)` ＋ `@PermissionCallback`（項目 2） |
| `startActivityForResult(call, intent, requestCode)` / `handleOnActivityResult(...)` | `startActivityForResult(call, intent, "メソッド名")` ＋ `@ActivityCallback`（項目 3） |
| `call.hasOption(key)` | `call.getData().has(key)` |
| `call.save()` | `call.setKeepAlive(true)` |
| `getConfigValue(key)` | `getConfig().getString(key)` など |

### 1-12. 変換の手順（まとめ）

1. サンプルの Activity を開き、**SDK を呼んでいる行** に印を付ける（生成・初期化・開始・停止・コールバック・終了）。
2. 生成を `load()` に、それ以外の呼び出しを `@PluginMethod` に 1 つずつ移す。`this` は 1-2 の表で置き換える。
3. 画面に出していた結果を、1 回なら `resolve`、何度もなら `notifyListeners` に置き換える。
4. `onPause` / `onDestroy` の後片付けを `handleOnPause` / `handleOnDestroy` に移す。
5. SDK の説明で、呼ぶスレッドの決まりを確かめ、必要なら `executeOnMainThread` で包む。
6. `MainActivity` で `registerPlugin` する。JS 側で `registerPlugin('名前')` と型を、Java と同じ名前で書く（項目 7）。

ExternalReader は、ここからさらに **SDK の呼び出しをアダプターに分けて**、Plugin が SDK のクラスを import しない形にしています。SDK が 1 つで差し替えの予定もなければ、最初は Plugin から SDK を直接呼んでもかまいません。分ける理由は [07](07-architecture-principles.md)、分け方は [04](04-replace-sdk.md) を見てください。

---

## 2. 権限の確認・要求（予定）

- `@CapacitorPlugin(permissions = { @Permission(alias = "camera", strings = { Manifest.permission.CAMERA }) })` で名前を付ける。
- 確認は `getPermissionState("camera")`、要求は `requestPermissionForAlias("camera", call, "cameraPermsCallback")`、結果は `@PermissionCallback private void cameraPermsCallback(PluginCall call)` で受ける。

## 3. 別の画面を開いて結果をもらう（予定）

- `startActivityForResult(call, intent, "scanResult")` と `@ActivityCallback private void scanResult(PluginCall call, ActivityResult result)`。

## 4. SDK が画面（View）を出す場合（予定）

## 5. 結果を画面に出す（予定）

## 6. SDK の組み込み（Gradle・Manifest）（予定）

## 7. JS 側の定義（予定）
