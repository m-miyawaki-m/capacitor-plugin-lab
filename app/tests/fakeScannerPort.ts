import type { ScanItemInput, ScannerError, ScannerPort, ScannerState, ScanOptions } from '@/domain/scanner'

/** テスト用の ScannerPort。呼ばれ方を記録し、テストからイベントを発火できる。 */
export class FakeScannerPort implements ScannerPort {
  sdkVersion = '1.0.0'
  initializeError: ScannerError | null = null
  startError: ScannerError | null = null
  permission = true

  initializeCalls: string[] = []
  ensurePermissionCalls = 0
  startCalls: ScanOptions[] = []
  stopCalls = 0
  disposeCalls = 0

  resultHandlers: Array<(item: ScanItemInput) => void> = []
  errorHandlers: Array<(e: ScannerError) => void> = []
  stateHandlers: Array<(s: ScannerState) => void> = []

  async initialize(licenseKey: string) {
    this.initializeCalls.push(licenseKey)
    if (this.initializeError) throw this.initializeError
    return { sdkVersion: this.sdkVersion }
  }

  async ensurePermission() {
    this.ensurePermissionCalls++
    return this.permission
  }

  async start(options: ScanOptions) {
    this.startCalls.push(options)
    if (this.startError) throw this.startError
  }

  async stop() {
    this.stopCalls++
  }

  onResult(cb: (item: ScanItemInput) => void) {
    this.resultHandlers.push(cb)
  }

  onError(cb: (e: ScannerError) => void) {
    this.errorHandlers.push(cb)
  }

  onStateChange(cb: (s: ScannerState) => void) {
    this.stateHandlers.push(cb)
  }

  async dispose() {
    this.disposeCalls++
    this.resultHandlers = []
    this.errorHandlers = []
    this.stateHandlers = []
  }

  emitResult(item: ScanItemInput) {
    this.resultHandlers.forEach((h) => h(item))
  }

  emitError(e: ScannerError) {
    this.errorHandlers.forEach((h) => h(e))
  }

  emitState(s: ScannerState) {
    this.stateHandlers.forEach((h) => h(s))
  }
}
