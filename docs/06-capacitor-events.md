# 06. Capacitor でネイティブから JS へ値を届ける方法

## 概要

- ExternalReader では 2 つの方式を使い分けています。**1 回で終わるものは Promise**、**何度も届くものはプラグインイベント** です。
- 「探す」「つなぐ」のように時間がかかるが 1 回で終わるものは、`PluginCall` を持ったまま待ち、終わったときに `resolve` / `reject` します（イベントにはしません）。
- コールバック方式（`RETURN_CALLBACK`）とウィンドウのイベントは使いません。

## 比較

| # | 方式 | Java 側 | JS 側 | ExternalReader での使い方 |
|---|---|---|---|---|
| 1 | Promise（すぐ返す） | `call.resolve(data)` / `call.reject(msg, code)` | `await ExternalReader.foo()` | `getSdkInfo`・`initialize`・`startRead`・`stopRead`・`disconnect` |
| 1' | Promise（後で返す） | `call` を持ったまま、SDK の知らせが来たら `call.resolve()` | 同上 | `findDevices`（探し終わったら）・`connect`（つながったら） |
| 2 | **プラグインイベント** | `notifyListeners("readResult", data)` | `ExternalReader.addListener('readResult', fn)` | `readResult`・`readError`・`readStateChange`・`connectionChange` |
| 3 | コールバック方式 | `@PluginMethod(returnType = RETURN_CALLBACK)` と `call.setKeepAlive(true)` | `const id = await plugin.watch(opts, cb)` | 使わない |
| 4 | ウィンドウのイベント | `bridge.triggerWindowJSEvent(...)` | `window.addEventListener(...)` | 使わない |

### 1. Promise

失敗は `call.reject("メッセージ", "コード")` で返し、JS では `error.code` で区別します。ExternalReader では、アダプターが投げた `ReaderException` をプラグインの `reject()` でそのまま返しています。

```java
// ExternalReaderPlugin.java
} catch (ReaderException e) {
    call.reject(e.getMessage(), e.getCode());
}
```

### 1'. Promise を後で返す（findDevices・connect）

`@PluginMethod` から戻った後でも、`PluginCall` を持っていれば後から `resolve` / `reject` できます（`setKeepAlive` は 1 回だけ返すなら要りません）。ExternalReader では `ReaderCallback` という口で、アダプターから結果を受け取ってから返します。

```java
// ExternalReaderPlugin.connect
device.connect(call.getString("deviceId"), new ReaderCallback<Void>() {
    @Override public void onSuccess(Void value) { call.resolve(); }
    @Override public void onFailure(ReaderException error) { call.reject(error.getMessage(), error.getCode()); }
});
```

こうすると JS は `await ExternalReader.connect({ deviceId })` の後に「つながっている」と分かり、画面の書き方が素直になります。

### 2. プラグインイベント

```java
// ExternalReaderPlugin.java（ReaderListener の実装）
@Override
public void onReadResult(ReadResult result) {
    notifyListeners(EVENT_READ_RESULT, result.toJSObject());   // "readResult"
}
```

```ts
// src/stores/reader.ts
await plugin.addListener('readResult', (r) => { ... })
await plugin.removeAllListeners()   // 後片付け
```

- 1 つのイベント名に複数のリスナーを付けられます。
- `notifyListeners(name, data, true)` のように第 3 引数 `retainUntilConsumed` を `true` にすると、リスナーがまだ無いときのイベントを保持して、最初のリスナーに渡します。ExternalReader では使っていません（store がリスナーを先に登録するため）。

### 3. コールバック方式（使わない）

呼び出し 1 回ごとに結果を流し続ける方式です（公式の Geolocation の `watchPosition` など）。条件の違う監視を同時にいくつも走らせるときに向きますが、止めるための API と `PluginCall` の管理を自分で書く必要があります。ExternalReader は同時に 1 つしか読み取らないので、この利点は要りません。

### 4. ウィンドウのイベント（使わない）

プラグインを通さず `window` にイベントを投げます。型がなく、どこから来たのか追いにくいので使いません。

## プラグインイベントを選んだ理由

1. 結果・エラー・状態・接続の 4 種類を、イベント名で分けられる。
2. 読み取りを始めた場所に関係なく、画面は「届いたら映す」だけで済む。ネイティブが自分で止めたとき（裏に回った・電波が切れた）も、同じ `readStateChange` で伝わる。
3. 2 つの SDK を同時に使わないので、コールバック方式の「呼び出しごとに結び付ける」利点が要らない。
4. `ExternalReaderPlugin.ts` で `addListener` の型を宣言できる。

## ハマりどころ：ブラウザ用の実装が複数できてしまう

`registerPlugin` に `web: () => import('./ExternalReaderWeb').then(...)` のような遅延読み込みを渡すと、Capacitor は読み込み中の Promise を覚えていません。読み込みが終わる前に複数の呼び出しが同時に来ると、そのたびにインスタンスが作られ、リスナー・開始・停止が別々のインスタンスに届きます。

`src/externalreader/index.ts` では読み込み中の Promise を覚えておき、何度呼ばれても同じインスタンスを返しています。Android では Java の実装を使うので、この問題はブラウザでだけ起きます。

```ts
let webInstance: Promise<import('./ExternalReaderWeb').ExternalReaderWeb> | undefined
export const ExternalReader = registerPlugin<ExternalReaderPlugin>('ExternalReader', {
  web: () => (webInstance ??= import('./ExternalReaderWeb').then((m) => new m.ExternalReaderWeb())),
})
```
