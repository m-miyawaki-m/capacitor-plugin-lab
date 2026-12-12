import { registerPlugin } from '@capacitor/core';

import type { MockScannerPlugin } from './definitions';

const MockScanner = registerPlugin<MockScannerPlugin>('MockScanner', {
  web: () => import('./web').then((m) => new m.MockScannerWeb()),
});

export * from './definitions';
export { MockScanner };
