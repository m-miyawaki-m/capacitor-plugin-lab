import type { PermissionState, PluginListenerHandle } from '@capacitor/core';

/**
 * 読み取りに使うカメラ。
 *
 * - `builtin`: 端末のカメラ（ネイティブでは adapter1 = `BuiltinScannerAdapter`）
 * - `external`: 外部接続の BLE カメラ（ネイティブでは adapter2 = `BleScannerAdapter`）。先に `connect()` が必要
 *
 * 2 つのカメラを同時には使わない。別のカメラで `startScan()` すると、今のカメラは自動で止まる。
 */
export type ScannerSource = 'builtin' | 'external';

/**
 * JS に出すバーコード形式の名前。両方のカメラで同じ名前を使う。
 *
 * SDK 固有の名前（Java の `BarcodeFormat.QR_CODE`、`Symbology.DATA_MATRIX` など）はここに出さない。
 * 実物の SDK に差し替えても、この名前は変えない（Android 側の `ScanResultMapper` / `BleResultMapper` で変換する）。
 * `datamatrix` は外部カメラだけが返す。
 */
export type ScanFormat = 'qr' | 'ean13' | 'code128' | 'datamatrix';

/**
 * 読み取りの状態。
 *
 * - `idle`: まだ一度も開始していない
 * - `scanning`: 読み取り中（結果が届き続ける）
 * - `stopped`: 停止した（`stopScan()`、別のカメラで開始した、アプリが裏に回った、外部カメラが切れた）
 */
export type ScannerStateName = 'idle' | 'scanning' | 'stopped';

/** 外部カメラの接続状態。 */
export type ConnectionStateName = 'disconnected' | 'connecting' | 'connected';

/**
 * 切断の理由。
 *
 * - `requested`: `disconnect()` を呼んだ（またはアプリの終了）
 * - `linkLost`: 電波が届かなくなった・カメラの電源が切れた
 */
export type DisconnectReason = 'requested' | 'linkLost';

/**
 * メソッドが失敗したとき（Promise が reject されたとき）の `code`。
 * ネイティブ側の `call.reject(message, code)` と同じ値。2 つのカメラで同じ意味のものは同じコードにそろえる。
 *
 * - `E_LICENSE_INVALID`: ライセンスキーが不正（端末カメラは `MOCK-`、外部カメラは `BLE-` で始まる）
 * - `E_NOT_INITIALIZED`: その `source` の `initialize()` をまだ呼んでいない
 * - `E_ALREADY_SCANNING`: そのカメラはすでに読み取り中
 * - `E_INVALID_ARGUMENT`: オプションの値が範囲外、または `deviceId` が空
 * - `E_INVALID_SOURCE`: `source` が `builtin` / `external` 以外
 * - `E_NOT_CONNECTED`: 外部カメラにつながっていないのに `startScan({ source: 'external' })` を呼んだ
 * - `E_ALREADY_CONNECTED`: 外部カメラにつながっている（つなぎに行っている）のに `connect()` を呼んだ
 * - `E_DEVICE_NOT_FOUND`: `connect()` に渡した `deviceId` のカメラが見つからない
 * - `PERMISSION_DENIED`: 権限がない（端末カメラは `camera`、外部カメラは `bluetooth`。Android のみ）
 */
export type ScannerErrorCode =
  | 'E_LICENSE_INVALID'
  | 'E_NOT_INITIALIZED'
  | 'E_ALREADY_SCANNING'
  | 'E_INVALID_ARGUMENT'
  | 'E_INVALID_SOURCE'
  | 'E_NOT_CONNECTED'
  | 'E_ALREADY_CONNECTED'
  | 'E_DEVICE_NOT_FOUND'
  | 'PERMISSION_DENIED';

