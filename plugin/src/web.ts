import { WebPlugin } from '@capacitor/core';

import type {
  ConnectionInfo,
  ConnectionStateName,
  DeviceFoundEvent,
  DisconnectReason,
  InitializeOptions,
  MockScannerPlugin,
  PermissionStatus,
  ScanFormat,
  ScannerErrorCode,
  ScannerSource,
  ScanResultEvent,
  SdkInfo,
  StartScanOptions,
} from './definitions';

const MIN_INTERVAL_MS = 100;
const DEFAULT_INTERVAL_MS = 1000;
const DEFAULT_ERROR_RATE = 0.1;
const DEFAULT_LINK_LOSS_RATE = 0;
/** 「見つかる」「つながる」までの時間（ネイティブのダミー SDK と同じ） */
export const STEP_MS = 300;

const BUILTIN_FORMATS: ScanFormat[] = ['qr', 'ean13', 'code128'];
const EXTERNAL_FORMATS: ScanFormat[] = ['qr', 'ean13', 'code128', 'datamatrix'];
const ALNUM = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';
const DIGITS = '0123456789';
const LICENSE_PREFIX: Record<ScannerSource, string> = { builtin: 'MOCK-', external: 'BLE-' };

/** 周りにある（ことにする）外部カメラ。ネイティブのダミー SDK と同じ。 */
export const NEARBY_DEVICES: DeviceFoundEvent[] = [
  { deviceId: 'AA:BB:CC:00:00:01', name: 'Mock BLE Camera 01', rssi: -48 },
  { deviceId: 'AA:BB:CC:00:00:02', name: 'Mock BLE Camera 02', rssi: -63 },
  { deviceId: 'AA:BB:CC:00:00:03', name: 'Mock BLE Camera 03', rssi: -77 },
];

/** ネイティブの `call.reject(message, code)` と同じ形のエラーを作る。 */
const scannerError = (code: ScannerErrorCode, message: string): Error & { code: ScannerErrorCode } =>
  Object.assign(new Error(message), { code });

const randomChars = (alphabet: string, length: number): string =>
  Array.from({ length }, () => alphabet[Math.floor(Math.random() * alphabet.length)]).join('');

const isSource = (s: unknown): s is ScannerSource => s === 'builtin' || s === 'external';

/**
 * ブラウザ（vite dev）用のダミー実装。
 * ネイティブと同じイベントを setInterval / setTimeout で流し、PC だけで画面を作り込めるようにする。
 * ネイティブの ScannerSession と同じく、読み取るカメラは常に 1 つ。
 */
export class MockScannerWeb extends WebPlugin implements MockScannerPlugin {
  private initialized: Record<ScannerSource, boolean> = { builtin: false, external: false };
  private scanTimer: ReturnType<typeof setInterval> | null = null;
  private activeSource: ScannerSource | null = null;

  private discoveryTimer: ReturnType<typeof setInterval> | null = null;
  private connectTimer: ReturnType<typeof setTimeout> | null = null;
  private connection: ConnectionStateName = 'disconnected';
  private connectedDeviceId: string | null = null;

  async getSdkInfo(): Promise<SdkInfo> {
    return { builtin: { version: '1.0.0-web' }, external: { version: '2.0.0-web' } };
  }

  async initialize(options: InitializeOptions): Promise<void> {
    const source = this.requireSource(options?.source);
    if (!options?.licenseKey?.startsWith(LICENSE_PREFIX[source])) {
      throw scannerError('E_LICENSE_INVALID', 'ライセンスキーが不正です');
    }
    this.initialized[source] = true;
  }

  async startScan(options: StartScanOptions): Promise<void> {
    const source = this.requireSource(options?.source);
    this.requireInitialized(source);
    if (this.activeSource === source) {
      throw scannerError('E_ALREADY_SCANNING', 'すでに読み取り中です');
    }
    const intervalMs = options.intervalMs ?? DEFAULT_INTERVAL_MS;
    const errorRate = options.errorRate ?? DEFAULT_ERROR_RATE;
    const linkLossRate = options.linkLossRate ?? DEFAULT_LINK_LOSS_RATE;
    if (
      !(intervalMs >= MIN_INTERVAL_MS) ||
      !(errorRate >= 0 && errorRate <= 1) ||
      !(linkLossRate >= 0 && linkLossRate <= 1)
    ) {
      throw scannerError(
        'E_INVALID_ARGUMENT',
        `intervalMs は ${MIN_INTERVAL_MS} 以上、errorRate と linkLossRate は 0〜1 にしてください`,
      );
    }
    if (source === 'external' && this.connection !== 'connected') {
      throw scannerError('E_NOT_CONNECTED', 'カメラにつながっていません');
    }

    // もう一方のカメラが読み取り中なら先に止める（同時には使わない）
    this.endScan();

    this.activeSource = source;
    this.notifyListeners('scanStateChange', { source, state: 'scanning' });
    this.scanTimer = setInterval(() => {
      if (source === 'external' && Math.random() < linkLossRate) {
        this.dropConnection('linkLost');
        return;
      }
      if (Math.random() < errorRate) {
        this.notifyListeners('scanError', {
          source,
          code: 'E_SENSOR_TIMEOUT',
          message: '一時的に読み取れませんでした',
        });
        return;
      }
      this.notifyListeners('scanResult', this.nextResult(source));
    }, intervalMs);
  }

