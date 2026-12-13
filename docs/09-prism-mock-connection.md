# 09. USB の実機アプリと、PC の Prism モックをつなぐ（方針と設定）

> **この資料は設計の段階です。まだ実機では確かめていません。**
> 各項目に「確認状況」を付けています。「要実機確認」の項目は、実機で試したあとに結果を書き込んでください。

## 0. 前提

- 端末は **USB でつなぐだけ**（Wi-Fi でのデバッグや、同じ LAN を使った通信はしない）
- PC（Windows）で Prism を起動し、OpenAPI の定義からダミーの API を返す
- アプリは Capacitor 8（WebView のアドレスは `https://localhost`。`androidScheme` の既定値が `https` のため）

## 1. 方針（結論）

| 決めること | 方針 | 理由 |
|---|---|---|
| 端末から PC へ届く経路 | **`adb reverse`**（USB 経由のポート転送） | Wi-Fi や LAN を使わない。Windows のファイアウォールを開ける必要もない |
| Prism の待ち受け | `127.0.0.1:4010`（Prism の既定値のまま） | `adb reverse` は PC 側の localhost に届けるので、外に公開しなくてよい |
| アプリから見た API の URL | `http://localhost:4010` | `adb reverse` により、端末の localhost:4010 が PC の localhost:4010 になる |
| URL の切り替え | `VITE_API_BASE_URL`（`.env.development` と `.env.production` で分ける） | 本番の URL を画面のコードに書かない |
| HTTP の送り方 | **CapacitorHttp を有効にする**（JS の `fetch` が、ネイティブの HTTP で送られる） | WebView の CORS と、https から http を呼ぶ「混在コンテンツ」の問題を避けられる |
| 平文（http）の許可 | **debug ビルドだけ**、localhost と 127.0.0.1 に限って許可する | Android 9 以降は http が既定で禁止。本番に持ち込まない |
| Prism の起動場所 | **Windows 側**（WSL ではなく） | `adb` も Windows 側で動いているので、経路が一番短い |

全体の経路:

```
[端末]                                       [Windows PC]
WebView (https://localhost)
  └ fetch('http://localhost:4010/...')
      └ CapacitorHttp（ネイティブの HTTP）
          └ 端末の localhost:4010
              ══ USB（adb reverse tcp:4010 tcp:4010）══▶ PC の 127.0.0.1:4010
                                                          └ Prism（openapi.yaml）
```

## 2. なぜこの組み合わせか（つまずきやすい点）

| つまずき | 内容 | この方針での扱い |
|---|---|---|
| 端末の localhost は端末自身 | 何もしないと、`http://localhost:4010` は端末の中を探して失敗する | `adb reverse` で PC に転送する |
| 混在コンテンツ | 画面は `https://localhost` なので、`http://` の API を `fetch` すると止められることがある（localhost は例外扱いされる場合もある） | CapacitorHttp でネイティブから送るので、WebView の制限を通らない |
| CORS | WebView から別のオリジン（`localhost:4010`）を呼ぶと、CORS の確認が入る | CapacitorHttp ならかからない。Prism も既定で CORS ヘッダーを返す（`--cors` が既定で true） |
| 平文の禁止 | Android 9（API 28）以降は、アプリからの http 通信が既定で禁止 | debug ビルドだけ、localhost への http を許可する |
| `adb reverse` が消える | USB を抜き差しする、`adb kill-server` する、端末を再起動すると、転送が消える | つなぎ直したら、もう一度 `adb reverse` を実行する |
| `androidScheme` を `http` に変える案 | 混在コンテンツは消えるが、WebView のオリジンが変わり、保存データ（localStorage など）が別扱いになる | **採らない**。途中で変えるとデータが消えたように見える |

## 3. 具体的な設定（作る・変えるファイル）

### 3-1. API の定義と Prism

```
capacitor-plugin-lab/
└─ api/
   └─ openapi.yaml      ← API の契約。Prism はこれを読んで応答する
```

