import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type {
  ConnectionStateChangeEvent,
  DeviceFoundEvent,
  ScanErrorEvent,
  ScanResultEvent,
  ScanStateChangeEvent,
} from './definitions';
import { MockScannerWeb, NEARBY_DEVICES, STEP_MS } from './web';

const BUILTIN_KEY = 'MOCK-LAB-0001';
const EXTERNAL_KEY = 'BLE-LAB-0001';
const DEVICE = NEARBY_DEVICES[0].deviceId;

describe('MockScannerWeb（ブラウザ用ダミー実装）', () => {
  let plugin: MockScannerWeb;
  let results: ScanResultEvent[];
  let errors: ScanErrorEvent[];
  let states: ScanStateChangeEvent[];
  let devices: DeviceFoundEvent[];
  let discoveryFinished: number;
  let connections: ConnectionStateChangeEvent[];

  beforeEach(async () => {
    vi.useFakeTimers();
    plugin = new MockScannerWeb();
    results = [];
    errors = [];
    states = [];
    devices = [];
    discoveryFinished = 0;
    connections = [];
    await plugin.addListener('scanResult', (r) => results.push(r));
    await plugin.addListener('scanError', (e) => errors.push(e));
    await plugin.addListener('scanStateChange', (s) => states.push(s));
    await plugin.addListener('deviceFound', (d) => devices.push(d));
    await plugin.addListener('discoveryFinish', () => discoveryFinished++);
    await plugin.addListener('connectionStateChange', (c) => connections.push(c));
  });

  afterEach(async () => {
    await plugin.stopScan();
    await plugin.disconnect();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  const connectExternal = async () => {
    await plugin.initialize({ source: 'external', licenseKey: EXTERNAL_KEY });
    await plugin.connect({ deviceId: DEVICE });
    vi.advanceTimersByTime(STEP_MS);
  };

  describe('共通', () => {
    it('getSdkInfo は 2 つの SDK のバージョンを返す', async () => {
      await expect(plugin.getSdkInfo()).resolves.toEqual({
        builtin: { version: '1.0.0-web' },
        external: { version: '2.0.0-web' },
      });
    });

    it('initialize はカメラごとのキーの形を確かめる（端末は MOCK-、外部は BLE-）', async () => {
      await expect(plugin.initialize({ source: 'builtin', licenseKey: EXTERNAL_KEY })).rejects.toMatchObject({
        code: 'E_LICENSE_INVALID',
      });
      await expect(plugin.initialize({ source: 'external', licenseKey: BUILTIN_KEY })).rejects.toMatchObject({
        code: 'E_LICENSE_INVALID',
      });
      await expect(plugin.initialize({ source: 'builtin', licenseKey: BUILTIN_KEY })).resolves.toBeUndefined();
      await expect(plugin.initialize({ source: 'external', licenseKey: EXTERNAL_KEY })).resolves.toBeUndefined();
    });

    it('知らない source は E_INVALID_SOURCE で拒否する', async () => {
      // @ts-expect-error 型にない値を渡したときの動きを確かめる
      await expect(plugin.initialize({ source: 'usb', licenseKey: BUILTIN_KEY })).rejects.toMatchObject({
        code: 'E_INVALID_SOURCE',
      });
    });

    it('checkPermissions と requestPermissions は両方 granted を返す', async () => {
      await expect(plugin.checkPermissions()).resolves.toEqual({ camera: 'granted', bluetooth: 'granted' });
      await expect(plugin.requestPermissions()).resolves.toEqual({ camera: 'granted', bluetooth: 'granted' });
    });
  });

  describe('端末カメラ（builtin）', () => {
    it('未初期化の startScan は E_NOT_INITIALIZED で拒否する', async () => {
      await expect(plugin.startScan({ source: 'builtin' })).rejects.toMatchObject({ code: 'E_NOT_INITIALIZED' });
      expect(states).toEqual([]);
    });

    it('startScan で scanning になり、errorRate 0 なら interval ごとに結果が 1 件届く', async () => {
      await plugin.initialize({ source: 'builtin', licenseKey: BUILTIN_KEY });
      await plugin.startScan({ source: 'builtin', intervalMs: 1000, errorRate: 0 });
      expect(states).toEqual([{ source: 'builtin', state: 'scanning' }]);

      vi.advanceTimersByTime(2000);
      expect(results).toHaveLength(2);
      for (const r of results) {
        expect(['qr', 'ean13', 'code128']).toContain(r.format);
        expect(r.source).toBe('builtin');
        expect(r.deviceId).toBeUndefined();
        expect(new Date(r.scannedAt).toISOString()).toBe(r.scannedAt);
      }
      expect(errors).toEqual([]);
    });

    it('オプション省略時は intervalMs 1000、errorRate 0.1 が使われる', async () => {
      // 0.05 < 0.1 なのでエラーになる。既定の errorRate が 0 なら結果になってしまう。
      vi.spyOn(Math, 'random').mockReturnValue(0.05);
      await plugin.initialize({ source: 'builtin', licenseKey: BUILTIN_KEY });
      await plugin.startScan({ source: 'builtin' });

      vi.advanceTimersByTime(999);
      expect(errors).toHaveLength(0);
      vi.advanceTimersByTime(1);
      expect(errors).toEqual([{ source: 'builtin', code: 'E_SENSOR_TIMEOUT', message: expect.any(String) }]);
      expect(results).toHaveLength(0);
    });

    it('範囲外のオプションは E_INVALID_ARGUMENT で拒否する', async () => {
      await plugin.initialize({ source: 'builtin', licenseKey: BUILTIN_KEY });
      await expect(plugin.startScan({ source: 'builtin', intervalMs: 50 })).rejects.toMatchObject({
        code: 'E_INVALID_ARGUMENT',
      });
      await expect(plugin.startScan({ source: 'builtin', errorRate: 2 })).rejects.toMatchObject({
        code: 'E_INVALID_ARGUMENT',
      });
    });

    it('同じカメラで読み取り中の startScan は E_ALREADY_SCANNING で拒否する', async () => {
      await plugin.initialize({ source: 'builtin', licenseKey: BUILTIN_KEY });
      await plugin.startScan({ source: 'builtin', errorRate: 0 });
      await expect(plugin.startScan({ source: 'builtin' })).rejects.toMatchObject({ code: 'E_ALREADY_SCANNING' });
    });

    it('stopScan で stopped になり、以後は結果が届かない', async () => {
      await plugin.initialize({ source: 'builtin', licenseKey: BUILTIN_KEY });
      await plugin.startScan({ source: 'builtin', intervalMs: 1000, errorRate: 0 });
      vi.advanceTimersByTime(1000);
      await plugin.stopScan();

      expect(states.at(-1)).toEqual({ source: 'builtin', state: 'stopped' });
      vi.advanceTimersByTime(5000);
      expect(results).toHaveLength(1);
    });

    it('読み取っていないときの stopScan は何もしない', async () => {
      await plugin.stopScan();
      expect(states).toEqual([]);
    });
  });

  describe('外部カメラ（external, BLE）', () => {
    it('startDiscovery で 3 台が順に見つかり、最後に discoveryFinish が届く', async () => {
      await plugin.initialize({ source: 'external', licenseKey: EXTERNAL_KEY });
      await plugin.startDiscovery();
      vi.advanceTimersByTime(STEP_MS);
      expect(devices).toHaveLength(1);
      vi.advanceTimersByTime(STEP_MS * 3);
      expect(devices).toEqual(NEARBY_DEVICES);
      expect(discoveryFinished).toBe(1);
    });

    it('未初期化の startDiscovery と connect は E_NOT_INITIALIZED', async () => {
      await expect(plugin.startDiscovery()).rejects.toMatchObject({ code: 'E_NOT_INITIALIZED' });
      await expect(plugin.connect({ deviceId: DEVICE })).rejects.toMatchObject({ code: 'E_NOT_INITIALIZED' });
    });

    it('connect で connecting → connected が届く', async () => {
      await connectExternal();
      expect(connections).toEqual([
        { state: 'connecting', deviceId: DEVICE },
        { state: 'connected', deviceId: DEVICE },
      ]);
      await expect(plugin.getConnection()).resolves.toEqual({ state: 'connected', deviceId: DEVICE });
    });

    it('知らないカメラは E_DEVICE_NOT_FOUND、接続中の connect は E_ALREADY_CONNECTED', async () => {
      await plugin.initialize({ source: 'external', licenseKey: EXTERNAL_KEY });
      await expect(plugin.connect({ deviceId: 'XX' })).rejects.toMatchObject({ code: 'E_DEVICE_NOT_FOUND' });
      await plugin.connect({ deviceId: DEVICE });
      await expect(plugin.connect({ deviceId: DEVICE })).rejects.toMatchObject({ code: 'E_ALREADY_CONNECTED' });
    });

    it('つながる前の startScan は E_NOT_CONNECTED', async () => {
      await plugin.initialize({ source: 'external', licenseKey: EXTERNAL_KEY });
      await plugin.connect({ deviceId: DEVICE });
      await expect(plugin.startScan({ source: 'external' })).rejects.toMatchObject({ code: 'E_NOT_CONNECTED' });
    });

    it('つながった後の startScan で、deviceId 付きの結果が届く', async () => {
      await connectExternal();
      await plugin.startScan({ source: 'external', intervalMs: 1000, errorRate: 0 });
      vi.advanceTimersByTime(1000);
      expect(states).toEqual([{ source: 'external', state: 'scanning' }]);
      expect(results).toHaveLength(1);
      expect(results[0]).toMatchObject({ source: 'external', deviceId: DEVICE });
      expect(['qr', 'ean13', 'code128', 'datamatrix']).toContain(results[0].format);
    });

    it('linkLossRate 1 なら読み取りが止まり、disconnected（linkLost）が届く', async () => {
      await connectExternal();
      await plugin.startScan({ source: 'external', intervalMs: 1000, errorRate: 0, linkLossRate: 1 });
      vi.advanceTimersByTime(1000);
      expect(states.at(-1)).toEqual({ source: 'external', state: 'stopped' });
      expect(connections.at(-1)).toEqual({ state: 'disconnected', deviceId: DEVICE, reason: 'linkLost' });
      await expect(plugin.getConnection()).resolves.toEqual({ state: 'disconnected' });
    });

    it('disconnect は読み取りを止めてから requested で切断する', async () => {
      await connectExternal();
      await plugin.startScan({ source: 'external', errorRate: 0 });
      await plugin.disconnect();
      expect(states.at(-1)).toEqual({ source: 'external', state: 'stopped' });
      expect(connections.at(-1)).toEqual({ state: 'disconnected', deviceId: DEVICE, reason: 'requested' });
    });

    it('stopScan は接続を切らない', async () => {
      await connectExternal();
      await plugin.startScan({ source: 'external', errorRate: 0 });
      await plugin.stopScan();
      await expect(plugin.getConnection()).resolves.toEqual({ state: 'connected', deviceId: DEVICE });
    });
  });

  describe('切り替え（同時には使わない）', () => {
    it('外部カメラで始めると、端末カメラは先に止まる', async () => {
      await plugin.initialize({ source: 'builtin', licenseKey: BUILTIN_KEY });
      await connectExternal();
      await plugin.startScan({ source: 'builtin', intervalMs: 1000, errorRate: 0 });
      await plugin.startScan({ source: 'external', intervalMs: 1000, errorRate: 0 });

      expect(states).toEqual([
        { source: 'builtin', state: 'scanning' },
        { source: 'builtin', state: 'stopped' },
        { source: 'external', state: 'scanning' },
      ]);
      vi.advanceTimersByTime(1000);
      expect(results.map((r) => r.source)).toEqual(['external']);
    });
  });
});
