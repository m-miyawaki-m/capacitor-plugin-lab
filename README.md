# capacitor-plugin-lab

ネイティブ SDK（Java）を **自作の Capacitor 8 プラグイン** で包み、**Vue 3 + Vuetify 4** の画面に、読み取り結果をイベントとして流し続けて表示する学習用リポジトリです。

実際のカメラ SDK の代わりに、一定間隔で乱数のバーコード値を出すダミー SDK を使います。実物の SDK が届いたときに、差し替える場所がはっきりしていることをゴールにしています。

カメラは 2 種類です。**端末カメラ**（adapter1）と、**外部接続の BLE カメラ**（adapter2。探す・接続・切断がある）を、1 つのプラグインの中で切り替えて使います（同時には使いません。[12-two-camera-sdks.md](docs/12-two-camera-sdks.md)）。

```
capacitor-plugin-lab/
├─ sdk/          ダミー SDK・端末カメラ用（純粋な Java → mock-scanner-sdk.jar）
├─ sdk-ble/      ダミー SDK・外部 BLE カメラ用（純粋な Java → mock-ble-camera-sdk.jar）
├─ sdk-aar/      同じ SDK を aar としてビルド（メーカー提供の aar の代役）
├─ vendor-maven/ aar を置いたローカルの Maven リポジトリ
├─ plugin/       Capacitor プラグイン capacitor-mock-scanner（TS + Android/Java。jar / aar を切り替え可能）
├─ app/          Vue3 + Vuetify4 + Pinia のアプリ（Android）
└─ docs/         学習資料
```

```
画面 → Pinia store → ScannerPort → Capacitor アダプター ═ Bridge ═ MockScannerPlugin → ScannerSession ─┬ BuiltinScannerAdapter（adapter1）→ MockScannerSdk
                                                                                          └ BleScannerAdapter（adapter2）    → MockBleCameraSdk
```

## ドキュメント

1. [アーキテクチャと層構造](docs/01-architecture.md)
2. [データの流れ（シーケンス図）](docs/02-data-flow.md)
3. [Capacitor でネイティブから JS へ値を届ける方法の比較](docs/03-capacitor-events.md)
4. [実物の SDK に差し替える手順](docs/04-replace-sdk.md)
5. [ビルドと実行（Windows・USB 実機）](docs/05-build-and-run.md)
6. [プラグインの呼び出し方（最小の例）](docs/06-usage.md)
7. [自作の jar とメーカーの aar の違い（実際に切り替える）](docs/07-jar-and-aar.md)
8. **[人が順に確かめるためのガイド（懸念点・ビルドの注意・VSCode と Android Studio の比較）](docs/08-step-by-step-guide.md)** ← まずはここから
9. [USB の実機アプリと PC の Prism モックをつなぐ（方針と設定・設計段階）](docs/09-prism-mock-connection.md)
10. [本番のアプリを作るときの工程別 TODO](docs/10-implementation-todo.md)
11. [Android アプリのロガーの考え方（Timber・標準 API・Vue 側の比較・調査段階）](docs/11-logging-approach.md)
12. [2 つのカメラ SDK（端末カメラ・外部 BLE カメラ）を 1 つのプラグインで扱う](docs/12-two-camera-sdks.md)
13. [アーキテクチャの考え方（版・WebView・物理層・UI 層・外部連携）](docs/13-architecture-principles.md)
14. [テストの手法（6 段のテスト・偽物の使い分け・実機の確認手順）](docs/14-testing-strategy.md)
15. [シーケンス図集（2 つのカメラ版：起動・読み取り・接続・切り替え・電波切れ・ライフサイクル・失敗時）](docs/15-sequence-diagrams.md)
16. [詳細設計書（クラス仕様・JS との約束・状態遷移・スレッドと排他・Javadoc との分担）](docs/16-detailed-design.md)

設計書と実装計画: [docs/superpowers/](docs/superpowers/)

## 最短の起動手順（Windows / PowerShell）

```powershell
cd sdk;    .\gradlew.bat copyJarToPlugin; cd ..
cd plugin; npm install; npm run build; cd ..
cd app;    copy .env.example .env; npm install
npm run dev                      # ブラウザで確認
npm run build; npx cap sync android
npx cap run android              # USB 接続した実機で確認
```

## Android Studio で開くフォルダー

`settings.gradle` を持つ Gradle プロジェクトが 5 つありますが、**Android Studio で開くのは `app/android` だけ**です（`cd app; npx cap open android`）。プラグインの Java（`plugin/android`）は、そこに `:capacitor-mock-scanner` モジュールとして読み込まれます。

| フォルダー | 役割 | Android Studio で開く？ |
|---|---|---|
| `app/android` | アプリ本体（実機に入れる APK） | **開く（これだけ）** |
| `plugin/android` | プラグインの Java | 開かない（`app/android` を開くと一緒に出る） |
| `sdk/` | 端末カメラ用ダミー SDK → jar | 開かない（SDK を直すときだけ `gradlew` で使う） |
| `sdk-ble/` | BLE カメラ用ダミー SDK → jar | 同上 |
| `sdk-aar/` | 同じ SDK を aar にする（メーカー aar の代役） | 同上 |

詳しくは [05-build-and-run.md](docs/05-build-and-run.md#android-studio-で開くフォルダー) を見てください。

## 版

Capacitor 8.7.1 / compileSdk・targetSdk 36 / minSdk 33（Android 13 以上） / JDK 21 / Node 22 / Vue 3.5 / Vuetify 4.3 / Pinia 4.1
