# 12. Activity → Plugin 移行 マッピング表・動作確認票

## 概要

- メーカー SDK のサンプル Activity（カメラ SDK・付属機器 SDK）を、ExternalReader プラグインに載せ換えたときの **クラス → クラス**、**メソッド → メソッド** の対応表と、その動作確認票です。
- 記入用の Excel は [migration/activity-to-plugin-mapping.xlsx](migration/activity-to-plugin-mapping.xlsx) です（結果・確認日・確認者・備考を記入、表紙で集計）。この Markdown は同じ内容の閲覧用で、結果の欄は省いています。
- 移行元の列は、サンプルによくある「Activity に全部書く」形を、空実装 SDK（`CameraSdk` / `DeviceSdk`）のメソッド名で書いたものです。実際のサンプルと名前が違う行は読み替えてください。
- 書き方の説明は [11](11-android-sample-to-plugin.md)、エラーコードは [03](03-detailed-design.md)、イベントは [06](06-capacitor-events.md) を見てください。

## 1. クラス対応（C-xx）


### 画面・入口

| No | 区分 | 移行元クラス（サンプル） | 移行元での役目 | 移行先クラス（Java） | 移行先ファイル | JS 側の対応 | 移行のポイント | 確認観点 | 参照資料 |
|---|---|---|---|---|---|---|---|---|---|
| C-01 | 入口 | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK）<br>extends AppCompatActivity | SDK の生成・ボタン処理・結果表示を全部持つ | ExternalReaderPlugin extends Plugin<br>@CapacitorPlugin(name="ExternalReader") | android/app/.../externalreader/ExternalReaderPlugin.java | ExternalReaderPlugin.ts（型） | 2 つのサンプル Activity を 1 つの Plugin にまとめる。SDK のクラスは import しない（アダプター経由） | JS から ExternalReader.getSdkInfo() が呼べ、"not implemented" にならない | docs/11 1-0, 1-1 |
| C-02 | 入口 | AndroidManifest.xml の &lt;activity&gt;（LAUNCHER） | アプリの起動点 | MainActivity extends BridgeActivity | android/app/.../MainActivity.java | ― | registerPlugin(ExternalReaderPlugin.class) を super.onCreate() より前に書く | 起動して WebView（Vue）が表示される | docs/11 1-1 |
| C-03 | 画面 | res/layout/activity_main.xml（Button / TextView / ListView） | 画面の部品 | （Java 側なし） | src/pages/ReaderPage.vue | ReaderPage.vue | setContentView / findViewById は持ってこない。表示は Vue | サンプルと同じ操作（開始・停止・機器検索・接続）が画面から行える | docs/11 1-3 |
| C-04 | 状態 | Activity のフィールド（isScanning、接続中の機器など） | 画面と SDK の状態 | CameraSdkAdapter.reading<br>DeviceSdkAdapter.reading / connectedDeviceId | camera/、device/ | src/stores/reader.ts（画面の状態） | 状態の正はアダプター。画面はイベント（readStateChange / connectionChange）で追う | 画面の表示と、実際の読み取り・接続状態が食い違わない | docs/03 |

### SDK の呼び出し・コールバック

