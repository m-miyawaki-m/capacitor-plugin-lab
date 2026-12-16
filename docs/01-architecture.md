# 01. アーキテクチャと層構造

> 2026-12-16 更新: 2 つのカメラ SDK（端末カメラ・外部 BLE カメラ）の構成に合わせて、全体図と責務の表を直しました。2 カメラにした理由は [12-two-camera-sdks.md](12-two-camera-sdks.md)、クラスごとの仕様は [16-detailed-design.md](16-detailed-design.md) を見てください。

このリポジトリは「ネイティブ SDK（Java）を Capacitor プラグインで包み、Vue の画面から使う」ための構成を、3 つのフォルダに分けて示しています。

## 全体図

```
capacitor-plugin-lab/
├─ sdk/          ダミー SDK（純粋な Java。ベンダーから届く jar の代役）
├─ sdk-aar/      同じソースを aar としてビルドする（メーカーの aar の代役）
├─ vendor-maven/ aar を置いたローカルの Maven リポジトリ（メーカーのリポジトリの代役）
├─ plugin/       Capacitor プラグイン（npm パッケージ capacitor-mock-scanner）
├─ app/          Vue3 + Vuetify4 のアプリ（Capacitor で Android に載せる）
└─ docs/         この資料
```

```
┌──────────────────────── app（TypeScript / Vue）────────────────────────┐
│ [pages/ScannerPage.vue] ─ props/emit ─ [components/*.vue]  … 見た目     │
│        │ useScannerStore()                                             │
│ [stores/scanner.ts]（Pinia）                                 … 状態      │
│        │ ScannerPort（domain/scanner.ts のインターフェース）            │
│ [infrastructure/capacitorScannerAdapter.ts]                  … 変換      │
└────────┼───────────────────────────────────────────────────────────────┘
         │ import { MockScanner } from 'capacitor-mock-scanner'
┌────────┼──────────────── plugin ───────────────────────────────────────┐
│ JS:  [definitions.ts]（契約） [index.ts]（registerPlugin） [web.ts]    │
│ ════════════════ Capacitor Bridge（JS ⇄ ネイティブの境界）════════════ │
│ Java: [MockScannerPlugin] … Capacitor との境界（PluginCall / notifyListeners）│
│        │ ScannerEvents（コールバックの口）                             │
│       [ScannerSession] … 読み取るカメラは常に 1 つ（排他）             │
│        ├ [BuiltinScannerAdapter] + [ScanResultMapper]（adapter1）      │
│        └ [BleScannerAdapter] + [BleResultMapper]（adapter2）           │
│          … SDK の型 ⇄ プラグインの型                                  │
└────────┼──────────────────────────┼────────────────────────────────────┘
         │ jar または aar           │ libs/mock-ble-camera-sdk.jar
┌────────┼──────── sdk ──────┐ ┌────┼──────── sdk-ble ─────────────────┐
│ [MockScannerSdk]            │ │ [MockBleCameraSdk]                    │
│ ScanListener で結果を流す   │ │ 探す・接続・TriggerListener で結果     │
└─────────────────────────────┘ └───────────────────────────────────────┘
```

依存の向きは常に **上から下の一方向** です。下の層は上の層を知りません。

- sdk は Capacitor も Android も知らない
- plugin の Java 側で Capacitor を知っているのは `MockScannerPlugin` だけ
- app の中でプラグインを import しているのは `capacitorScannerAdapter.ts` だけ

## 各層の責務

