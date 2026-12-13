import type { PermissionState, PluginListenerHandle } from '@capacitor/core';

/**
 * JS に出すバーコード形式の名前。
 *
 * SDK 固有の名前（Java の `BarcodeFormat.QR_CODE` など）はここに出さない。
 * 実物の SDK に差し替えても、この名前は変えない（Android 側の `ScanResultMapper` で変換する）。
 */
export type ScanFormat = 'qr' | 'ean13' | 'code128';

/**
 * スキャナーの状態。
 *
 * - `idle`: まだ一度も開始していない
 * - `scanning`: 読み取り中（結果が届き続ける）
 * - `stopped`: 停止した（`stopScan()`、またはアプリが裏に回ったとき）
 */
export type ScannerStateName = 'idle' | 'scanning' | 'stopped';

/**
 * メソッドが失敗したとき（Promise が reject されたとき）の `code`。
 * ネイティブ側の `call.reject(message, code)` と同じ値。
 *
 * - `E_LICENSE_INVALID`: ライセンスキーが空、または `MOCK-` で始まらない
 * - `E_NOT_INITIALIZED`: `initialize()` の前に `startScan()` を呼んだ
 * - `E_ALREADY_SCANNING`: 読み取り中に `startScan()` を呼んだ
 * - `E_INVALID_ARGUMENT`: `intervalMs` が 100 未満、または `errorRate` が 0〜1 の外
 * - `PERMISSION_DENIED`: カメラの権限がない（Android のみ）
 */
export type ScannerErrorCode =
  | 'E_LICENSE_INVALID'
  | 'E_NOT_INITIALIZED'
  | 'E_ALREADY_SCANNING'
  | 'E_INVALID_ARGUMENT'
  | 'PERMISSION_DENIED';

/** `scanResult` イベントで届く、1 回分の読み取り結果。 */
export interface ScanResultEvent {
  /** 読み取った値。例: `A8F3K2QZ`、`4901234567894`、`LAB-000123` */
  value: string;
  /** バーコードの形式 */
  format: ScanFormat;
  /** 読み取った時刻（ISO 8601、UTC）。例: `2026-12-13T00:00:00.123Z` */
  scannedAt: string;
}

/**
 * `scanError` イベントで届く、読み取り中の一時的なエラー。
 * このエラーが来ても読み取りは止まらない。
 */
export interface ScanErrorEvent {
  /** 例: `E_SENSOR_TIMEOUT` */
  code: string;
  /** 人が読むためのメッセージ */
  message: string;
}

/** `scanStateChange` イベントで届く、状態の変化。 */
export interface ScanStateChangeEvent {
  state: ScannerStateName;
}

/** `startScan()` のオプション。 */
export interface StartScanOptions {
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
}

/** カメラ権限の状態。 */
export interface PermissionStatus {
  /** `granted`（許可）/ `denied`（拒否）/ `prompt`（まだ聞いていない）など */
  camera: PermissionState;
}

/**
 * ダミーのバーコードスキャナー SDK を包む Capacitor プラグイン。
 *
 * 呼ぶ順番:
 * 1. `addListener()` で結果・エラー・状態のイベントを受け取る準備をする（先に登録しておく）
 * 2. `initialize()` でライセンスキーを渡す
 * 3. `checkPermissions()` / `requestPermissions()` でカメラ権限を確かめる
 * 4. `startScan()` で読み取りを始める（結果は `scanResult` イベントで届き続ける）
 * 5. `stopScan()` で止める
 * 6. 画面を閉じるときは `removeAllListeners()` で後片付けする
 *
 * @example
 * ```ts
 * import { MockScanner } from 'capacitor-mock-scanner';
 *
 * await MockScanner.addListener('scanResult', (r) => console.log(r.format, r.value));
 * await MockScanner.addListener('scanError', (e) => console.warn(e.code, e.message));
 * await MockScanner.initialize({ licenseKey: 'MOCK-LAB-0001' });
 * const perm = await MockScanner.requestPermissions();
 * if (perm.camera === 'granted') {
 *   await MockScanner.startScan({ intervalMs: 1000 });
 * }
 * // ...
 * await MockScanner.stopScan();
 * await MockScanner.removeAllListeners();
 * ```
 */
export interface MockScannerPlugin {
  /**
   * SDK のバージョンを返す。`initialize()` の前でも呼べる。
   *
   * Android では SDK のバージョン（例: `1.0.0`）、ブラウザでは `1.0.0-web` を返す。
   */
  getSdkInfo(): Promise<{ version: string }>;

  /**
   * ライセンスキーを渡して SDK を初期化する。`startScan()` の前に 1 回呼ぶ。
   *
   * キーは APK に埋め込まれるので秘密にはならない（パッケージ名との結び付きで守る前提）。
   *
   * 失敗: `E_LICENSE_INVALID`（キーが空、または `MOCK-` で始まらない）
   */
  initialize(options: { licenseKey: string }): Promise<void>;

  /**
   * 読み取りを始める。成功すると `scanStateChange`（`scanning`）が届き、
   * その後 `intervalMs` ごとに `scanResult`（ときどき `scanError`）が届き続ける。
   *
   * Android では、アプリが裏に回ると自動で止まる（`scanStateChange` で `stopped` が届く）。
   * 前面に戻っても自動では再開しない。
   *
   * 失敗:
   * `PERMISSION_DENIED`（カメラの権限がない。先に `requestPermissions()` を呼ぶ）/
   * `E_NOT_INITIALIZED`（`initialize()` をまだ呼んでいない）/
   * `E_ALREADY_SCANNING`（すでに読み取り中）/
   * `E_INVALID_ARGUMENT`（オプションの値が範囲外）
   */
  startScan(options?: StartScanOptions): Promise<void>;

  /**
   * 読み取りを止める。止まると `scanStateChange`（`stopped`）が届く。
   * 読み取っていないときに呼んでも何もしない（エラーにならない）。
   */
  stopScan(): Promise<void>;

  /** カメラ権限の現在の状態を返す。ダイアログは出さない。ブラウザでは常に `granted`。 */
  checkPermissions(): Promise<PermissionStatus>;

  /**
   * カメラ権限を求めるダイアログを出し、その結果を返す。すでに許可されていればダイアログは出ない。
   * Android で「今後表示しない」を選んで拒否された後は、ダイアログを出さずに `denied` を返す
   * （その場合は端末の設定アプリで許可してもらう）。
   */
  requestPermissions(): Promise<PermissionStatus>;

  /**
   * 読み取り結果を受け取る。`startScan()` の前に登録しておく。
   * 戻り値の `remove()` で、この登録だけを外せる。
   */
  addListener(eventName: 'scanResult', listenerFunc: (event: ScanResultEvent) => void): Promise<PluginListenerHandle>;

  /** 読み取り中の一時的なエラーを受け取る。エラーが来ても読み取りは続く。 */
  addListener(eventName: 'scanError', listenerFunc: (event: ScanErrorEvent) => void): Promise<PluginListenerHandle>;

  /** 状態の変化（`scanning` / `stopped`）を受け取る。アプリが裏に回って止まったときもここに届く。 */
  addListener(
    eventName: 'scanStateChange',
    listenerFunc: (event: ScanStateChangeEvent) => void,
  ): Promise<PluginListenerHandle>;

  /** このプラグインのリスナーをすべて外す。画面を閉じるときに呼ぶ。 */
  removeAllListeners(): Promise<void>;
}