```powershell
# app/ に、版を固定して入れる（全体に入れない）
npm install -D @stoplight/prism-cli

# 起動（Windows の PowerShell で）
npx prism mock ..\api\openapi.yaml -h 127.0.0.1 -p 4010
```

`app/package.json` に、起動用のスクリプトを用意しておくと楽です。

```json
"scripts": {
  "mock:api": "prism mock ../api/openapi.yaml -h 127.0.0.1 -p 4010"
}
```

| Prism のオプション | 意味 | 既定値（確認済み） |
|---|---|---|
| `-h` / `--host` | 待ち受けるアドレス | `127.0.0.1` |
| `-p` / `--port` | ポート | `4010` |
| `--cors` | CORS ヘッダーを返す | `true` |
| `-d` / `--dynamic` | 例を毎回ランダムに作る | `false`（定義の `example` を返す） |
| `--errors` | 定義に合わない要求・応答をエラーにする | `false`（開発中は `true` がおすすめ） |

エラーの画面を試すときは、要求に `Prefer` ヘッダーを付けると、返す応答を選べます（例: `Prefer: code=500`、`Prefer: example=empty`）。

### 3-2. USB の転送

```powershell
adb devices                          # 端末が device と出ること
adb reverse tcp:4010 tcp:4010        # 端末の 4010 → PC の 4010
adb reverse --list                   # 設定されたことを確かめる
```

`npx cap run android --forwardPorts 4010:4010` でも同じことができます（Capacitor の CLI が、起動時に転送を設定する。確認済み: CLI のオプションにある）。指定できるのは 1 組なので、画面のライブリロード（5173）と両方使うときは、`adb reverse` を手で実行します。

### 3-3. API の URL を環境ごとに分ける

```
app/.env.development    VITE_API_BASE_URL=http://localhost:4010
app/.env.production     VITE_API_BASE_URL=https://api.example.com
```

- `npm run build` は production になります。実機で Prism を使う debug ビルドを作るときは、`npx vite build --mode development` のように、モードを指定します。
- 画面のコードでは `import.meta.env.VITE_API_BASE_URL` を直接使わず、`src/infrastructure/` の API クライアントだけが読みます（スキャナーのアダプターと同じ考え方）。

### 3-4. CapacitorHttp を有効にする

`app/capacitor.config.ts`:

```ts
plugins: {
  CapacitorHttp: { enabled: true },   // 実機では fetch / XMLHttpRequest がネイティブで送られる
},
```

- ブラウザ（`npm run dev`）では効きません。ブラウザからは普通の `fetch` で Prism に届きます（Prism の CORS が既定で有効なので通る）。
- 変えたあとは `npx cap sync android` が必要です。

### 3-5. debug ビルドだけ http を許可する

本番の設定（`src/main/`）には触らず、**debug 用のフォルダー** に置きます。Android のビルドは、debug ビルドのときだけ `src/debug/` の内容を重ねます。

`app/android/app/src/debug/res/xml/network_security_config.xml`（新規）:

```xml
<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="false">localhost</domain>
        <domain includeSubdomains="false">127.0.0.1</domain>
    </domain-config>
</network-security-config>
```