| No | 区分 | 移行元クラス（サンプル） | 移行元での役目 | 移行先クラス（Java） | 移行先ファイル | JS 側の対応 | 移行のポイント | 確認観点 | 参照資料 |
|---|---|---|---|---|---|---|---|---|---|
| C-05 | SDK 呼び出し | サンプル MainActivity（カメラ SDK） の中の CameraSdk の呼び出しと匿名 CameraSdk.ScanCallback | カメラ SDK を直接呼ぶ | CameraSdkAdapter implements ReaderAdapter | camera/CameraSdkAdapter.java | ― | SDK の言葉 → プラグインの言葉への変換はアダプターとマッパーだけで行う | カメラ SDK の開始・停止・結果・エラーがすべてアダプター経由で届く | docs/04 |
| C-06 | SDK 呼び出し | サンプル MainActivity（付属機器 SDK） の中の DeviceSdk の呼び出しと匿名 DiscoveryCallback / ConnectionCallback / DataCallback | 付属機器 SDK を直接呼ぶ | DeviceSdkAdapter implements ReaderAdapter | device/DeviceSdkAdapter.java | ― | 検索・接続・読み取り・切断をまとめて持つ | 付属機器 SDK の各操作がアダプター経由で届く | docs/04 |
| C-07 | 共通の形 | （なし） | ― | ReaderAdapter（interface） | externalreader/ReaderAdapter.java | ― | 2 つの SDK に共通の操作（initialize / startRead / stopRead / isReading / close） | ―（C-05、C-06 で確認） | docs/03 |
| C-08 | 通知 | Activity 自身（コールバックの中で直接 TextView を書く） | 結果を画面に出す | ReaderListener（Plugin が実装） | externalreader/ReaderListener.java | addListener(...) | アダプター → Plugin → notifyListeners の経路 | SDK のコールバックがすべて JS のイベントに届く | docs/06 |
| C-09 | 通知 | （なし。コールバックを直接書く） | ― | ReaderCallback&lt;T&gt; | externalreader/ReaderCallback.java | Promise の resolve / reject | 1 回で終わる非同期の結果（findDevices / connect） | ―（M 表の findDevices / connect で確認） | docs/03 |

### データ・エラー

| No | 区分 | 移行元クラス（サンプル） | 移行元での役目 | 移行先クラス（Java） | 移行先ファイル | JS 側の対応 | 移行のポイント | 確認観点 | 参照資料 |
|---|---|---|---|---|---|---|---|---|---|
| C-10 | データ | CameraSdk.ScanData（getText / getSymbology / getTimestampMillis） | 読み取り結果 | ReadResult（CameraSdkMapper.toReadResult） | externalreader/ReadResult.java | ReadResult.ts | value / format / readAt（ISO 8601）/ source=camera。int のコード種別は文字列に | QR・EAN13・CODE128・その他で format が qr / ean13 / code128 / unknown になる | docs/03 |
| C-11 | データ | DeviceSdk.Payload（getBarcode / getCodeType / getReceivedAt） | 読み取り結果 | ReadResult（DeviceSdkMapper.toReadResult） | externalreader/ReadResult.java | ReadResult.ts | source=device、deviceId を付ける。DATAMATRIX も扱う | format が qr / ean13 / code128 / datamatrix / unknown、deviceId が接続中の機器 | docs/03 |
| C-12 | データ | DeviceSdk.Peripheral（getAddress / getName / getRssi） | 見つかった機器 | DeviceInfo（DeviceSdkMapper.toDeviceInfo） | externalreader/DeviceInfo.java | DeviceInfo.ts | address → deviceId に名前を変える | findDevices の結果に deviceId / name / rssi が入る | docs/03 |
| C-13 | データ | CameraSdk.getVersion() / DeviceSdk.getVersion() を TextView に表示 | SDK のバージョン | SdkInfo | externalreader/SdkInfo.java | SdkInfo.ts | { camera, device } の 2 つをまとめて返す | getSdkInfo() で 2 つのバージョンが返る | docs/03 |
| C-14 | データ | isScanning の切り替え・ボタンの有効無効 | 読み取り状態 | ReadStateChange | externalreader/ReadStateChange.java | ReadStateChange.ts | state = reading / stopped を source 付きでイベント通知 | 開始・停止・裏に回ったときに readStateChange が届く | docs/06 |
| C-15 | データ | ConnectionCallback.onConnected / onDisconnected | 接続状態 | ConnectionChange | externalreader/ConnectionChange.java | ConnectionChange.ts | state = connected / disconnected、reason = requested / linkLost | 接続・切断・電波切れで connectionChange が届く | docs/06 |
| C-16 | エラー | CameraSdk.CameraSdkException / DeviceSdk.DeviceSdkException（int のエラーコード） | すぐ分かる失敗 | ReaderException（文字列のコード） | externalreader/ReaderException.java | ReaderException.ts | call.reject(message, code)。JS は e.code で分ける | 各エラーで JS の e.code が表の値になる（M 表のエラー行） | docs/03 |
| C-17 | エラー | ScanCallback.onScanError / DataCallback.onDataError → Toast | 読み取り中の一時的な失敗 | ReadError | externalreader/ReadError.java | ReadError.ts | TIMEOUT / ERROR_READ → E_READ_FAILED、ほかは E_SDK_ERROR。読み取りは止めない | readError イベントが届き、読み取りは続く | docs/06 |
| C-18 | 定数 | "camera" / "device" の文字列、どちらの SDK かのフラグ | SDK の選択 | ReaderSource | externalreader/ReaderSource.java | ReaderSource.ts | JS から source で SDK を選ぶ | source に camera / device 以外 → E_INVALID_SOURCE | docs/03 |