/** `scanResult` イベントで届く、1 回分の読み取り結果。両方のカメラで同じ形。 */
export interface ScanResultEvent {
  /** 読み取った値。例: `A8F3K2QZ`、`4901234567894`、`LAB-000123` */
  value: string;
  /** バーコードの形式 */
  format: ScanFormat;
  /** 読み取った時刻（ISO 8601、UTC）。例: `2026-12-13T00:00:00.123Z` */
  scannedAt: string;
  /** 読み取ったカメラ */
  source: ScannerSource;
  /** 外部カメラのときだけ。読み取ったカメラの `deviceId` */
  deviceId?: string;
}

/**
 * `scanError` イベントで届く、読み取り中の一時的なエラー。
 * このエラーが来ても読み取りは止まらない。
 */
export interface ScanErrorEvent {
  source: ScannerSource;
  /** 例: `E_SENSOR_TIMEOUT`（両方のカメラで同じコード） */
  code: string;
  /** 人が読むためのメッセージ */
  message: string;
}

/** `scanStateChange` イベントで届く、読み取りの状態の変化。 */
export interface ScanStateChangeEvent {
  source: ScannerSource;
  state: ScannerStateName;
}

/** `deviceFound` イベントで届く、見つかった外部カメラ。 */
export interface DeviceFoundEvent {
  /** `connect()` に渡す ID（BLE のアドレス）。例: `AA:BB:CC:00:00:01` */
  deviceId: string;
  /** カメラの名前 */
  name: string;
  /** 電波の強さ（dBm。0 に近いほど強い）。例: `-48` */
  rssi: number;
}

/** `connectionStateChange` イベントで届く、外部カメラの接続状態の変化。 */
export interface ConnectionStateChangeEvent {
  state: ConnectionStateName;
  deviceId: string;
  /** `disconnected` のときだけ */
  reason?: DisconnectReason;
}

/** `initialize()` のオプション。 */
export interface InitializeOptions {
  /** どちらのカメラの SDK を初期化するか */
  source: ScannerSource;
  /** その SDK のライセンスキー（SDK ごとに別） */
  licenseKey: string;
}

/** `startScan()` のオプション。 */
export interface StartScanOptions {
  /** どちらのカメラで読み取るか */
  source: ScannerSource;
  /**
   * 結果を出す間隔（ミリ秒）。100 以上。
   * @default 1000
   */
  intervalMs?: number;
  /**
   * 1 回ごとにエラー（`scanError`）を出す確率。0〜1。
   * 0 にするとエラーは出ない。異常系を試すためのダミー SDK 専用の設定。
   * @default 0.1
   */
  errorRate?: number;
  /**
   * 外部カメラだけ。1 回ごとに接続が切れる確率。0〜1。
   * 切れた場合の動きを試すためのダミー SDK 専用の設定。
   * @default 0
   */
  linkLossRate?: number;
}

/** SDK のバージョン。 */
export interface SdkInfo {
  builtin: { version: string };
  external: { version: string };
}

/** 外部カメラの今の接続。 */
export interface ConnectionInfo {
  state: ConnectionStateName;
  /** つながっている（つなぎに行っている）カメラ。ないときは省略 */
  deviceId?: string;
}

/** 権限の状態。 */
export interface PermissionStatus {
  /** 端末カメラ用。`granted`（許可）/ `denied`（拒否）/ `prompt`（まだ聞いていない）など */
  camera: PermissionState;
  /** 外部カメラ用（Android の `BLUETOOTH_SCAN` と `BLUETOOTH_CONNECT`） */
  bluetooth: PermissionState;
}

/** 権限の名前。`requestPermissions({ permissions: ['bluetooth'] })` のように使う。 */
export type ScannerPermissionType = 'camera' | 'bluetooth';

