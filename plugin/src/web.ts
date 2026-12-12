import { WebPlugin } from '@capacitor/core';

import type { MockScannerPlugin } from './definitions';

export class MockScannerWeb extends WebPlugin implements MockScannerPlugin {
  async echo(options: { value: string }): Promise<{ value: string }> {
    console.log('ECHO', options);
    return options;
  }
}