### JS 側（サンプルには無いもの）

| No | 区分 | 移行元クラス（サンプル） | 移行元での役目 | 移行先クラス（Java） | 移行先ファイル | JS 側の対応 | 移行のポイント | 確認観点 | 参照資料 |
|---|---|---|---|---|---|---|---|---|---|
| C-19 | JS | （なし） | ― | ― | src/externalreader/index.ts | registerPlugin('ExternalReader') | 名前は Java の @CapacitorPlugin(name) と同じ | Android で Java 実装、ブラウザで Web 実装が使われる | docs/11 7 |
| C-20 | JS | （なし） | ― | ― | src/externalreader/ExternalReaderWeb.ts | ExternalReaderWeb | ブラウザ（npm run dev）用。Java の空実装と同じ動き | ブラウザでも画面の操作が一通り動く | docs/05 |

## 2. メソッド対応・確認手順（M-xx）


### ライフサイクル

| No | 区分 | 移行元クラス（サンプル） | 移行元メソッド・コード | 移行先クラス | 移行先メソッド | JS からの呼び方・イベント | 移行のポイント | 確認手順 | 期待結果 |
|---|---|---|---|---|---|---|---|---|---|
| M-01 | ライフサイクル | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK） | onCreate(): setContentView(R.layout.activity_main) | （なし） | ― | ― | 画面は ReaderPage.vue。持ってこない | アプリを起動する | ReaderPage が表示される。ネイティブのレイアウトは出ない |
| M-02 | ライフサイクル | サンプル MainActivity（カメラ SDK） | onCreate(): sdk = new CameraSdk(this) | ExternalReaderPlugin | load(): camera = new CameraSdkAdapter(getContext(), this) | ― | this → getContext()。load() は 1 回だけ | 起動後、getSdkInfo() を呼ぶ | resolve で camera にカメラ SDK のバージョンが入る |
| M-03 | ライフサイクル | サンプル MainActivity（付属機器 SDK） | onCreate(): sdk = new DeviceSdk(this) | ExternalReaderPlugin | load(): device = new DeviceSdkAdapter(getContext(), this) | ― | 同上 | 起動後、getSdkInfo() を呼ぶ | resolve で device に付属機器 SDK のバージョンが入る |
| M-04 | ライフサイクル | （なし） | AndroidManifest に Activity を書く | MainActivity | onCreate(): registerPlugin(ExternalReaderPlugin.class) → super.onCreate() | ― | super より前に登録 | 起動後、JS から任意のメソッドを呼ぶ | "ExternalReader plugin is not implemented on android" が出ない |
| M-05 | ライフサイクル | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK） | onPause(): sdk.stopScan() / sdk.stopTrigger() | ExternalReaderPlugin | handleOnPause(): 全アダプターの stopRead() | readStateChange | 付属機器の接続は切らない | 読み取り中にホームボタンで裏に回す | readStateChange（stopped）が届く。connectionChange は届かない（接続を保つ） |
| M-06 | ライフサイクル | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK） | onResume(): sdk.startScan(...)（再開） | ExternalReaderPlugin | （実装しない） | startRead() | 自動では再開しない。再開は画面が startRead を呼ぶ | M-05 のあと前面に戻す | 読み取りは止まったまま。画面の状態も「停止」 |
| M-07 | ライフサイクル | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK） | onDestroy(): sdk.stopScan() / sdk.disconnect() | ExternalReaderPlugin | handleOnDestroy(): 全アダプターの close() | ― | カメラは停止、付属機器は停止＋切断 | 接続・読み取り中にアプリを終了（タスク一覧から消す） | 付属機器側で切断される（機器の表示・LED などで確認） |
| M-08 | ライフサイクル | サンプル MainActivity（カメラ SDK） | onConfigurationChanged / 回転で Activity 作り直し | ExternalReaderPlugin | （なし。Plugin は作り直されない） | ― | getActivity() をフィールドに持たない | 読み取り中に端末を回転する | 読み取りが続く。アプリが落ちない |

