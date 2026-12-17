// Java: externalreader/ExternalReaderPlugin.java
// メソッド名・引数のキー名・イベント名は Java と同じ。どちらかを変えたら、もう一方も同時に変える。
import type { PermissionState, PluginListenerHandle } from '@capacitor/core'
import type { ConnectionChange } from './ConnectionChange'
import type { DeviceInfo } from './DeviceInfo'
import type { ReadError } from './ReadError'
import type { ReadResult } from './ReadResult'
import type { ReadStateChange } from './ReadStateChange'
import type { ReaderSource } from './ReaderSource'
import type { SdkInfo } from './SdkInfo'

/** 権限の名前（Java の `@Permission(alias = ...)`）。 */
export type ReaderPermission = 'camera' | 'bluetooth'

/** 権限の状態。 */
export interface PermissionStatus {
  /** カメラ用 SDK が使う（Android の CAMERA） */
  camera: PermissionState
  /** 付属機器用 SDK が使う（Android の BLUETOOTH_SCAN と BLUETOOTH_CONNECT） */
  bluetooth: PermissionState
}

/**
 * カメラ用 SDK と付属機器用 SDK を 1 つにまとめた Capacitor プラグイン。
 *
 * 呼ぶ順番（カメラ）:
 * 1. `addListener('readResult', ...)` など（先に登録しておく）
 * 2. `initialize({ source: 'camera', licenseKey })`
 * 3. `requestPermissions({ permissions: ['camera'] })`
 * 4. `startRead({ source: 'camera' })` → `readResult` が届く
 * 5. `stopRead()`
 *
 * 呼ぶ順番（付属機器）:
 * 1. `addListener(...)`（`connectionChange` も）
 * 2. `initialize({ source: 'device', licenseKey })`
 * 3. `requestPermissions({ permissions: ['bluetooth'] })`
 * 4. `findDevices()` → 見つかった機器の一覧
 * 5. `connect({ deviceId })` → つながったら解決する
 * 6. `startRead({ source: 'device' })` → `readResult` が届く
 * 7. `stopRead()`、`disconnect()`
 */
export interface ExternalReaderPlugin {
  /** 2 つの SDK のバージョンを返す。`initialize()` の前でも呼べる。 */
  getSdkInfo(): Promise<SdkInfo>

  /**
   * 指定した SDK を、ライセンスキーを渡して初期化する。使う SDK ごとに 1 回呼ぶ。
   *
   * 失敗: `E_LICENSE_INVALID` / `E_INVALID_SOURCE`
   */
  initialize(options: { source: ReaderSource; licenseKey: string }): Promise<void>

  /**
   * 指定した SDK で読み取りを始める。もう一方が読み取り中なら、先に止める。
   * アプリが裏に回ると自動で止まる（`readStateChange` で `stopped` が届く）。
   *
   * 失敗: `PERMISSION_DENIED` / `E_NOT_INITIALIZED` / `E_ALREADY_READING` / `E_INVALID_SOURCE` / `E_NOT_CONNECTED`
   */
  startRead(options: { source: ReaderSource }): Promise<void>

  /** 読み取りを止める（どちらの SDK でも）。読み取っていなければ何もしない。付属機器の接続は切らない。 */
  stopRead(): Promise<void>

  /**
   * 付属機器を探し、探し終わったら一覧を返す。
   *
   * 失敗: `PERMISSION_DENIED` / `E_NOT_INITIALIZED`
   */
  findDevices(): Promise<{ devices: DeviceInfo[] }>

  /**
   * 付属機器につなぐ。つながったときに解決する。
   *
   * 失敗: `PERMISSION_DENIED` / `E_NOT_INITIALIZED` / `E_INVALID_ARGUMENT` / `E_ALREADY_CONNECTED` / `E_DEVICE_NOT_FOUND`
   */
  connect(options: { deviceId: string }): Promise<void>

  /** 付属機器との接続を切る。読み取り中なら先に止める。つながっていなければ何もしない。 */
  disconnect(): Promise<void>

  /** 権限の今の状態を返す（ダイアログは出さない）。 */
  checkPermissions(): Promise<PermissionStatus>

  /** 権限を求める。`permissions` を省略すると両方を求める。 */
  requestPermissions(options?: { permissions?: ReaderPermission[] }): Promise<PermissionStatus>

  /** 読み取り結果を受け取る。 */
  addListener(eventName: 'readResult', listener: (event: ReadResult) => void): Promise<PluginListenerHandle>
  /** 読み取り中の一時的なエラーを受け取る。読み取りは続く。 */
  addListener(eventName: 'readError', listener: (event: ReadError) => void): Promise<PluginListenerHandle>
  /** 読み取りの状態の変化を受け取る。 */
  addListener(eventName: 'readStateChange', listener: (event: ReadStateChange) => void): Promise<PluginListenerHandle>
  /** 付属機器の接続の変化を受け取る（電波が切れたときは `reason: 'linkLost'`）。 */
  addListener(eventName: 'connectionChange', listener: (event: ConnectionChange) => void): Promise<PluginListenerHandle>

  /** このプラグインのリスナーをすべて外す。 */
  removeAllListeners(): Promise<void>
}
