import type { PermissionState, PluginListenerHandle } from '@capacitor/core';

/** JS に出す形式名。SDK 固有の enum 名（QR_CODE など）はここに出さない。 */
export type ScanFormat = 'qr' | 'ean13' | 'code128';

export type ScannerStateName = 'idle' | 'scanning' | 'stopped';

/**
 * 失敗時に reject されるエラーの code。
 * ネイティブ側の `call.reject(message, code)` と同じ値を使う。
 */
export type ScannerErrorCode =
  | 'E_LICENSE_INVALID'
  | 'E_NOT_INITIALIZED'
  | 'E_ALREADY_SCANNING'
  | 'E_INVALID_ARGUMENT'
  | 'PERMISSION_DENIED';

export interface ScanResultEvent {
  value: string;
  format: ScanFormat;
  /** ISO 8601（UTC） */
  scannedAt: string;
}

export interface ScanErrorEvent {
  /** 読み取り中の一時的なエラー。例: E_SENSOR_TIMEOUT */
  code: string;
  message: string;
}

export interface ScanStateChangeEvent {
  state: ScannerStateName;
}

export interface StartScanOptions {
  /** 結果を出す間隔（ミリ秒、100 以上）。既定 1000 */
  intervalMs?: number;
  /** 1 回ごとにエラーを出す確率（0〜1）。既定 0.1 */
  errorRate?: number;
}

export interface PermissionStatus {
  camera: PermissionState;
}

export interface MockScannerPlugin {
  getSdkInfo(): Promise<{ version: string }>;
  initialize(options: { licenseKey: string }): Promise<void>;
  /** カメラ権限がないときは PERMISSION_DENIED で reject する */
  startScan(options?: StartScanOptions): Promise<void>;
  stopScan(): Promise<void>;
  checkPermissions(): Promise<PermissionStatus>;
  requestPermissions(): Promise<PermissionStatus>;
  addListener(eventName: 'scanResult', listenerFunc: (event: ScanResultEvent) => void): Promise<PluginListenerHandle>;
  addListener(eventName: 'scanError', listenerFunc: (event: ScanErrorEvent) => void): Promise<PluginListenerHandle>;
  addListener(
    eventName: 'scanStateChange',
    listenerFunc: (event: ScanStateChangeEvent) => void,
  ): Promise<PluginListenerHandle>;
  removeAllListeners(): Promise<void>;
}
