import { WebPlugin } from '@capacitor/core';

import type {
  MockScannerPlugin,
  PermissionStatus,
  ScanFormat,
  ScannerErrorCode,
  ScanResultEvent,
  StartScanOptions,
} from './definitions';

const MIN_INTERVAL_MS = 100;
const DEFAULT_INTERVAL_MS = 1000;
const DEFAULT_ERROR_RATE = 0.1;
const FORMATS: ScanFormat[] = ['qr', 'ean13', 'code128'];
const ALNUM = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';
const DIGITS = '0123456789';

/** ネイティブの `call.reject(message, code)` と同じ形のエラーを作る。 */
const scannerError = (code: ScannerErrorCode, message: string): Error & { code: ScannerErrorCode } =>
  Object.assign(new Error(message), { code });

const randomChars = (alphabet: string, length: number): string =>
  Array.from({ length }, () => alphabet[Math.floor(Math.random() * alphabet.length)]).join('');

/**
 * ブラウザ（vite dev）用のダミー実装。
 * ネイティブと同じイベントを setInterval で流し、PC だけで画面を作り込めるようにする。
 */
export class MockScannerWeb extends WebPlugin implements MockScannerPlugin {
  private initialized = false;
  private timer: ReturnType<typeof setInterval> | null = null;

  async getSdkInfo(): Promise<{ version: string }> {
    return { version: '1.0.0-web' };
  }

  async initialize(options: { licenseKey: string }): Promise<void> {
    if (!options?.licenseKey?.startsWith('MOCK-')) {
      throw scannerError('E_LICENSE_INVALID', 'ライセンスキーが不正です');
    }
    this.initialized = true;
  }

  async startScan(options: StartScanOptions = {}): Promise<void> {
    if (!this.initialized) {
      throw scannerError('E_NOT_INITIALIZED', 'SDK が初期化されていません');
    }
    if (this.timer !== null) {
      throw scannerError('E_ALREADY_SCANNING', 'すでに読み取り中です');
    }
    const intervalMs = options.intervalMs ?? DEFAULT_INTERVAL_MS;
    const errorRate = options.errorRate ?? DEFAULT_ERROR_RATE;
    if (!(intervalMs >= MIN_INTERVAL_MS) || !(errorRate >= 0 && errorRate <= 1)) {
      throw scannerError('E_INVALID_ARGUMENT', `intervalMs は ${MIN_INTERVAL_MS} 以上、errorRate は 0〜1 にしてください`);
    }

    this.notifyListeners('scanStateChange', { state: 'scanning' });
    this.timer = setInterval(() => {
      if (Math.random() < errorRate) {
        this.notifyListeners('scanError', { code: 'E_SENSOR_TIMEOUT', message: '一時的に読み取れませんでした' });
        return;
      }
      this.notifyListeners('scanResult', this.nextResult());
    }, intervalMs);
  }

  async stopScan(): Promise<void> {
    if (this.timer === null) {
      return;
    }
    clearInterval(this.timer);
    this.timer = null;
    this.notifyListeners('scanStateChange', { state: 'stopped' });
  }

  async checkPermissions(): Promise<PermissionStatus> {
    return { camera: 'granted' };
  }

  async requestPermissions(): Promise<PermissionStatus> {
    return { camera: 'granted' };
  }

  private nextResult(): ScanResultEvent {
    const format = FORMATS[Math.floor(Math.random() * FORMATS.length)];
    const value =
      format === 'qr' ? randomChars(ALNUM, 8) : format === 'ean13' ? randomChars(DIGITS, 13) : `LAB-${randomChars(DIGITS, 6)}`;
    return { value, format, scannedAt: new Date().toISOString() };
  }
}
