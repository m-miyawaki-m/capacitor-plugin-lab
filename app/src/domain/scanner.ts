// アプリの中で使うスキャナーの型と、画面側が依存する「口」（ポート）。
// 画面と store はこのファイルだけを見る。Capacitor やプラグインのことは知らない。

/** 読み取りに使うカメラ。builtin = 端末のカメラ、external = 外部接続の BLE カメラ */
export type ScannerSource = 'builtin' | 'external'

export const SCANNER_SOURCES: readonly ScannerSource[] = ['builtin', 'external']

export type ScannerState = 'idle' | 'scanning' | 'stopped'

/** 外部カメラの接続状態 */
export type ConnectionState = 'disconnected' | 'connecting' | 'connected'

export interface ScanItem {
  id: number
  value: string
  format: string
  scannedAt: Date
  source: ScannerSource
  /** 外部カメラのときだけ */
  deviceId?: string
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

/** 見つかった外部カメラ */
export interface ExternalDevice {
  id: string
  name: string
  /** 電波の強さ（dBm） */
  rssi: number
}

export interface ConnectionChange {
  state: ConnectionState
  deviceId: string
  /** 切断のときだけ。requested = 自分で切った、linkLost = 電波が切れた */
  reason?: 'requested' | 'linkLost'
}

/** カメラごとのライセンスキー */
export type LicenseKeys = Record<ScannerSource, string>

export interface ScannerPort {
  /** 指定したカメラの SDK を初期化し、バージョンを返す */
  initialize(source: ScannerSource, licenseKey: string): Promise<{ sdkVersion: string }>
  /** そのカメラに必要な許可（端末カメラはカメラ、外部カメラは Bluetooth）を確認し、必要ならダイアログを出す。許可されたら true */
  ensurePermission(source: ScannerSource): Promise<boolean>
  /** 指定したカメラで読み取りを始める。もう一方が読み取り中なら、ネイティブ側で先に止まる。失敗時は ScannerError の形で reject する */
  start(source: ScannerSource, options: ScanOptions): Promise<void>
  /** どちらのカメラでも読み取りを止める */
  stop(): Promise<void>
  onResult(cb: (item: ScanItemInput) => void): void
  onError(cb: (e: ScannerError) => void): void
  onStateChange(cb: (s: ScannerState, source: ScannerSource) => void): void

  // ---- 外部カメラだけ ----
  startDiscovery(): Promise<void>
  stopDiscovery(): Promise<void>
  /** つなぎに行く。つながったかどうかは onConnectionChange で届く */
  connect(deviceId: string): Promise<void>
  disconnect(): Promise<void>
  onDeviceFound(cb: (d: ExternalDevice) => void): void
  onDiscoveryFinish(cb: () => void): void
  onConnectionChange(cb: (c: ConnectionChange) => void): void

  dispose(): Promise<void>
}

export const isScannerError = (e: unknown): e is ScannerError =>
  typeof e === 'object' &&
  e !== null &&
  typeof (e as ScannerError).code === 'string' &&
  typeof (e as ScannerError).message === 'string'