### SDK の初期化・情報

| No | 区分 | 移行元クラス（サンプル） | 移行元メソッド・コード | 移行先クラス | 移行先メソッド | JS からの呼び方・イベント | 移行のポイント | 確認手順 | 期待結果 |
|---|---|---|---|---|---|---|---|---|---|
| M-09 | 初期化 | サンプル MainActivity（カメラ SDK） | sdk.init(licenseKey) | ExternalReaderPlugin | initialize(call) → CameraSdkAdapter.initialize → CameraSdk.init | initialize({ source: 'camera', licenseKey }) | 失敗しうるので load() ではなく PluginMethod | 正しいキーで呼ぶ | resolve する |
| M-10 | 初期化 | サンプル MainActivity（カメラ SDK） | sdk.init(不正なキー) → CameraSdkException(ERROR_LICENSE) | ExternalReaderPlugin | initialize(call) → reject | initialize(...) | CameraSdkMapper.toReaderException | 不正なキーで呼ぶ | reject、e.code = E_LICENSE_INVALID |
| M-11 | 初期化 | サンプル MainActivity（付属機器 SDK） | sdk.init(licenseKey) | ExternalReaderPlugin | initialize(call) → DeviceSdkAdapter.initialize → DeviceSdk.init | initialize({ source: 'device', licenseKey }) |  | 正しいキー／不正なキーで呼ぶ | 正：resolve。不正：e.code = E_LICENSE_INVALID |
| M-12 | 初期化 | （なし） | ― | ExternalReaderPlugin | adapterFor(source) | initialize({ source: 'xxx', ... }) | source の検査 | source に camera / device 以外を渡す | reject、e.code = E_INVALID_SOURCE |
| M-13 | 情報 | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK） | textView.setText(sdk.getVersion()) | ExternalReaderPlugin | getSdkInfo(call) | getSdkInfo() | initialize 前でも呼べる | 初期化前に呼ぶ | { camera, device } が返る |

### 権限

| No | 区分 | 移行元クラス（サンプル） | 移行元メソッド・コード | 移行先クラス | 移行先メソッド | JS からの呼び方・イベント | 移行のポイント | 確認手順 | 期待結果 |
|---|---|---|---|---|---|---|---|---|---|
| M-14 | 権限 | サンプル MainActivity（カメラ SDK） | checkSelfPermission(CAMERA) | ExternalReaderPlugin | requirePermission("camera") → getPermissionState | checkPermissions() | @Permission(alias="camera") | 権限なしで startRead({ source: 'camera' }) | reject、e.code = PERMISSION_DENIED。SDK は呼ばれない |
| M-15 | 権限 | サンプル MainActivity（カメラ SDK） | requestPermissions(...) / onRequestPermissionsResult(...) | ExternalReaderPlugin | Plugin 標準の requestPermissions（自分では書かない） | requestPermissions({ permissions: ['camera'] }) | onRequestPermissionsResult は使わない | 許可ダイアログで「許可」／「許可しない」 | 結果の camera が granted ／ denied |
| M-16 | 権限 | サンプル MainActivity（付属機器 SDK） | checkSelfPermission(BLUETOOTH_SCAN, BLUETOOTH_CONNECT) | ExternalReaderPlugin | requirePermission("bluetooth") | checkPermissions() / requestPermissions({ permissions: ['bluetooth'] }) | 2 つとも許可で granted | 権限なしで findDevices / connect / startRead(device) | reject、e.code = PERMISSION_DENIED |

