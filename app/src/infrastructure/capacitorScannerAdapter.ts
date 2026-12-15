// ScannerPort を Capacitor プラグインで実装する。
// capacitor-mock-scanner を import してよいのは、アプリの中でこのファイルだけ。
import { MockScanner, type MockScannerPlugin } from 'capacitor-mock-scanner'
import { isScannerError, type ScannerError, type ScannerPort, type ScannerSource } from '@/domain/scanner'

/** プラグインのエラー（`call.reject(message, code)`）をアプリのエラーの形に直す。 */
const toScannerError = (e: unknown): ScannerError => {
  if (isScannerError(e)) return { code: e.code, message: e.message }
  if (e instanceof Error) return { code: 'UNKNOWN', message: e.message }
  return { code: 'UNKNOWN', message: String(e) }
}

const rethrow = (e: unknown): never => {
  throw toScannerError(e)
}

/** カメラの種類ごとに要る権限の名前（プラグインの権限のエイリアス） */
const PERMISSION_OF = { builtin: 'camera', external: 'bluetooth' } as const

export function createCapacitorScannerPort(plugin: MockScannerPlugin = MockScanner): ScannerPort {
  return {
    async initialize(source: ScannerSource, licenseKey: string) {
      try {
        await plugin.initialize({ source, licenseKey })
        const info = await plugin.getSdkInfo()
        return { sdkVersion: info[source].version }
      } catch (e) {
        return rethrow(e)
      }
    },

    async ensurePermission(source) {
      const alias = PERMISSION_OF[source]
      const current = await plugin.checkPermissions()
      if (current[alias] === 'granted') return true
      // Android では「今後表示しない」で拒否された後は、ダイアログを出さずに denied が返る。
      const requested = await plugin.requestPermissions({ permissions: [alias] })
      return requested[alias] === 'granted'
    },

    async start(source, options) {
      await plugin
        .startScan({ source, intervalMs: options.intervalMs, errorRate: options.errorRate })
        .catch(rethrow)
    },

    async stop() {
      await plugin.stopScan().catch(rethrow)
    },

    onResult(cb) {
      void plugin.addListener('scanResult', (r) =>
        cb({
          value: r.value,
          format: r.format,
          scannedAt: new Date(r.scannedAt),
          source: r.source,
          ...(r.deviceId ? { deviceId: r.deviceId } : {}),
        }),
      )
    },

    onError(cb) {
      void plugin.addListener('scanError', (e) => cb({ code: e.code, message: e.message }))
    },

    onStateChange(cb) {
      void plugin.addListener('scanStateChange', (s) => cb(s.state, s.source))
    },

    async startDiscovery() {
      await plugin.startDiscovery().catch(rethrow)
    },

    async stopDiscovery() {
      await plugin.stopDiscovery().catch(rethrow)
    },

    async connect(deviceId) {
      await plugin.connect({ deviceId }).catch(rethrow)
    },

    async disconnect() {
      await plugin.disconnect().catch(rethrow)
    },

    onDeviceFound(cb) {
      void plugin.addListener('deviceFound', (d) => cb({ id: d.deviceId, name: d.name, rssi: d.rssi }))
    },

    onDiscoveryFinish(cb) {
      void plugin.addListener('discoveryFinish', () => cb())
    },

    onConnectionChange(cb) {
      void plugin.addListener('connectionStateChange', (c) =>
        cb({ state: c.state, deviceId: c.deviceId, ...(c.reason ? { reason: c.reason } : {}) }),
      )
    },

    async dispose() {
      await plugin.removeAllListeners()
    },
  }
}
