# 03. Capacitor でネイティブから JS へ値を届ける方法

## 比較

| # | 方式 | Java 側 | JS 側 | 向いている場面 |
|---|---|---|---|---|
| 1 | Promise | `call.resolve(data)` / `call.reject(msg, code)` | `await plugin.foo()` | 1 回呼ぶと 1 回だけ返る（SDK のバージョン取得など） |
| 2 | **プラグインイベント**（今回の方式） | `notifyListeners("scanResult", data)` | `plugin.addListener('scanResult', fn)` | 結果が何度も届く。受け取り手を複数にできる |
| 3 | コールバック方式 | `@PluginMethod(returnType = PluginMethod.RETURN_CALLBACK)` と `call.setKeepAlive(true)` のあと、`call.resolve(data)` を何度も呼ぶ | `const id = await plugin.watch(opts, (data, err) => …)` | 1 回の呼び出しごとに結果を流し続ける |
| 4 | ウィンドウ・ドキュメントのイベント | `bridge.triggerWindowJSEvent("myEvent", json)` / `triggerDocumentJSEvent` | `window.addEventListener('myEvent', fn)` | 特定のプラグインを通さず、アプリ全体に知らせる |

### 1. Promise

今回は `getSdkInfo`、`initialize`、`startScan`、`stopScan` がこの形です。失敗は `call.reject("メッセージ", "コード")` で返し、JS では `error.code` で区別します。

### 2. プラグインイベント

```java
// Java（MockScannerPlugin.java）
JSObject data = new JSObject();
data.put("value", r.getValue());
notifyListeners("scanResult", data);
```

```ts
// JS（capacitorScannerAdapter.ts）
await MockScanner.addListener('scanResult', (r) => { ... })
await MockScanner.removeAllListeners()   // 後片付け
```

- 一つのイベント名に複数のリスナーを付けられます。
- `notifyListeners(eventName, data, true)` のように第 3 引数 `retainUntilConsumed` を `true` にすると、リスナーがまだ登録されていないときに届いたイベントを保持し、最初のリスナーが登録された時点で渡します。通知から起動した直後のイベントを取りこぼしたくない場合などに使います。
- 公式の App プラグインのイベント（`appStateChange`、`backButton`、`pause`、`resume`）も、この方式の実例です。

```ts
import { App } from '@capacitor/app'
App.addListener('appStateChange', ({ isActive }) => { ... })
```

### 3. コールバック方式

公式の Geolocation プラグインの `watchPosition` がこの形です。

```java
@PluginMethod(returnType = PluginMethod.RETURN_CALLBACK)
public void watch(PluginCall call) {
    call.setKeepAlive(true);        // resolve しても call を捨てない
    bridge.saveCall(call);          // 後で取り出せるように Bridge に預ける
    watchingCallId = call.getCallbackId();
}

// 結果が出るたびに（別のメソッドやコールバックの中で）
PluginCall call = bridge.getSavedCall(watchingCallId);
if (call != null) {
    call.resolve(data);             // keepAlive なので何度でも resolve できる
}

@PluginMethod
public void clearWatch(PluginCall call) {
    PluginCall watching = bridge.getSavedCall(watchingCallId);
    if (watching != null) {
        bridge.releaseCall(watching);   // 預けた call を解放する
    }
    call.resolve();
}
```

`callbackId` だけを覚えておいても resolve はできません。`PluginCall` そのものをフィールドに持つか、上のように `bridge.saveCall` で預けておく必要があります。

```ts
const id = await Plugin.watch({}, (data, err) => { ... })
await Plugin.clearWatch({ id })
```

呼び出しと結果の流れが 1 対 1 で結び付くため、「条件の違う監視を同時にいくつも走らせる」場合に向いています。その代わり、止めるための API（`clearWatch` など）と、ネイティブ側の call の管理を自分で書く必要があります。

### 4. ウィンドウ・ドキュメントのイベント

プラグインの API を経由せず、`window` に直接イベントを投げます。どのプラグインを使っているかに関係なく受け取れる反面、型がなく、どこから来たのか追いにくくなります。アプリ全体への知らせ（ディープリンクを受けたときなど）に限って使うのが無難です。

## 今回プラグインイベント（2）を選んだ理由

1. 結果・エラー・状態変化の 3 種類を、イベント名（`scanResult` / `scanError` / `scanStateChange`）で分けられる。
2. 読み取りを始めた場所に関係なく、画面側は「届いたら表示する」だけで済む。ネイティブ側で onPause によって止めたときも、同じ `scanStateChange` で画面に伝わる。
3. スキャナーは同時に一つしか動かないので、3 の「呼び出しごとに結び付ける」利点が要らない。
4. `definitions.ts` で `addListener` の型を宣言できるため、4 と違って型がある。

## ハマりどころ：Web 実装が複数できてしまう

`registerPlugin` に `web: () => import('./web').then(m => new m.MockScannerWeb())` のような遅延読み込みを渡すとき、Capacitor は読み込み中の Promise を覚えていません。そのため、**Web 実装の読み込みが終わる前に複数の呼び出しが同時に来ると、呼び出しのたびにインスタンスが作られます。** その結果、リスナー、開始、停止が別々のインスタンスに届き、「開始はできるのに停止が効かない」「イベントが届かない」といった症状になります（画面の起動時に、`await` せずにリスナーを 3 つ登録していると起きます）。

このリポジトリでは、`plugin/src/index.ts` で読み込み中の Promise を覚えておき、何度呼ばれても同じインスタンスを返すようにしています。

```ts
let webInstance: Promise<import('./web').MockScannerWeb> | undefined;
const MockScanner = registerPlugin<MockScannerPlugin>('MockScanner', {
  web: () => (webInstance ??= import('./web').then((m) => new m.MockScannerWeb())),
});
```

ネイティブ（Android）で動くときは Web 実装を使わないので、この問題は起きません。ブラウザでの確認でだけ表に出る不具合です。テストでは `plugin/src/index.test.ts` と `app/tests/webPluginIntegration.test.ts` が、この状況を再現しています。