### カメラの読み取り

| No | 区分 | 移行元クラス（サンプル） | 移行元メソッド・コード | 移行先クラス | 移行先メソッド | JS からの呼び方・イベント | 移行のポイント | 確認手順 | 期待結果 |
|---|---|---|---|---|---|---|---|---|---|
| M-17 | 読み取り | サンプル MainActivity（カメラ SDK） | 開始ボタン onClick → sdk.startScan(callback) | ExternalReaderPlugin | startRead(call) → CameraSdkAdapter.startRead → CameraSdk.startScan | startRead({ source: 'camera' }) | resolve は「始めた」時点。結果はイベント | 初期化・許可済みで呼ぶ | resolve。readStateChange（camera / reading）が届く |
| M-18 | 読み取り | サンプル MainActivity（カメラ SDK） | ScanCallback.onScanned(data) → runOnUiThread(() -&gt; textView.setText(...)) | ExternalReaderPlugin | onReadResult → notifyListeners("readResult") | addListener('readResult', ...) | CameraSdkMapper.toReadResult。runOnUiThread は要らない | QR / EAN13 / CODE128 を読む | readResult の value・format（qr/ean13/code128）・readAt・source=camera が正しい |
| M-19 | 読み取り | サンプル MainActivity（カメラ SDK） | ScanCallback.onScanError(code, msg) → Toast | ExternalReaderPlugin | onReadError → notifyListeners("readError") | addListener('readError', ...) | ERROR_TIMEOUT → E_READ_FAILED、他 → E_SDK_ERROR | 読めないものを映し続ける（タイムアウト） | readError（E_READ_FAILED）が届き、読み取りは続く |
| M-20 | 読み取り | サンプル MainActivity（カメラ SDK） | 停止ボタン onClick → sdk.stopScan() | ExternalReaderPlugin | stopRead(call) → 全アダプターの stopRead() | stopRead() | 読み取っていなければ何もしない | 読み取り中に呼ぶ／停止中に呼ぶ | 中：resolve＋readStateChange（stopped）。停止中：resolve のみ |
| M-21 | 読み取り | サンプル MainActivity（カメラ SDK） | 二重に startScan → CameraSdkException(ERROR_BUSY) | ExternalReaderPlugin | startRead(call) → reject | startRead({ source: 'camera' }) | アダプターが先に検査 | 読み取り中にもう一度 startRead | reject、e.code = E_ALREADY_READING |
| M-22 | 読み取り | サンプル MainActivity（カメラ SDK） | init 前に startScan → ERROR_NOT_INITIALIZED | ExternalReaderPlugin | startRead(call) → reject | startRead({ source: 'camera' }) |  | initialize せずに startRead | reject、e.code = E_NOT_INITIALIZED |

### 付属機器の検索・接続

