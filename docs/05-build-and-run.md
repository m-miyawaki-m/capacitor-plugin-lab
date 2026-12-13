# 05. ビルドと実行（Windows）

開発は Windows で行います。エディタは VSCode、Android Studio（Quail）はエミュレータや Logcat、SDK の管理に使います。コマンドは VSCode のターミナル（PowerShell）で実行します。

## 必要なもの

| もの | 版 | 確認コマンド |
|---|---|---|
| Node.js | 22 系（22.14 以上） | `node -v` |
| JDK | 21 | `java -version` |
| Android SDK | platform 36、build-tools 36.x、platform-tools | Android Studio の SDK Manager |
| 実機 | Android 13（API 33）以上、USB 接続 | `adb devices` |

`ANDROID_HOME` を設定していない場合は、Android の各プロジェクト（`plugin/android`、`app/android`、aar を作るなら `sdk-aar`）に `local.properties` を作ります（git には入れません）。

```properties
sdk.dir=C\:\\Users\\<ユーザー名>\\AppData\\Local\\Android\\Sdk
```

`adb` を PATH に通していない場合は、`C:\Users\<ユーザー名>\AppData\Local\Android\Sdk\platform-tools\adb.exe` を直接使います。

## 初回のセットアップ

```powershell
# 1. SDK（ダミー）をビルドし、jar を plugin/android/libs に置く
cd sdk
.\gradlew.bat test copyJarToPlugin
cd ..

# 1'. aar も試す場合: aar をビルドして vendor-maven に公開する（vendor-maven はコミット済みなので、SDK を変えたときだけ）
cd sdk-aar
.\gradlew.bat publishReleasePublicationToVendorRepository
cd ..

# 2. プラグインをビルド
cd plugin
npm install
npm test
npm run build
cd android
.\gradlew.bat test        # マッパーとアダプターの JUnit
cd ..\..

# 3. アプリ
cd app
copy .env.example .env
npm install
npm test
npm run build
npx cap sync android
```

## ブラウザで画面を作る

```powershell
cd app
npm run dev
```

`plugin/src/web.ts` のダミー実装が動き、1 秒ごとに結果が増えます。端末は不要です。

## USB 接続した実機で動かす

1. 端末の「開発者向けオプション」で **USB デバッグ** を有効にする（Wi-Fi デバッグは使わない）。
2. USB で接続し、端末に表示される「USB デバッグを許可しますか？」で許可する。
3. 端末が認識されているか確かめる。

   ```powershell
   adb devices
   # List of devices attached
   # XXXXXXXX    device      ← unauthorized のときは端末側で許可する
   ```

4. アプリを入れて起動する。

   ```powershell
   cd app
   npm run build
   npx cap sync android
   npx cap run android --target XXXXXXXX
   ```

   Android Studio から実行する場合は `npx cap open android` で `app/android` を開き、実行ボタンを押します。
5. ログを見る。SDK のログは `System.out` タグに `[MockScannerSdk]` 付きで出ます。

   ```powershell
   adb logcat -s System.out
   ```

### 確認すること

1. アプリバーに `SDK v1.0.0` と表示される
2. 「開始」でカメラ権限のダイアログが出る。許可すると結果が 1 秒ごとに増える
3. 拒否すると「許可を求める」ボタンとエラーが出る（「今後表示しない」で拒否した後は、端末の設定アプリで許可する）
4. ときどき `E_SENSOR_TIMEOUT` が表示されても、読み取りは続く
5. 読み取り中にホームへ戻り、アプリに戻ると状態が `STOPPED` になっている
6. Logcat に `[MockScannerSdk] scanned ...` が流れる

## 変更したときの再ビルドの順番

| 変えた場所 | やること |
|---|---|
| `sdk/`（jar を使うとき） | `sdk` で `.\gradlew.bat copyJarToPlugin` → `app` で `npx cap sync android` → 再実行 |
| `sdk/`（aar を使うとき） | `sdk-aar` で `.\gradlew.bat publishReleasePublicationToVendorRepository` → 再実行 |
| `plugin/android/`（Java） | `app` で再実行（Gradle がプラグインのモジュールを一緒にビルドする） |
| `plugin/src/`（TS） | `plugin` で `npm run build` → `app` で `npm run build` と `npx cap sync android` |
| `app/src/` | `npm run build` → `npx cap sync android`（`npx cap run android` は sync も行う） |

`app` は `"capacitor-mock-scanner": "file:../plugin"` でプラグインを参照しています。`npx cap sync` は実際のパス（`../../plugin/android`）を `app/android/capacitor.settings.gradle` に書き込みます。