`app/android/app/src/debug/AndroidManifest.xml`（新規）:

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application android:networkSecurityConfig="@xml/network_security_config" />
</manifest>
```

`usesCleartextTraffic="true"`（すべての http を許可）は使いません。許可は localhost だけにします。

### 3-6. Vite の設定

Vite に関係する設定は、次の 4 つです。

#### (1) 環境変数の型：`app/src/env.d.ts`

すでにあるライセンスキーの型の横に足します。

```ts
interface ImportMetaEnv {
  readonly VITE_SCANNER_LICENSE_KEY?: string
  /** API の URL。開発中は Prism（http://localhost:4010）、本番は https の URL。 */
  readonly VITE_API_BASE_URL: string
}
```

#### (2) 環境ファイルの読み込まれ方

| コマンド | モード | 読まれるファイル（後ろほど優先） |
|---|---|---|
| `npm run dev`（`vite`） | development | `.env` → `.env.local` → `.env.development` → `.env.development.local` |
| `npm run build`（`vite build`） | production | `.env` → `.env.local` → `.env.production` → `.env.production.local` |
| `vite build --mode development` | development | development のファイル |

- `VITE_` で始まる変数だけが画面のコードに入ります。**ビルドしたときに値が JS に埋め込まれる** ので、秘密の値は置けません。
- `.env.development` と `.env.production` には URL しか書かないので git に入れてよい。手元だけで変えたい値は `.env.development.local` に書きます（`*.local` を `.gitignore` に入れる）。
- 実機用の debug ビルドで Prism を使うためのスクリプトを `app/package.json` に足します。

```json
"build:dev": "vue-tsc -b && vite build --mode development"
```

  実機で Prism につなぐ手順は、`npm run build:dev` → `npx cap sync android` → `npx cap run android` です。

#### (3) `app/vite.config.ts` の `server`

```ts
export default defineConfig({
  // …今の plugins と resolve はそのまま
  server: {
    host: '127.0.0.1',   // localhost だと IPv6（::1）だけで待ち受けることがある。adb reverse やブラウザから確実に届くように固定
    port: 5173,
    strictPort: true,    // 5173 が使用中なら、別のポートに逃げずにエラーにする（転送の設定とずれないように）
  },
})
```

これで、以前の `npx vite --host 127.0.0.1` を毎回付ける必要がなくなります。

**proxy は使いません。** ブラウザからは Prism を直接呼べるためです（Prism が既定で CORS ヘッダーを返す）。proxy を使うと、ブラウザでは `/api`、実機では `http://localhost:4010` と URL が 2 通りになり、混乱のもとになります。

#### (4) 実機でのライブリロード（必要になったら）

画面を変えるたびに APK を作り直さずに、実機の WebView から PC の Vite を直接表示する方法です。

```powershell
# ターミナル 1
npm run dev                                 # 127.0.0.1:5173（上の server 設定）
# ターミナル 2
npx prism mock ..\api\openapi.yaml -h 127.0.0.1 -p 4010
# ターミナル 3
adb reverse tcp:5173 tcp:5173
adb reverse tcp:4010 tcp:4010
npx cap run android -l --host localhost --port 5173
```

| 確認済みのこと（Capacitor CLI のコードで確認） | 内容 |
|---|---|
| `-l` がすること | アプリの中の設定ファイル（`android/app/src/main/assets/capacitor.config.json`）に `server.url = http://localhost:5173` を書き、終わると元に戻す |
| `-l` がしないこと | `cleartext`（http の許可）は付けない |
| `--forwardPorts` | 1 組しか指定できない。5173 と 4010 の 2 つが必要なので `adb reverse` を手で実行する |

ライブリロード中の注意:

- 画面は `http://localhost:5173` から読み込まれるので、**WebView のオリジンが `https://localhost` から変わります**。localStorage などの保存データは、普段のビルドとは別になります。
- http の画面を読み込むため、3-5 の debug 用の http 許可が必要です（localhost を許可しているので、5173 にも効く見込み。**要実機確認**）。
- 終わったあと、普段のビルドに戻すには `npx cap sync android` をし直すと確実です。

## 4. 確認のチェックリスト

### 4-1. 準備

| # | 確認すること | 確認状況 |
|---|---|---|
| 1 | Prism を Windows で起動し、PC のブラウザで `http://127.0.0.1:4010/<パス>` が応答を返す | 未 |
| 2 | `adb devices` で端末が `device` | 未 |
| 3 | `adb reverse --list` に `tcp:4010 tcp:4010` が出る | 未 |
| 4 | 端末の Chrome で `http://localhost:4010/<パス>` を開くと応答が見える（アプリを通さずに経路だけを確認） | 未・要実機確認 |

