// ScannerPort を Capacitor プラグインで実装する（アプリ側のアダプター）。
//
// 立ち位置:
//   画面 → store → ScannerPort（domain/scanner.ts の約束）
//                       ↑ 実装
//                 ★ このファイル ── import ──▶ capacitor-mock-scanner（プラグインの JS 側）
//                                                ═ Bridge ═▶ MockScannerPlugin（Java）
//
// このファイルの仕事は「プラグインの言葉」と「アプリの言葉」の翻訳だけ:
//   - 引数: (source, licenseKey) → { source, licenseKey } のようにオブジェクトに詰める
//   - 戻り値: getSdkInfo() の { builtin: { version }, external: { version } } から、そのカメラの版だけを取り出す
//   - イベント: scannedAt の ISO 文字列 → Date、deviceFound の deviceId → id など、アプリの型に直す
//   - エラー: プラグインの reject（{ code, message } を持つ Error）→ アプリの ScannerError（ただのオブジェクト）
//   - 権限: アプリは「このカメラは使えるか」だけを聞く。どの権限（camera / bluetooth）を見るかはここで決める
//
// 約束:
//   - capacitor-mock-scanner を import してよいのは、アプリの中でこのファイルだけ。
//     画面や store がプラグインを直接呼ぶと、SDK やプラグインの変更が画面まで波及する。
//   - 判断（開始してよいか、どのエラーを画面に出すか）はここでしない。それは store の仕事。
//   - テストでは、プラグインを偽物に差し替えて（引数 plugin）この翻訳だけを確かめる（capacitorScannerAdapter.test.ts）。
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

/**
 * カメラの種類ごとに要る権限の名前（プラグインの権限のエイリアス）。
 * 端末カメラ = Android の CAMERA、外部カメラ = BLUETOOTH_SCAN と BLUETOOTH_CONNECT（プラグインの @Permission を参照）。
 */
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

    // 1. まず今の状態を見る（ダイアログは出ない）。許可済みならそれで終わり。
    // 2. まだなら、そのカメラに要る権限だけを求める（両方を一度に求めると、使わない権限のダイアログまで出てしまう）。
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

    // addListener は Promise を返すが、ここでは待たない（store の登録処理を同期のままにするため）。
    // store は init の最初（initialize や startScan より前）に登録するので、読み取りが始まる頃には登録が終わっている。
    // 逆に、startScan の後で登録すると最初のイベントを取りこぼすことがあるので、順番を変えないこと。
    // 後片付けは dispose の removeAllListeners でまとめて行う。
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
