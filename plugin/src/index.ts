import { registerPlugin } from '@capacitor/core';

import type { MockScannerPlugin } from './definitions';

// Web 実装は 1 つだけ作る。
// Capacitor の registerPlugin は、Web 実装の読み込みが終わる前に複数の呼び出しが同時に来ると、
// そのたびに web() を呼んでインスタンスを作ってしまう（リスナー・開始・停止が別々のインスタンスに届く）。
// 読み込み中の Promise を覚えておき、何度呼ばれても同じインスタンスを返す。
let webInstance: Promise<import('./web').MockScannerWeb> | undefined;

const MockScanner = registerPlugin<MockScannerPlugin>('MockScanner', {
  web: () => (webInstance ??= import('./web').then((m) => new m.MockScannerWeb())),
});

export * from './definitions';
export { MockScanner };