| 層 | ファイル | 責務 | 知らないこと |
|---|---|---|---|
| SDK | `sdk/.../MockScannerSdk.java` ほか | 読み取り結果を作って `ScanListener` に流す | Capacitor、Android、JS |
| プラグイン（境界） | `plugin/android/.../MockScannerPlugin.java` | JS からの呼び出しを受ける。権限の最終確認。イベントを JS に送る。onPause で停止 | SDK の型の細部 |
| プラグイン（排他） | `ScannerSession.java` | 2 つのアダプターをまとめ、「読み取るカメラは常に 1 つ」を守る | Capacitor、SDK |
| プラグイン（アダプター） | `BuiltinScannerAdapter.java`・`BleScannerAdapter.java` | それぞれの SDK の呼び方と、コールバックの受け方を知っている（共通の形は `ScannerSourceAdapter`） | Capacitor |
| プラグイン（変換） | `ScanResultMapper.java`・`BleResultMapper.java` | `BarcodeFormat.QR_CODE` / `Symbology.QR` → `"qr"` のような変換 | Capacitor、Android |
| プラグイン（契約） | `plugin/src/definitions.ts` | JS から見た API の形（メソッド、イベント名、型、エラーコード） | 実装 |
| プラグイン（Web） | `plugin/src/web.ts` | ブラウザ用のダミー実装 | ネイティブ |
| アプリ（ドメイン） | `app/src/domain/scanner.ts` | アプリ内の型と `ScannerPort` | Capacitor、プラグイン |
| アプリ（アダプター） | `app/src/infrastructure/capacitorScannerAdapter.ts` | `ScannerPort` をプラグインで実装する。文字列の時刻を `Date` に直す | 画面 |
| アプリ（組み立て） | `app/src/composition.ts` | どのポートの実装を使うかを決める | — |
| アプリ（状態） | `app/src/stores/scanner.ts` | 状態、入力チェック、結果の上限（100 件） | プラグイン |
| アプリ（画面） | `pages/`、`components/` | 表示と操作 | ポートの実装 |

## なぜ分けるのか

1. **SDK の差し替えを局所化する。** 実物の SDK が届いたとき、書き換えるのは、そのカメラのアダプターとマッパー（端末カメラなら `BuiltinScannerAdapter` と `ScanResultMapper`）と SDK の依存だけになります。JS の API と app は変わりません（[04-replace-sdk.md](04-replace-sdk.md)）。
2. **テストしやすくする。** Capacitor に依存しない層は、Android 端末なしで普通の JUnit や Vitest で確かめられます。
   - sdk: JUnit 5（18 件）
   - plugin の Java: JUnit 4（11 件。マッパーとアダプター）
   - plugin の Web 実装: Vitest（11 件）
   - app: Vitest（46 件。store は偽のポート、アダプターは偽のプラグインを使う。1 件は本物の Web 実装までつなぐ結合テスト）
3. **ブラウザだけで画面を作れる。** `web.ts` があるので、`npm run dev` で端末なしに画面を作り込めます。

## 「動いても失敗」とみなすこと

- 画面のコンポーネントがプラグインを直接呼んでいる。この状態だと SDK の差し替えが画面にまで波及します。
- SDK 固有の型や名前（`QR_CODE`、Java のクラス名）が JS 側にそのまま出ている。

確認方法の例: `git grep capacitor-mock-scanner app/src` の結果が `capacitorScannerAdapter.ts` だけであること。

## エラーの扱い

| 種類 | 例 | 届き方 | 読み取り |
|---|---|---|---|
| 呼び出しの失敗 | `E_LICENSE_INVALID` `E_NOT_INITIALIZED` `E_ALREADY_SCANNING` `E_INVALID_ARGUMENT` `PERMISSION_DENIED` | Promise の reject（`{ code, message }`） | 始まらない |
| 読み取り中の一時的なエラー | `E_SENSOR_TIMEOUT` | `scanError` イベント | **止まらない** |

読み取りが止まるのは、停止操作、アプリが裏に回ったとき（onPause）、権限がないときだけです。

## iOS の場合（参考）

今回は Android だけです。iOS に対応する場合は `plugin/ios/Sources/.../MockScannerPlugin.swift` に `CAPPlugin` を継承したクラスを書き、`notifyListeners` で同じイベント名を送ります。JS 側（definitions.ts）と app はそのまま使えます。
