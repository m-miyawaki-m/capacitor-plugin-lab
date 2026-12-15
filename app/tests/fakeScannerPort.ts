import type {
  ConnectionChange,
  ExternalDevice,
  ScanItemInput,
  ScannerError,
  ScannerPort,
  ScannerSource,
  ScannerState,
  ScanOptions,
} from '@/domain/scanner'

/** テスト用の ScannerPort。呼ばれ方を記録し、テストからイベントを発火できる。 */
export class FakeScannerPort implements ScannerPort {
  sdkVersions: Record<ScannerSource, string> = { builtin: '1.0.0', external: '2.0.0' }
  initializeErrors: Partial<Record<ScannerSource, ScannerError>> = {}
  startError: ScannerError | null = null
  connectError: ScannerError | null = null
  permission: Record<ScannerSource, boolean> = { builtin: true, external: true }

  initializeCalls: Array<[ScannerSource, string]> = []
  ensurePermissionCalls: ScannerSource[] = []
  startCalls: Array<[ScannerSource, ScanOptions]> = []
  stopCalls = 0
  startDiscoveryCalls = 0
  stopDiscoveryCalls = 0
  connectCalls: string[] = []
  disconnectCalls = 0
  disposeCalls = 0

  resultHandlers: Array<(item: ScanItemInput) => void> = []
  errorHandlers: Array<(e: ScannerError) => void> = []
  stateHandlers: Array<(s: ScannerState, source: ScannerSource) => void> = []
  deviceHandlers: Array<(d: ExternalDevice) => void> = []
  discoveryFinishHandlers: Array<() => void> = []
  connectionHandlers: Array<(c: ConnectionChange) => void> = []

  async initialize(source: ScannerSource, licenseKey: string) {
    this.initializeCalls.push([source, licenseKey])
    const error = this.initializeErrors[source]
    if (error) throw error
    return { sdkVersion: this.sdkVersions[source] }
  }

  async ensurePermission(source: ScannerSource) {
    this.ensurePermissionCalls.push(source)
    return this.permission[source]
  }

  async start(source: ScannerSource, options: ScanOptions) {
    this.startCalls.push([source, options])
    if (this.startError) throw this.startError
  }

  async stop() {
    this.stopCalls++
  }

  async startDiscovery() {
    this.startDiscoveryCalls++
  }

  async stopDiscovery() {
    this.stopDiscoveryCalls++
  }

  async connect(deviceId: string) {
    this.connectCalls.push(deviceId)
    if (this.connectError) throw this.connectError
  }

  async disconnect() {
    this.disconnectCalls++
  }

  onResult(cb: (item: ScanItemInput) => void) {
    this.resultHandlers.push(cb)
  }

  onError(cb: (e: ScannerError) => void) {
    this.errorHandlers.push(cb)
  }

  onStateChange(cb: (s: ScannerState, source: ScannerSource) => void) {
    this.stateHandlers.push(cb)
  }

  onDeviceFound(cb: (d: ExternalDevice) => void) {
    this.deviceHandlers.push(cb)
  }

  onDiscoveryFinish(cb: () => void) {
    this.discoveryFinishHandlers.push(cb)
  }

  onConnectionChange(cb: (c: ConnectionChange) => void) {
    this.connectionHandlers.push(cb)
  }

  async dispose() {
    this.disposeCalls++
    this.resultHandlers = []
    this.errorHandlers = []
    this.stateHandlers = []
    this.deviceHandlers = []
    this.discoveryFinishHandlers = []
    this.connectionHandlers = []
  }

  emitResult(item: ScanItemInput) {
    this.resultHandlers.forEach((h) => h(item))
  }

  emitError(e: ScannerError) {
    this.errorHandlers.forEach((h) => h(e))
  }

  emitState(s: ScannerState, source: ScannerSource = 'builtin') {
    this.stateHandlers.forEach((h) => h(s, source))
  }

  emitDevice(d: ExternalDevice) {
    this.deviceHandlers.forEach((h) => h(d))
  }

  emitDiscoveryFinish() {
    this.discoveryFinishHandlers.forEach((h) => h())
  }

  emitConnection(c: ConnectionChange) {
    this.connectionHandlers.forEach((h) => h(c))
  }
}
