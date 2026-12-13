// ScannerPort を Capacitor プラグインで実装する。
// capacitor-mock-scanner を import してよいのは、アプリの中でこのファイルだけ。
import { MockScanner, type MockScannerPlugin } from 'capacitor-mock-scanner'
import { isScannerError, type ScannerError, type ScannerPort } from '@/domain/scanner'

/** プラグインのエラー（`call.reject(message, code)`）をアプリのエラーの形に直す。 */
const toScannerError = (e: unknown): ScannerError => {
  if (isScannerError(e)) return { code: e.code, message: e.message }
  if (e instanceof Error) return { code: 'UNKNOWN', message: e.message }
  return { code: 'UNKNOWN', message: String(e) }
}

const rethrow = (e: unknown): never => {
  throw toScannerError(e)
}

export function createCapacitorScannerPort(plugin: MockScannerPlugin = MockScanner): ScannerPort {
  return {
    async initialize(licenseKey) {
      try {
        await plugin.initialize({ licenseKey })
        const info = await plugin.getSdkInfo()
        return { sdkVersion: info.version }
      } catch (e) {
        return rethrow(e)
      }
    },

    async ensurePermission() {
      const current = await plugin.checkPermissions()
      if (current.camera === 'granted') return true
      // Android では「今後表示しない」で拒否された後は、ダイアログを出さずに denied が返る。
      const requested = await plugin.requestPermissions()
      return requested.camera === 'granted'
    },

    async start(options) {
      await plugin.startScan({ intervalMs: options.intervalMs, errorRate: options.errorRate }).catch(rethrow)
    },

    async stop() {
      await plugin.stopScan().catch(rethrow)
    },

    onResult(cb) {
      void plugin.addListener('scanResult', (r) =>
        cb({ value: r.value, format: r.format, scannedAt: new Date(r.scannedAt) }),
      )
    },

    onError(cb) {
      void plugin.addListener('scanError', (e) => cb({ code: e.code, message: e.message }))
    },

    onStateChange(cb) {
      void plugin.addListener('scanStateChange', (s) => cb(s.state))
    },

    async dispose() {
      await plugin.removeAllListeners()
    },
  }
}
