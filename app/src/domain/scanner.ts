// アプリの中で使うスキャナーの型と、画面側が依存する「口」（ポート）。
// 画面と store はこのファイルだけを見る。Capacitor やプラグインのことは知らない。

export type ScannerState = 'idle' | 'scanning' | 'stopped'

export interface ScanItem {
  id: number
  value: string
  format: string
  scannedAt: Date
}

export type ScanItemInput = Omit<ScanItem, 'id'>

export interface ScannerError {
  code: string
  message: string
}

export interface ScanOptions {
  intervalMs: number
  errorRate: number
}

export interface ScannerPort {
  /** SDK を初期化し、バージョンを返す */
  initialize(licenseKey: string): Promise<{ sdkVersion: string }>
  /** カメラの許可を確認し、必要ならダイアログを出す。許可されたら true */
  ensurePermission(): Promise<boolean>
  /** 失敗時は ScannerError の形で reject する */
  start(options: ScanOptions): Promise<void>
  stop(): Promise<void>
  onResult(cb: (item: ScanItemInput) => void): void
  onError(cb: (e: ScannerError) => void): void
  onStateChange(cb: (s: ScannerState) => void): void
  dispose(): Promise<void>
}

export const isScannerError = (e: unknown): e is ScannerError =>
  typeof e === 'object' &&
  e !== null &&
  typeof (e as ScannerError).code === 'string' &&
  typeof (e as ScannerError).message === 'string'