/**
 * 2 つのカメラ（端末カメラと外部接続の BLE カメラ）のダミー SDK を、1 つにまとめて包む Capacitor プラグイン。
 *
 * 呼ぶ順番（端末カメラ）:
 * 1. `addListener()` で結果・エラー・状態のイベントを受け取る準備をする（先に登録しておく）
 * 2. `initialize({ source: 'builtin', licenseKey })`
 * 3. `requestPermissions({ permissions: ['camera'] })`
 * 4. `startScan({ source: 'builtin' })` → `scanResult` が届き続ける
 * 5. `stopScan()`
 *
 * 呼ぶ順番（外部カメラ）:
 * 1. `addListener()`（`deviceFound`、`connectionStateChange` も）
 * 2. `initialize({ source: 'external', licenseKey })`
 * 3. `requestPermissions({ permissions: ['bluetooth'] })`
 * 4. `startDiscovery()` → `deviceFound` で見つかったカメラが届く
 * 5. `connect({ deviceId })` → `connectionStateChange`（`connected`）を待つ
 * 6. `startScan({ source: 'external' })` → `scanResult` が届き続ける
 * 7. `stopScan()`、`disconnect()`
 *
 * 画面を閉じるときは `removeAllListeners()` で後片付けする。
 *
 * @example
 * ```ts
 * import { MockScanner } from 'capacitor-mock-scanner';
 *
 * await MockScanner.addListener('scanResult', (r) => console.log(r.source, r.format, r.value));
 * await MockScanner.addListener('connectionStateChange', (c) => console.log(c.state, c.deviceId));
 * await MockScanner.initialize({ source: 'external', licenseKey: 'BLE-LAB-0001' });
 * const perm = await MockScanner.requestPermissions({ permissions: ['bluetooth'] });
 * if (perm.bluetooth === 'granted') {
 *   await MockScanner.connect({ deviceId: 'AA:BB:CC:00:00:01' });
 *   // connectionStateChange で connected が届いてから
 *   await MockScanner.startScan({ source: 'external' });
 * }
 * ```
 */
export interface MockScannerPlugin {
  /**
   * 2 つの SDK のバージョンを返す。`initialize()` の前でも呼べる。
   *
   * Android では SDK のバージョン（例: 端末カメラ `1.0.0`、外部カメラ `2.0.0`）、ブラウザでは末尾に `-web` が付く。
   */
  getSdkInfo(): Promise<SdkInfo>;

  /**
   * 指定したカメラの SDK を、ライセンスキーを渡して初期化する。使うカメラごとに 1 回呼ぶ。
   *
   * キーは APK に埋め込まれるので秘密にはならない（パッケージ名との結び付きで守る前提）。
   *
   * 失敗: `E_LICENSE_INVALID` / `E_INVALID_SOURCE`
   */
  initialize(options: InitializeOptions): Promise<void>;

  /**
   * 指定したカメラで読み取りを始める。成功すると `scanStateChange`（`scanning`）が届き、
   * その後 `intervalMs` ごとに `scanResult`（ときどき `scanError`）が届き続ける。
   *
   * もう一方のカメラが読み取り中なら、先にそちらを止める（`scanStateChange` で `stopped` が届く）。
   *
   * Android では、アプリが裏に回ると自動で止まる（`stopped` が届く）。前面に戻っても自動では再開しない。
   * 外部カメラは、接続が切れたときにも止まる。
   *
   * 失敗:
   * `PERMISSION_DENIED`（端末カメラは `camera`、外部カメラは `bluetooth` の権限がない）/
   * `E_NOT_INITIALIZED` / `E_ALREADY_SCANNING` / `E_INVALID_ARGUMENT` / `E_INVALID_SOURCE` /
   * `E_NOT_CONNECTED`（外部カメラにつながっていない）
   */
  startScan(options: StartScanOptions): Promise<void>;

  /**
   * 読み取りを止める（どちらのカメラでも）。止まると `scanStateChange`（`stopped`）が届く。
   * 読み取っていないときに呼んでも何もしない（エラーにならない）。外部カメラの接続は切らない。
   */
  stopScan(): Promise<void>;

