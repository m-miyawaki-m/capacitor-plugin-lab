import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  isScannerError,
  SCANNER_SOURCES,
  type ConnectionState,
  type ExternalDevice,
  type LicenseKeys,
  type ScanItem,
  type ScannerError,
  type ScannerPort,
  type ScannerSource,
  type ScannerState,
  type ScanOptions,
} from '@/domain/scanner'

export const MAX_RESULTS = 100
const MIN_INTERVAL_MS = 100

const PERMISSION_DENIED: Record<ScannerSource, ScannerError> = {
  builtin: { code: 'PERMISSION_DENIED', message: 'カメラの許可がありません' },
  external: { code: 'PERMISSION_DENIED', message: 'Bluetooth の許可がありません' },
}
const INVALID_ARGUMENT: ScannerError = {
  code: 'E_INVALID_ARGUMENT',
  message: `間隔は ${MIN_INTERVAL_MS}ms 以上、エラー率は 0〜1 にしてください`,
}
/** 外部カメラの電波が切れたとき、画面に出すエラー（プラグインのエラーコードではなく、アプリの中だけの名前） */
export const LINK_LOST: ScannerError = { code: 'E_LINK_LOST', message: '外部カメラとの接続が切れました' }

const toScannerError = (e: unknown): ScannerError =>
  isScannerError(e) ? { code: e.code, message: e.message } : { code: 'UNKNOWN', message: String(e) }

const isValidOptions = (o: ScanOptions): boolean =>
  Number.isFinite(o.intervalMs) &&
  o.intervalMs >= MIN_INTERVAL_MS &&
  Number.isFinite(o.errorRate) &&
  o.errorRate >= 0 &&
  o.errorRate <= 1

/**
 * スキャナーの状態を持つ store を、ポートを差し込んで作る。
 * 本番では Capacitor アダプター、テストでは偽物のポートを渡す（src/composition.ts 参照）。
 *
 * 2 つのカメラ（端末・外部 BLE）を同時には使わない。どちらで読み取っているかは activeSource で持つ。
 * 切り替えの排他（先に止める）はネイティブ側が守るので、store は届いた状態を映すだけにする。
 */