  async stopScan(): Promise<void> {
    this.endScan();
  }

  async startDiscovery(): Promise<void> {
    this.requireInitialized('external');
    this.endDiscovery();
    let index = 0;
    this.discoveryTimer = setInterval(() => {
      if (index < NEARBY_DEVICES.length) {
        this.notifyListeners('deviceFound', { ...NEARBY_DEVICES[index++] });
      } else {
        this.endDiscovery();
      }
    }, STEP_MS);
  }

  async stopDiscovery(): Promise<void> {
    this.endDiscovery();
  }

  async connect(options: { deviceId: string }): Promise<void> {
    this.requireInitialized('external');
    const deviceId = options?.deviceId;
    if (!deviceId) {
      throw scannerError('E_INVALID_ARGUMENT', 'deviceId を指定してください');
    }
    if (this.connection !== 'disconnected') {
      throw scannerError('E_ALREADY_CONNECTED', `すでに接続しています: ${this.connectedDeviceId}`);
    }
    if (!NEARBY_DEVICES.some((d) => d.deviceId === deviceId)) {
      throw scannerError('E_DEVICE_NOT_FOUND', `カメラが見つかりません: ${deviceId}`);
    }
    this.connectedDeviceId = deviceId;
    this.setConnection('connecting');
    this.connectTimer = setTimeout(() => {
      this.connectTimer = null;
      this.setConnection('connected');
    }, STEP_MS);
  }

  async disconnect(): Promise<void> {
    if (this.connection === 'disconnected') {
      return;
    }
    this.dropConnection('requested');
  }

  async getConnection(): Promise<ConnectionInfo> {
    return this.connectedDeviceId
      ? { state: this.connection, deviceId: this.connectedDeviceId }
      : { state: this.connection };
  }

  async checkPermissions(): Promise<PermissionStatus> {
    return { camera: 'granted', bluetooth: 'granted' };
  }

  async requestPermissions(): Promise<PermissionStatus> {
    return { camera: 'granted', bluetooth: 'granted' };
  }

  // ---- 内部 ---------------------------------------------------------------

  private requireSource(source: unknown): ScannerSource {
    if (!isSource(source)) {
      throw scannerError('E_INVALID_SOURCE', `source は builtin か external を指定してください: ${String(source)}`);
    }
    return source;
  }

  private requireInitialized(source: ScannerSource): void {
    if (!this.initialized[source]) {
      throw scannerError('E_NOT_INITIALIZED', 'SDK が初期化されていません');
    }
  }

  private endScan(): void {
    if (this.scanTimer === null || this.activeSource === null) {
      return;
    }
    clearInterval(this.scanTimer);
    const source = this.activeSource;
    this.scanTimer = null;
    this.activeSource = null;
    this.notifyListeners('scanStateChange', { source, state: 'stopped' });
  }

  private endDiscovery(): void {
    if (this.discoveryTimer === null) {
      return;
    }
    clearInterval(this.discoveryTimer);
    this.discoveryTimer = null;
    this.notifyListeners('discoveryFinish', {});
  }

  private setConnection(state: ConnectionStateName, reason?: DisconnectReason): void {
    this.connection = state;
    const deviceId = this.connectedDeviceId ?? '';
    this.notifyListeners('connectionStateChange', reason ? { state, deviceId, reason } : { state, deviceId });
  }

  private dropConnection(reason: DisconnectReason): void {
    if (this.activeSource === 'external') {
      this.endScan();
    }
    if (this.connectTimer !== null) {
      clearTimeout(this.connectTimer);
      this.connectTimer = null;
    }
    this.setConnection('disconnected', reason);
    this.connectedDeviceId = null;
  }

  private nextResult(source: ScannerSource): ScanResultEvent {
    const formats = source === 'builtin' ? BUILTIN_FORMATS : EXTERNAL_FORMATS;
    const format = formats[Math.floor(Math.random() * formats.length)];
    const value =
      format === 'qr'
        ? (source === 'external' ? 'EXT-' : '') + randomChars(ALNUM, 8)
        : format === 'ean13'
          ? randomChars(DIGITS, 13)
          : format === 'code128'
            ? `${source === 'external' ? 'BLE' : 'LAB'}-${randomChars(DIGITS, 6)}`
            : `DM${randomChars(ALNUM, 10)}`;
    const result: ScanResultEvent = { value, format, scannedAt: new Date().toISOString(), source };
    if (source === 'external' && this.connectedDeviceId) {
      result.deviceId = this.connectedDeviceId;
    }
    return result;
  }
}
