// 画面の状態を持つ store。ExternalReader プラグインを呼ぶのは、アプリの中でこのファイルだけ。
//
//   画面（pages/・components/） → この store → ExternalReader（src/externalreader/） ═ Bridge ═ Java
//
// テストでは、偽物のプラグインを defineReaderStore に渡して確かめる（tests/readerStore.test.ts）。
import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  ExternalReader,
  isReaderException,
  READER_SOURCES,
  type ConnectionState,
  type DeviceInfo,
  type ExternalReaderPlugin,
  type ReaderPermission,
  type ReaderSource,
  type ReadResult,
  type SdkInfo,
} from '@/externalreader'

export const MAX_RESULTS = 100

/** 画面に出すエラー。プラグインのエラーコードのほか、アプリの中だけのコード（E_LINK_LOST など）も入る。 */
export interface ShownError {
  code: string
  message: string
}

/** 画面の一覧に出す 1 行（ReadResult に連番を足したもの） */
export type ResultRow = ReadResult & { id: number }

/** SDK ごとのライセンスキー */
export type LicenseKeys = Record<ReaderSource, string>

/** 付属機器の電波が切れたときに出すエラー */
export const LINK_LOST: ShownError = { code: 'E_LINK_LOST', message: '付属機器との接続が切れました' }

/** その SDK に要る権限 */
const PERMISSION_OF: Record<ReaderSource, ReaderPermission> = { camera: 'camera', device: 'bluetooth' }
const PERMISSION_DENIED: Record<ReaderSource, ShownError> = {
  camera: { code: 'PERMISSION_DENIED', message: 'カメラの許可がありません' },
  device: { code: 'PERMISSION_DENIED', message: 'Bluetooth の許可がありません' },
}

const toShownError = (e: unknown): ShownError =>
  isReaderException(e)
    ? { code: e.code, message: e.message }
    : { code: 'UNKNOWN', message: e instanceof Error ? e.message : String(e) }

export function defineReaderStore(plugin: ExternalReaderPlugin) {
  return defineStore('reader', () => {
    const sdkInfo = ref<SdkInfo | null>(null)
    const initialized = ref<Record<ReaderSource, boolean>>({ camera: false, device: false })
    /** 画面で選んでいる SDK */
    const selectedSource = ref<ReaderSource>('camera')
    /** 読み取り中の SDK。止まっていれば null */
    const reading = ref<ReaderSource | null>(null)
    const results = ref<ResultRow[]>([])
    const lastError = ref<ShownError | null>(null)
    const permissionDenied = ref(false)
    /** 開始の途中（権限確認・応答待ち）。連打で 2 回目が走らないようにする */
    const starting = ref(false)

    // 付属機器
    const devices = ref<DeviceInfo[]>([])
    const finding = ref(false)
    const connecting = ref(false)
    const connection = ref<{ state: ConnectionState; deviceId: string | null }>({
      state: 'disconnected',
      deviceId: null,
    })

    let nextId = 1
    let listening = false

    const canStart = computed(
      () =>
        initialized.value[selectedSource.value] &&
        reading.value !== selectedSource.value &&
        !starting.value &&
        (selectedSource.value === 'camera' || connection.value.state === 'connected'),
    )

    // リスナーは initialize や startRead より前に登録する（後だと最初のイベントを取りこぼすことがある）。
    async function listen() {
      if (listening) return
      listening = true
      await plugin.addListener('readResult', (r) => {
        results.value = [{ id: nextId++, ...r }, ...results.value].slice(0, MAX_RESULTS)
      })
      await plugin.addListener('readError', (e) => {
        lastError.value = { code: e.code, message: e.message }
      })
      await plugin.addListener('readStateChange', (c) => {
        if (c.state === 'reading') {
          reading.value = c.source
        } else if (reading.value === c.source) {
          // 切り替えのときは「前の SDK の stopped → 次の SDK の reading」の順で届く
          reading.value = null
        }
      })
      await plugin.addListener('connectionChange', (c) => {
        connection.value = { state: c.state, deviceId: c.state === 'connected' ? c.deviceId : null }
        if (c.reason === 'linkLost') lastError.value = LINK_LOST
      })
    }

    /** 2 つの SDK を初期化する。片方が失敗しても、もう片方は使える。 */
    async function init(keys: LicenseKeys) {
      await listen()
      try {
        sdkInfo.value = await plugin.getSdkInfo()
      } catch (e) {
        lastError.value = toShownError(e)
      }
      for (const source of READER_SOURCES) {
        try {
          await plugin.initialize({ source, licenseKey: keys[source] })
          initialized.value = { ...initialized.value, [source]: true }
        } catch (e) {
          lastError.value = toShownError(e)
        }
      }
    }

    function selectSource(source: ReaderSource) {
      selectedSource.value = source
      permissionDenied.value = false
    }

    /** 権限を確かめ、無ければ求める。だめなら permissionDenied と lastError を立てて false */
    async function ensurePermission(source: ReaderSource): Promise<boolean> {
      const alias = PERMISSION_OF[source]
      let granted = (await plugin.checkPermissions())[alias] === 'granted'
      if (!granted) granted = (await plugin.requestPermissions({ permissions: [alias] }))[alias] === 'granted'
      permissionDenied.value = !granted
      lastError.value = granted ? null : PERMISSION_DENIED[source]
      return granted
    }

    async function start() {
      if (!canStart.value) return
      const source = selectedSource.value
      starting.value = true
      try {
        if (!(await ensurePermission(source))) return
        await plugin.startRead({ source })
      } catch (e) {
        const error = toShownError(e)
        if (error.code === 'E_ALREADY_READING') {
          // ネイティブはすでに読み取り中（WebView の再読み込み後など）。画面を合わせるだけ。
          reading.value = source
        } else {
          lastError.value = error
        }
      } finally {
        starting.value = false
      }
    }

    async function stop() {
      try {
        await plugin.stopRead()
      } catch (e) {
        lastError.value = toShownError(e)
      }
    }

    async function requestPermission() {
      await ensurePermission(selectedSource.value)
    }

    async function findDevices() {
      if (!initialized.value.device || finding.value) return
      if (!(await ensurePermission('device'))) return
      finding.value = true
      try {
        devices.value = (await plugin.findDevices()).devices
      } catch (e) {
        lastError.value = toShownError(e)
      } finally {
        finding.value = false
      }
    }

    async function connect(deviceId: string) {
      if (connection.value.state !== 'disconnected' || connecting.value) return
      if (!(await ensurePermission('device'))) return
      connecting.value = true
      try {
        await plugin.connect({ deviceId })
      } catch (e) {
        lastError.value = toShownError(e)
      } finally {
        connecting.value = false
      }
    }

    async function disconnect() {
      try {
        await plugin.disconnect()
      } catch (e) {
        lastError.value = toShownError(e)
      }
    }

    function clear() {
      results.value = []
    }

    async function dispose() {
      await plugin.removeAllListeners()
      listening = false
    }

    return {
      sdkInfo,
      initialized,
      selectedSource,
      reading,
      results,
      lastError,
      permissionDenied,
      devices,
      finding,
      connecting,
      connection,
      canStart,
      init,
      selectSource,
      start,
      stop,
      requestPermission,
      findDevices,
      connect,
      disconnect,
      clear,
      dispose,
    }
  })
}

/** 画面が使う store（本物のプラグインをつないだもの） */
export const useReaderStore = defineReaderStore(ExternalReader)