export function defineScannerStore(port: ScannerPort) {
  return defineStore('scanner', () => {
    const state = ref<ScannerState>('idle')
    /** 読み取り中のカメラ。止まっていれば null */
    const activeSource = ref<ScannerSource | null>(null)
    /** 画面で選んでいるカメラ */
    const selectedSource = ref<ScannerSource>('builtin')
    const sdkVersions = ref<Record<ScannerSource, string | null>>({ builtin: null, external: null })
    const results = ref<ScanItem[]>([])
    const lastError = ref<ScannerError | null>(null)
    const permissionDenied = ref(false)
    const options = ref<ScanOptions>({ intervalMs: 1000, errorRate: 0.1 })

    // 外部カメラ
    const devices = ref<ExternalDevice[]>([])
    const discovering = ref(false)
    const connection = ref<{ state: ConnectionState; deviceId: string | null }>({
      state: 'disconnected',
      deviceId: null,
    })

    // 開始処理の途中（権限確認やネイティブの応答待ち）。連打で 2 回目の開始が走らないようにする。
    const starting = ref(false)

    let nextId = 1
    let handlersRegistered = false

    const isScanningSelected = computed(() => state.value === 'scanning' && activeSource.value === selectedSource.value)

    const canStart = computed(
      () =>
        sdkVersions.value[selectedSource.value] !== null &&
        !isScanningSelected.value &&
        !starting.value &&
        (selectedSource.value === 'builtin' || connection.value.state === 'connected'),
    )

    const registerHandlers = () => {
      if (handlersRegistered) return
      handlersRegistered = true
      port.onResult((input) => {
        results.value = [{ id: nextId++, ...input }, ...results.value].slice(0, MAX_RESULTS)
      })
      port.onError((e) => {
        lastError.value = e
      })
      port.onStateChange((s, source) => {
        if (s === 'scanning') {
          state.value = 'scanning'
          activeSource.value = source
        } else if (activeSource.value === null || activeSource.value === source) {
          // 切り替えのときは「前のカメラの stopped → 次のカメラの scanning」の順で届く
          state.value = s
          activeSource.value = null
        }
      })
      port.onDeviceFound((d) => {
        if (!devices.value.some((x) => x.id === d.id)) devices.value = [...devices.value, d]
      })
      port.onDiscoveryFinish(() => {
        discovering.value = false
      })
      port.onConnectionChange((c) => {
        connection.value = { state: c.state, deviceId: c.state === 'disconnected' ? null : c.deviceId }
        if (c.reason === 'linkLost') lastError.value = LINK_LOST
      })
    }

    /** 両方のカメラの SDK を初期化する。片方が失敗しても、もう片方は使える。 */
    async function init(keys: LicenseKeys) {
      registerHandlers()
      for (const source of SCANNER_SOURCES) {
        try {
          const info = await port.initialize(source, keys[source])
          sdkVersions.value = { ...sdkVersions.value, [source]: info.sdkVersion }
        } catch (e) {
          sdkVersions.value = { ...sdkVersions.value, [source]: null }
          lastError.value = toScannerError(e)
        }
      }
    }

    function selectSource(source: ScannerSource) {
      selectedSource.value = source
      permissionDenied.value = false
    }

    /** 権限を確かめる。だめなら permissionDenied と lastError を立てて false */
    async function ensurePermission(source: ScannerSource): Promise<boolean> {
      const granted = await port.ensurePermission(source)
      permissionDenied.value = !granted
      lastError.value = granted ? null : PERMISSION_DENIED[source]
      return granted
    }

    async function start() {
      if (!canStart.value) return
      if (!isValidOptions(options.value)) {
        lastError.value = INVALID_ARGUMENT
        return
      }
      const source = selectedSource.value
      starting.value = true
      try {
        if (!(await ensurePermission(source))) return
        await port.start(source, { ...options.value })
      } catch (e) {
        const error = toScannerError(e)
        if (error.code === 'E_ALREADY_SCANNING') {
          // ネイティブ側はすでに読み取り中（WebView の再読み込み後など）。画面の状態を合わせるだけでよい。
          state.value = 'scanning'
          activeSource.value = source
        } else {
          lastError.value = error
        }
      } finally {
        starting.value = false
      }
    }

    async function stop() {
      try {
        await port.stop()
      } catch (e) {
        lastError.value = toScannerError(e)
      }
    }

    async function requestPermission() {
      await ensurePermission(selectedSource.value)
    }

    // ---- 外部カメラ ----

    async function discover() {
      if (sdkVersions.value.external === null || discovering.value) return
      if (!(await ensurePermission('external'))) return
      devices.value = []
      discovering.value = true
      try {
        await port.startDiscovery()
      } catch (e) {
        discovering.value = false
        lastError.value = toScannerError(e)
      }
    }

    async function connect(deviceId: string) {
      if (connection.value.state !== 'disconnected') return
      if (!(await ensurePermission('external'))) return
      try {
        if (discovering.value) await port.stopDiscovery()
        await port.connect(deviceId)
      } catch (e) {
        lastError.value = toScannerError(e)
      }
    }

    async function disconnect() {
      try {
        await port.disconnect()
      } catch (e) {
        lastError.value = toScannerError(e)
      }
    }

    function clear() {
      results.value = []
    }

    async function dispose() {
      await port.dispose()
      handlersRegistered = false
    }

    return {
      state,
      activeSource,
      selectedSource,
      sdkVersions,
      results,
      lastError,
      permissionDenied,
      options,
      devices,
      discovering,
      connection,
      canStart,
      init,
      selectSource,
      start,
      stop,
      requestPermission,
      discover,
      connect,
      disconnect,
      clear,
      dispose,
    }
  })
}
