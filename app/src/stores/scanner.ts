import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  isScannerError,
  type ScanItem,
  type ScannerError,
  type ScannerPort,
  type ScannerState,
  type ScanOptions,
} from '@/domain/scanner'

export const MAX_RESULTS = 100
const MIN_INTERVAL_MS = 100

const PERMISSION_DENIED: ScannerError = { code: 'PERMISSION_DENIED', message: 'カメラの許可がありません' }
const INVALID_ARGUMENT: ScannerError = {
  code: 'E_INVALID_ARGUMENT',
  message: `間隔は ${MIN_INTERVAL_MS}ms 以上、エラー率は 0〜1 にしてください`,
}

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
 */
export function defineScannerStore(port: ScannerPort) {
  return defineStore('scanner', () => {
    const state = ref<ScannerState>('idle')
    const sdkVersion = ref<string | null>(null)
    const results = ref<ScanItem[]>([])
    const lastError = ref<ScannerError | null>(null)
    const permissionDenied = ref(false)
    const options = ref<ScanOptions>({ intervalMs: 1000, errorRate: 0.1 })

    // 開始処理の途中（権限確認やネイティブの応答待ち）。連打で 2 回目の開始が走らないようにする。
    const starting = ref(false)

    let nextId = 1
    let handlersRegistered = false

    const canStart = computed(() => sdkVersion.value !== null && state.value !== 'scanning' && !starting.value)

    const registerHandlers = () => {
      if (handlersRegistered) return
      handlersRegistered = true
      port.onResult((input) => {
        results.value = [{ id: nextId++, ...input }, ...results.value].slice(0, MAX_RESULTS)
      })
      port.onError((e) => {
        lastError.value = e
      })
      port.onStateChange((s) => {
        state.value = s
      })
    }

    async function init(licenseKey: string) {
      registerHandlers()
      try {
        const info = await port.initialize(licenseKey)
        sdkVersion.value = info.sdkVersion
      } catch (e) {
        sdkVersion.value = null
        lastError.value = toScannerError(e)
      }
    }

    async function start() {
      if (!canStart.value) return
      if (!isValidOptions(options.value)) {
        lastError.value = INVALID_ARGUMENT
        return
      }
      starting.value = true
      try {
        if (!(await port.ensurePermission())) {
          permissionDenied.value = true
          lastError.value = PERMISSION_DENIED
          return
        }
        permissionDenied.value = false
        lastError.value = null
        await port.start({ ...options.value })
      } catch (e) {
        const error = toScannerError(e)
        if (error.code === 'E_ALREADY_SCANNING') {
          // ネイティブ側はすでに読み取り中（WebView の再読み込み後など）。画面の状態を合わせるだけでよい。
          state.value = 'scanning'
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
      const granted = await port.ensurePermission()
      permissionDenied.value = !granted
      lastError.value = granted ? null : PERMISSION_DENIED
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
      sdkVersion,
      results,
      lastError,
      permissionDenied,
      options,
      canStart,
      init,
      start,
      stop,
      requestPermission,
      clear,
      dispose,
    }
  })
}