### 4-2. アプリから

| # | 確認すること | 確認状況 |
|---|---|---|
| 5 | ブラウザ（`npm run dev`）の画面から Prism に届く | 未 |
| 6 | 実機の debug ビルドから届く（Prism の画面に要求のログが出る） | 未・要実機確認 |
| 7 | `chrome://inspect` で WebView の Network を見ると、CapacitorHttp 経由の要求として見える（または見えない）か | 未・要実機確認 |
| 8 | `Prefer: code=500` で、アプリのエラー表示が出る | 未 |
| 9 | Prism を止めた状態で、アプリが「接続できない」ことを分かる形で表示する | 未 |
| 10 | USB を抜き差ししたあと、`adb reverse` をやり直せば復帰する | 未・要実機確認 |

### 4-3. 本番に持ち込まないこと

| # | 確認すること | 確認状況 |
|---|---|---|
| 11 | release ビルドの APK に `network_security_config` が入っていない（`aapt2 dump xmltree` や Android Studio の APK Analyzer で確認） | 未 |
| 12 | release ビルドの `VITE_API_BASE_URL` が https の本番 URL になっている | 未 |
| 13 | release ビルドで http の URL を呼ぶと失敗する（平文が禁止されたままである） | 未・要実機確認 |

### 4-4. Vite

| # | 確認すること | 確認状況 |
|---|---|---|
| 14 | `npm run dev` が `http://127.0.0.1:5173/` で起動し、ポートが使用中ならエラーで止まる | 未 |
| 15 | 画面で `import.meta.env.VITE_API_BASE_URL` が、dev では Prism の URL、`npm run build` では本番の URL になる（ビルド結果の JS を検索して確かめる） | 未 |
| 16 | `npm run build:dev` で作った APK が Prism に届く | 未・要実機確認 |
| 17 | ライブリロード（`-l`）で、画面の変更が実機にすぐ反映され、API も Prism に届く | 未・要実機確認 |

## 5. 実機で確かめるまで分からないこと（要検証）

| 項目 | 分からない理由 | うまくいかなかったときの代わり |
|---|---|---|
| CapacitorHttp を有効にしたとき、debug の network security config だけで http が通るか | Capacitor の `server.cleartext` 設定との関係を、まだ実機で確認していない | `capacitor.config.ts` の `server.cleartext: true` を、debug ビルドのときだけ付ける |
| CapacitorHttp を使わない場合、WebView の `fetch` が `http://localhost` を許すか | Chromium は localhost を「安全な相手」として例外扱いすることがあるが、WebView の版や設定で違う | `android.allowMixedContent: true`（debug のときだけ） |
| CapacitorHttp で困ること（ファイルのアップロード、ストリーミング、Cookie） | ネイティブで送るため、ブラウザの `fetch` と細かい振る舞いが違う | その API だけ、プラグインを通さない形で呼ぶ |
| Prism を WSL で動かした場合 | WSL2 の localhost 転送に頼るため | Windows 側で動かす（方針どおり） |
| ライブリロードの http の画面が、debug の network security config で表示できるか | WebView が画面を読み込むときに、この設定がどう効くかを実機で確かめていない | `capacitor.config.ts` の `server.cleartext: true` を一時的に付ける |

## 6. 使わない案と理由

| 案 | 使わない理由 |
|---|---|
| PC の LAN の IP（`192.168.x.x:4010`）に直接つなぐ | Wi-Fi と同じネットワークが必要。Prism を `0.0.0.0` で公開し、ファイアウォールも開ける必要がある |
| エミュレータ用の `10.0.2.2` | USB の実機では使えない（エミュレータ専用のアドレス） |
| Prism を https にする | 証明書を端末に信頼させる手間が大きい。開発中のモックには見合わない |
| `androidScheme: 'http'` | 2 章のとおり、保存データの扱いが変わる |
