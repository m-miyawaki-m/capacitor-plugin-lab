# 07. 自作の jar と、メーカーの aar の違い（実際に切り替えて確かめる）

このリポジトリでは、同じダミー SDK を 2 つの形で用意しています。

| 形 | 置き場所 | 再現している状況 |
|---|---|---|
| jar | `plugin/android/libs/mock-scanner-sdk.jar`（`sdk/` でビルド） | 自分で作った、または素の jar をもらった |
| aar | `vendor-maven/`（`sdk-aar/` でビルドし、Maven リポジトリの形で公開） | メーカーが aar を Maven リポジトリで配っている |

Java のソースは同じです。違いは「Android ライブラリとして包まれているか」と「どう配られるか」です。

## 1. jar と aar の違い

| 項目 | jar | aar |
|---|---|---|
| 中身 | Java のクラス（`.class`）とリソースファイルだけ | `classes.jar` に加えて、`AndroidManifest.xml`、Android のリソース（`res/`）、ネイティブライブラリ（`jni/*.so`）、難読化の設定（`proguard.txt`）など |
| Android に依存できるか | できない（純粋な Java） | できる（`Context`、`View`、カメラの API などを使える）。**カメラ SDK はほぼ aar** |
| 権限 | 持てない | aar の AndroidManifest に書かれた権限が、**アプリに自動で合流する** |
| 依存ライブラリ | jar 単体には情報がない | aar 単体にもない。Maven で配られていれば POM / Gradle Module Metadata に書かれている |
| ライブラリ（プラグイン）から直接参照 | `implementation files('libs/x.jar')` でよい | `implementation files('libs/x.aar')` は **ビルドエラー**（下記） |

このリポジトリの aar には、違いを確かめるための目印が入っています。

- `AndroidManifest.xml` に `android.permission.VIBRATE`。aar に切り替えると、アプリの権限にこれが増える
- `META-INF/mock-scanner-sdk.properties` が `packaging=aar`。初期化のときに logcat へ `packaging aar` と出る
- `proguard.txt`（`consumer-rules.pro`）。アプリを難読化するとき、SDK のクラスを残す設定

## 2. 切り替え方

`plugin/android/build.gradle` で、Gradle のプロパティ `mockScannerSdk` を見て依存を切り替えています。

```groovy
if (mockScannerSdk == 'aar') {
    implementation 'com.example.mockscanner:mock-scanner-sdk:1.0.0'   // Maven の座標で参照
} else {
    implementation files('libs/mock-scanner-sdk.jar')                 // jar を直接参照
}
```

指定のしかたは次の 2 通りです。

```powershell
# その場だけ
cd app\android
.\gradlew.bat assembleDebug -PmockScannerSdk=aar

# ずっと aar にする: app/android/gradle.properties の最後の行の # を外す
#mockScannerSdk=aar   →   mockScannerSdk=aar
```

ビルドの出力に `[capacitor-mock-scanner] SDK = aar` と出れば、aar が使われています。

## 3. aar を使うときにアプリ側で必要な設定

aar を Maven の座標で参照すると、**アプリの Gradle も、その Maven リポジトリを知っている必要があります。** プラグインの `build.gradle` に書いたリポジトリは、アプリが依存を解決するときには使われないためです。

`app/android/build.gradle`:

```groovy
allprojects {
    repositories {
        google()
        mavenCentral()
        maven {
            name = 'vendor'
            url = uri("${rootDir}/../../vendor-maven")   // 実物ではメーカーが案内する URL
        }
    }
}
```

これがないと、アプリのビルドで次のエラーになります（実際に出たもの）。

```
Execution failed for task ':app:checkDebugAarMetadata'.
> Could not resolve all files for configuration ':app:debugRuntimeClasspath'.
   > Could not find com.example.mockscanner:mock-scanner-sdk:1.0.0.
     Searched in the following locations:
       - https://dl.google.com/dl/android/maven2/com/example/mockscanner/...
       - https://repo.maven.apache.org/maven2/com/example/mockscanner/...
```

`app/android/build.gradle` は `npx cap sync` で上書きされません（`cap add android` のときに 1 回作られるだけ）。そのため、ここに書いた設定は残ります。

## 4. やってはいけない形：aar をプラグインの libs に直接置く

一番思い付きやすいのは、jar と同じように `libs/` に置く方法です。しかしこれは失敗します。

```groovy
implementation files('libs/mock-scanner-sdk.aar')   // ×
```

実際に試すと、**プラグイン単体のビルドも、アプリのビルドも** 次のエラーで止まります。