  /**
   * 外部カメラを探し始める。見つかるたびに `deviceFound` が届き、探し終わると `discoveryFinish` が届く。
   * 探している途中に呼ぶと、最初から探し直す。
   *
   * 失敗: `PERMISSION_DENIED`（`bluetooth`）/ `E_NOT_INITIALIZED`（外部カメラの `initialize()` がまだ）
   */
  startDiscovery(): Promise<void>;

  /** 外部カメラを探すのをやめる。探していなければ何もしない。 */
  stopDiscovery(): Promise<void>;

  /**
   * 外部カメラにつなぎに行く。この Promise は「つなぎに行き始めた」ときに解決する。
   * つながったかどうかは `connectionStateChange`（`connecting` → `connected`）で届く。
   *
   * 失敗: `PERMISSION_DENIED`（`bluetooth`）/ `E_NOT_INITIALIZED` / `E_INVALID_ARGUMENT` /
   * `E_DEVICE_NOT_FOUND` / `E_ALREADY_CONNECTED`
   */
  connect(options: { deviceId: string }): Promise<void>;

  /**
   * 外部カメラとの接続を切る。読み取り中なら先に止める。
   * `connectionStateChange`（`disconnected`、`reason: 'requested'`）が届く。つながっていなければ何もしない。
   */
  disconnect(): Promise<void>;

  /** 外部カメラの今の接続状態を返す（WebView を読み込み直したときに画面を合わせるため）。 */
  getConnection(): Promise<ConnectionInfo>;

  /** 権限の現在の状態を返す。ダイアログは出さない。ブラウザでは常に `granted`。 */
  checkPermissions(): Promise<PermissionStatus>;

  /**
   * 権限を求めるダイアログを出し、その結果を返す。`permissions` を省略すると両方を求める。
   * すでに許可されていればダイアログは出ない。
   * Android で「今後表示しない」を選んで拒否された後は、ダイアログを出さずに `denied` を返す
   * （その場合は端末の設定アプリで許可してもらう）。
   */
  requestPermissions(options?: { permissions?: ScannerPermissionType[] }): Promise<PermissionStatus>;

  /**
   * 読み取り結果を受け取る。`startScan()` の前に登録しておく。
   * 戻り値の `remove()` で、この登録だけを外せる。
   */
  addListener(eventName: 'scanResult', listenerFunc: (event: ScanResultEvent) => void): Promise<PluginListenerHandle>;

  /** 読み取り中の一時的なエラーを受け取る。エラーが来ても読み取りは続く。 */
  addListener(eventName: 'scanError', listenerFunc: (event: ScanErrorEvent) => void): Promise<PluginListenerHandle>;

  /** 読み取りの状態の変化（`scanning` / `stopped`）を受け取る。アプリが裏に回って止まったときもここに届く。 */
  addListener(
    eventName: 'scanStateChange',
    listenerFunc: (event: ScanStateChangeEvent) => void,
  ): Promise<PluginListenerHandle>;

  /** 外部カメラを探しているあいだ、見つかったカメラを 1 台ずつ受け取る。 */
  addListener(eventName: 'deviceFound', listenerFunc: (event: DeviceFoundEvent) => void): Promise<PluginListenerHandle>;

  /** 外部カメラを探し終わった（時間切れ、または `stopDiscovery()`）ことを受け取る。 */
  addListener(eventName: 'discoveryFinish', listenerFunc: () => void): Promise<PluginListenerHandle>;

  /** 外部カメラの接続状態の変化を受け取る。電波が切れたときは `reason: 'linkLost'` で届く。 */
  addListener(
    eventName: 'connectionStateChange',
    listenerFunc: (event: ConnectionStateChangeEvent) => void,
  ): Promise<PluginListenerHandle>;

  /** このプラグインのリスナーをすべて外す。画面を閉じるときに呼ぶ。 */
  removeAllListeners(): Promise<void>;
}
