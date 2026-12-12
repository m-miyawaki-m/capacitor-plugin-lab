export interface MockScannerPlugin {
  echo(options: { value: string }): Promise<{ value: string }>;
}