```
Execution failed for task ':capacitor-mock-scanner:bundleDebugAar'.
> Error while evaluating property 'hasLocalAarDeps' of task ':capacitor-mock-scanner:bundleDebugAar'.
   > Direct local .aar file dependencies are not supported when building an AAR.
     The resulting AAR would be broken because the classes and Android resources from
     any local .aar file dependencies would not be packaged in the resulting AAR.
```

プラグイン自身も aar としてビルドされるため、「aar の中に aar をそのまま入れること」はできないからです。

## 5. メーカーの aar を組み込む方法（選び方）

| 方法 | やり方 | 向いている場面 | 注意 |
|---|---|---|---|
| **A. メーカーの Maven リポジトリ**（おすすめ） | プラグインで `implementation 'グループ:名前:版'`、アプリの `allprojects.repositories` にメーカーの URL | メーカーが Maven で配っている | 認証付きのリポジトリなら、ID とパスワードの置き場所（`~/.gradle/gradle.properties` など）を決める |
| **B. ローカルの Maven リポジトリ**（このリポジトリの方式） | aar をフォルダー（`vendor-maven/`）に Maven の形で置き、A と同じように参照する | aar ファイルだけ渡された | 依存ライブラリがあれば POM に書く必要がある。置き方は下記 |
| C. プラグインは `compileOnly`、本体はアプリに置く | プラグインは `compileOnly files('libs/x.aar')`、アプリの `app/libs/` に aar を置いて `implementation` | どうしても Maven の形にできない | アプリ側に置き忘れると、ビルドは通るのに実行時に `ClassNotFoundException` で落ちる |

### aar ファイルだけ渡されたときに、B の形にする手順

1. aar を受け取る（例: `vendor-scanner-2.3.0.aar`）
2. 依存しているライブラリを、メーカーのドキュメントで確かめる（例: `androidx.camera:camera-core:1.4.0`）
3. 次のどちらかで Maven の形にする
   - Gradle の `maven-publish` で公開する（このリポジトリの `sdk-aar/build.gradle` が例）
   - Maven の `mvn deploy:deploy-file -Dfile=vendor-scanner-2.3.0.aar -DpomFile=vendor-scanner-2.3.0.pom -Durl=file:///C:/path/to/vendor-maven` を使う（POM に依存を書いておく。`install:install-file` は既定では `~/.m2` に入るので、使うなら `-DlocalRepositoryPath` で `vendor-maven` を指定する）
4. `vendor-maven/グループのパス/名前/版/` に、aar と POM が並んでいることを確かめる
5. プラグインとアプリの両方から、リポジトリを参照する（2 章・3 章）

## 6. aar に切り替えたら確かめること

| 確かめること | 方法 | jar のとき | aar のとき |
|---|---|---|---|
| どちらが使われたか | ビルドの出力 | `SDK = jar` | `SDK = aar` |
| 権限の合流 | `aapt2 dump permissions app-debug.apk`、または Android Studio の「Merged Manifest」タブ | INTERNET、CAMERA | INTERNET、CAMERA、**VIBRATE** |

（どちらの場合も、androidx が追加する `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` も一覧に出ます。）
| SDK の目印 | `adb logcat -s System.out` | `packaging jar` | `packaging aar` |
| 動作 | 実機で開始・停止 | 同じ | 同じ（プラグインの Java も JS も変わらない） |

`aapt2` は `C:\Users\<ユーザー名>\AppData\Local\Android\Sdk\build-tools\<版>\aapt2.exe` にあります（`<版>` は入っている build-tools の版。このリポジトリの作成時は 36.1.0）。

## 7. 実物の aar でよくある追加の作業

| aar の特徴 | すること |
|---|---|
| 権限をたくさん宣言している | アプリで不要な権限は、アプリの AndroidManifest で `<uses-permission android:name="..." tools:node="remove" />` と書いて外す（`<manifest>` に `xmlns:tools="http://schemas.android.com/tools"` を足す必要がある） |
| `minSdk` がアプリより高い | ビルドエラーになる。アプリの `minSdkVersion`（`variables.gradle`）を上げるか、メーカーに相談する |
| ネイティブライブラリ（`.so`）を含む | 端末の CPU の種類（arm64-v8a など）に合ったものが入っているか確かめる。エミュレータ（x86_64）では動かないことがある |
| 難読化の設定が入っていない | アプリでリリースビルドを難読化すると、SDK のクラスが消えて落ちる。`proguard-rules.pro` に `-keep` を書く |
| AndroidX や Kotlin の版を指定している | アプリや Capacitor が使う版とぶつかることがある。Gradle の依存関係の一覧（`.\gradlew.bat :app:dependencies`）で確かめる |