| No | 区分 | 移行元クラス（サンプル） | 移行元メソッド・コード | 移行先クラス | 移行先メソッド | JS からの呼び方・イベント | 移行のポイント | 確認手順 | 期待結果 |
|---|---|---|---|---|---|---|---|---|---|
| M-23 | 検索 | サンプル MainActivity（付属機器 SDK） | 検索ボタン → sdk.discover(DiscoveryCallback)：onFound で ListView に追加、onFinished で終了 | ExternalReaderPlugin | findDevices(call) → DeviceSdkAdapter.findDevices（ReaderCallback） | findDevices() | 1 台ずつではなく、終わったらまとめて resolve | 機器の電源を入れて呼ぶ／0 台で呼ぶ | { devices: [{ deviceId, name, rssi }] }。0 台なら空配列 |
| M-24 | 接続 | サンプル MainActivity（付属機器 SDK） | 一覧タップ → sdk.connect(address, ConnectionCallback) | ExternalReaderPlugin | connect(call) → DeviceSdkAdapter.connect | connect({ deviceId }) | onConnected で resolve | 見つかった deviceId で呼ぶ | resolve。connectionChange（connected, deviceId）が届く |
| M-25 | 接続 | サンプル MainActivity（付属機器 SDK） | （サンプルでは画面で防いでいる） | ExternalReaderPlugin | connect(call) → reject | connect({ deviceId }) | 引数・状態の検査 | deviceId なし／接続中にもう一度 | E_INVALID_ARGUMENT ／ E_ALREADY_CONNECTED |
| M-26 | 接続 | サンプル MainActivity（付属機器 SDK） | 接続中に onDisconnected → つながらなかった | ExternalReaderPlugin | connect(call) → reject | connect({ deviceId }) | pendingConnect 中の切断は失敗扱い | 存在しない／電源の切れた機器につなぐ | reject、e.code = E_DEVICE_NOT_FOUND |
| M-27 | 接続 | サンプル MainActivity（付属機器 SDK） | ConnectionCallback.onDisconnected(address, reason) | ExternalReaderPlugin | onConnectionChange → notifyListeners("connectionChange") | addListener('connectionChange', ...) | 読み取り中なら先に stopped を通知 | 接続・読み取り中に機器の電源を切る | readStateChange（stopped）→ connectionChange（disconnected, reason=linkLost）の順 |
| M-28 | 接続 | サンプル MainActivity（付属機器 SDK） | 切断ボタン → sdk.disconnect() | ExternalReaderPlugin | disconnect(call) → DeviceSdkAdapter.disconnect | disconnect() | 読み取り中なら先に止める。未接続なら何もしない | 接続中に呼ぶ | resolve。connectionChange（disconnected, reason=requested） |

### 付属機器の読み取り

| No | 区分 | 移行元クラス（サンプル） | 移行元メソッド・コード | 移行先クラス | 移行先メソッド | JS からの呼び方・イベント | 移行のポイント | 確認手順 | 期待結果 |
|---|---|---|---|---|---|---|---|---|---|
| M-29 | 読み取り | サンプル MainActivity（付属機器 SDK） | トリガー開始 → sdk.startTrigger(DataCallback) | ExternalReaderPlugin | startRead(call) → DeviceSdkAdapter.startRead → DeviceSdk.startTrigger | startRead({ source: 'device' }) |  | 接続済みで呼ぶ | resolve。readStateChange（device / reading） |
| M-30 | 読み取り | サンプル MainActivity（付属機器 SDK） | （サンプルでは未接続時にボタンを無効化） | ExternalReaderPlugin | startRead(call) → reject | startRead({ source: 'device' }) |  | 未接続で呼ぶ | reject、e.code = E_NOT_CONNECTED |
| M-31 | 読み取り | サンプル MainActivity（付属機器 SDK） | DataCallback.onData(payload) → TextView | ExternalReaderPlugin | onReadResult → notifyListeners("readResult") | addListener('readResult', ...) | DeviceSdkMapper.toReadResult | 機器で読み取る | readResult の value・format・readAt・source=device・deviceId が正しい |
| M-32 | 読み取り | サンプル MainActivity（付属機器 SDK） | DataCallback.onDataError(code, msg) → Toast | ExternalReaderPlugin | onReadError → notifyListeners("readError") | addListener('readError', ...) | ERROR_READ → E_READ_FAILED、他 → E_SDK_ERROR | 読み取りエラーを起こす | readError が届き、読み取りは続く |
| M-33 | 読み取り | サンプル MainActivity（付属機器 SDK） | トリガー停止 → sdk.stopTrigger() | ExternalReaderPlugin | stopRead(call) | stopRead() | 接続は切らない | 読み取り中に呼ぶ | readStateChange（stopped）。connectionChange は届かない |

### スレッド・その他

