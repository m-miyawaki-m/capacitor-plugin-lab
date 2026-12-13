import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type { ScanResultEvent, ScanErrorEvent, ScanStateChangeEvent } from './definitions';
import { MockScannerWeb } from './web';

const VALID_KEY = 'MOCK-LAB-0001';

describe('MockScannerWeb（ブラウザ用ダミー実装）', () => {
  let plugin: MockScannerWeb;
  let results: ScanResultEvent[];
  let errors: ScanErrorEvent[];
  let states: ScanStateChangeEvent[];

  beforeEach(async () => {
    vi.useFakeTimers();
    plugin = new MockScannerWeb();
    results = [];
    errors = [];
    states = [];
    await plugin.addListener('scanResult', (r) => results.push(r));
    await plugin.addListener('scanError', (e) => errors.push(e));
    await plugin.addListener('scanStateChange', (s) => states.push(s));
  });

  afterEach(async () => {
    await plugin.stopScan();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  it('getSdkInfo は 1.0.0-web を返す', async () => {
    await expect(plugin.getSdkInfo()).resolves.toEqual({ version: '1.0.0-web' });
  });

  it('initialize は MOCK- で始まらないキーを E_LICENSE_INVALID で拒否する', async () => {
    await expect(plugin.initialize({ licenseKey: 'ABC' })).rejects.toMatchObject({ code: 'E_LICENSE_INVALID' });
    await expect(plugin.initialize({ licenseKey: '' })).rejects.toMatchObject({ code: 'E_LICENSE_INVALID' });
  });

  it('未初期化の startScan は E_NOT_INITIALIZED で拒否する', async () => {
    await expect(plugin.startScan()).rejects.toMatchObject({ code: 'E_NOT_INITIALIZED' });
    expect(states).toEqual([]);
  });

  it('startScan で scanning になり、errorRate 0 なら interval ごとに結果が 1 件届く', async () => {
    await plugin.initialize({ licenseKey: VALID_KEY });
    await plugin.startScan({ intervalMs: 1000, errorRate: 0 });
    expect(states).toEqual([{ state: 'scanning' }]);

    vi.advanceTimersByTime(1000);
    expect(results).toHaveLength(1);
    vi.advanceTimersByTime(1000);
    expect(results).toHaveLength(2);

    for (const r of results) {
      expect(['qr', 'ean13', 'code128']).toContain(r.format);
      expect(r.value.length).toBeGreaterThan(0);
      expect(new Date(r.scannedAt).toISOString()).toBe(r.scannedAt);
    }
    expect(errors).toEqual([]);
  });

  it('オプション省略時は intervalMs 1000、errorRate 0.1 が使われる', async () => {
    // 0.05 < 0.1 なのでエラーになる。既定の errorRate が 0 なら結果になってしまう。
    vi.spyOn(Math, 'random').mockReturnValue(0.05);
    await plugin.initialize({ licenseKey: VALID_KEY });
    await plugin.startScan();

    vi.advanceTimersByTime(999);
    expect(errors).toHaveLength(0);
    vi.advanceTimersByTime(1);
    expect(errors).toEqual([{ code: 'E_SENSOR_TIMEOUT', message: expect.any(String) }]);
    expect(results).toHaveLength(0);
  });

  it('intervalMs 50 は E_INVALID_ARGUMENT で拒否する', async () => {
    await plugin.initialize({ licenseKey: VALID_KEY });
    await expect(plugin.startScan({ intervalMs: 50 })).rejects.toMatchObject({ code: 'E_INVALID_ARGUMENT' });
    await expect(plugin.startScan({ errorRate: 2 })).rejects.toMatchObject({ code: 'E_INVALID_ARGUMENT' });
  });

  it('読み取り中の startScan は E_ALREADY_SCANNING で拒否する', async () => {
    await plugin.initialize({ licenseKey: VALID_KEY });
    await plugin.startScan({ intervalMs: 1000, errorRate: 0 });
    await expect(plugin.startScan()).rejects.toMatchObject({ code: 'E_ALREADY_SCANNING' });
  });

  it('stopScan で stopped になり、以後は結果が届かない', async () => {
    await plugin.initialize({ licenseKey: VALID_KEY });
    await plugin.startScan({ intervalMs: 1000, errorRate: 0 });
    vi.advanceTimersByTime(1000);
    await plugin.stopScan();

    expect(states.at(-1)).toEqual({ state: 'stopped' });
    vi.advanceTimersByTime(5000);
    expect(results).toHaveLength(1);
  });

  it('読み取っていないときの stopScan は何もしない', async () => {
    await plugin.stopScan();
    expect(states).toEqual([]);
  });

  it('checkPermissions と requestPermissions は granted を返す', async () => {
    await expect(plugin.checkPermissions()).resolves.toEqual({ camera: 'granted' });
    await expect(plugin.requestPermissions()).resolves.toEqual({ camera: 'granted' });
  });
});
