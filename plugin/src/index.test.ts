import { describe, expect, it } from 'vitest';

import type { ScanResultEvent, ScanStateChangeEvent } from './definitions';
import { MockScanner } from './index';

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));

describe('MockScanner（registerPlugin 経由・Web）', () => {
  it('読み込み前に複数の呼び出しが同時に来ても、同じインスタンスに届く（開始したものを停止できる）', async () => {
    const results: ScanResultEvent[] = [];
    const states: ScanStateChangeEvent[] = [];
    // 画面の起動時と同じく、await せずに同時にリスナーを登録する。
    void MockScanner.addListener('scanResult', (r) => results.push(r));
    void MockScanner.addListener('scanStateChange', (s) => states.push(s));

    await MockScanner.initialize({ source: 'builtin', licenseKey: 'MOCK-LAB-0001' });
    await MockScanner.startScan({ source: 'builtin', intervalMs: 100, errorRate: 0 });
    await wait(250);
    expect(states).toEqual([{ source: 'builtin', state: 'scanning' }]);
    expect(results.length).toBeGreaterThan(0);

    await MockScanner.stopScan();
    expect(states.at(-1)).toEqual({ source: 'builtin', state: 'stopped' });
    const count = results.length;
    await wait(250);
    expect(results).toHaveLength(count);
  });
});