| No | 区分 | 移行元クラス（サンプル） | 移行元メソッド・コード | 移行先クラス | 移行先メソッド | JS からの呼び方・イベント | 移行のポイント | 確認手順 | 期待結果 |
|---|---|---|---|---|---|---|---|---|---|
| M-34 | スレッド | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK） | runOnUiThread(() -&gt; textView.setText(...)) | ExternalReaderPlugin | notifyListeners(...)（どのスレッドからでも可） | ― | UI を Java から触らない | 連続して読み取る（数十回） | 落ちない（CalledFromWrongThreadException が出ない）。取りこぼしがない |
| M-35 | スレッド | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK） | onClick（メインスレッド）から SDK を呼ぶ | ExternalReaderPlugin | @PluginMethod（CapacitorPlugins スレッド）から SDK を呼ぶ | ― | SDK が「メインスレッドで呼ぶこと」と定めていれば executeOnMainThread で包む | SDK の説明書でスレッドの決まりを確認し、実機で M-17・M-29 を行う | SDK がスレッドの警告・例外を出さない |
| M-36 | その他 | サンプル MainActivity（カメラ SDK）<br>サンプル MainActivity（付属機器 SDK） | Toast / AlertDialog | ExternalReaderPlugin | （使わない） | 画面で表示 | メッセージは Vue で出す | エラー時の表示を確認 | Vue の画面にメッセージが出る。ネイティブの Toast は出ない |

## 3. シナリオ確認（S-xx）

| No | シナリオ | 手順 | 期待結果 | 関連する確認 No |
|---|---|---|---|---|
| S-01 | カメラの通し | 1. 起動 2. addListener 3. initialize(camera) 4. requestPermissions(camera) 5. startRead(camera) 6. QR を読む 7. stopRead | 各段で resolve。readResult が 1 回以上届く。最後に stopped | M-02, M-09, M-15, M-17, M-18, M-20 |
| S-02 | 付属機器の通し | 1. initialize(device) 2. requestPermissions(bluetooth) 3. findDevices 4. connect 5. startRead(device) 6. 読む 7. stopRead 8. disconnect | connected → reading → readResult → stopped → disconnected(requested) | M-11, M-16, M-23, M-24, M-29, M-31, M-33, M-28 |
| S-03 | SDK の切り替え（サンプルに無い動き） | camera で読み取り中に startRead({ source: 'device' }) | camera の stopped が先に届き、そのあと device の reading。同時に 2 つ読まない | M-17, M-29 |
| S-04 | 権限を拒否してから許可 | 1. requestPermissions で拒否 2. startRead → PERMISSION_DENIED 3. 設定アプリで許可 4. startRead | 2 で reject、4 で resolve | M-14, M-15 |
| S-05 | 裏に回して戻る | 読み取り中（camera / device 両方で）にホーム → 戻る → startRead | 裏で stopped。戻っても自動再開しない。startRead で再開できる。device の接続は保たれる | M-05, M-06 |
| S-06 | 画面回転 | 読み取り中に回転 | 読み取りが続き、画面の状態も保たれる | M-08 |
| S-07 | WebView の再読み込み | 接続・読み取り中に WebView を再読み込み（開発時の live reload など） | load() は再度呼ばれない。画面は addListener をやり直し、stopRead / getSdkInfo などで状態を取り直せる | M-02 |
| S-08 | 電波切れ | device で読み取り中に機器の電源を切る | stopped → disconnected(linkLost) の順。再度 findDevices → connect できる | M-27 |
| S-09 | アプリ終了 | 接続中にタスク一覧からアプリを消す | 機器側で切断される | M-07 |
| S-10 | ブラウザで動かす | npm run dev で S-01、S-02 の操作をする | ExternalReaderWeb が使われ、空実装と同じ動きでエラーなく一通り動く | C-20 |
| S-11 | 連続読み取りの負荷 | 30 秒以上連続で読み取る | 落ちない。readResult の取りこぼし・重複がない。画面が固まらない | M-34 |
