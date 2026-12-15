import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { defineScannerStore, LINK_LOST, MAX_RESULTS } from '@/stores/scanner'
import type { ScannerSource } from '@/domain/scanner'
import { FakeScannerPort } from './fakeScannerPort'

const KEYS = { builtin: 'MOCK-LAB-0001', external: 'BLE-LAB-0001' }
const DEVICE = 'AA:BB:CC:00:00:01'
const item = (value: string, source: ScannerSource = 'builtin') => ({
  value,
  format: 'qr',
  scannedAt: new Date('2026-12-13T00:00:00Z'),
  source,
})

describe('scanner store', () => {
  let port: FakeScannerPort
  let useStore: ReturnType<typeof defineScannerStore>

  beforeEach(() => {
    setActivePinia(createPinia())
    port = new FakeScannerPort()
    useStore = defineScannerStore(port)
  })

  const scanningStore = async () => {
    const store = useStore()
    await store.init(KEYS)
    await store.start()
    port.emitState('scanning', 'builtin')
    return store
  }

  /** 外部カメラを選んで、つながった状態にする */
  const connectedExternalStore = async () => {
    const store = useStore()
    await store.init(KEYS)
    store.selectSource('external')
    await store.connect(DEVICE)
    port.emitConnection({ state: 'connecting', deviceId: DEVICE })
    port.emitConnection({ state: 'connected', deviceId: DEVICE })
    return store
  }

  describe('初期化', () => {
    it('init は両方のカメラを初期化し、sdkVersions を設定する', async () => {
      const store = useStore()
      await store.init(KEYS)
      expect(port.initializeCalls).toEqual([
        ['builtin', 'MOCK-LAB-0001'],
        ['external', 'BLE-LAB-0001'],
      ])
      expect(store.sdkVersions).toEqual({ builtin: '1.0.0', external: '2.0.0' })
      expect(store.canStart).toBe(true)
    })

    it('片方の init が失敗しても、もう片方は使える', async () => {
      port.initializeErrors.external = { code: 'E_LICENSE_INVALID', message: 'ライセンスキーが不正です' }
      const store = useStore()
      await store.init(KEYS)
      expect(store.sdkVersions).toEqual({ builtin: '1.0.0', external: null })
      expect(store.lastError?.code).toBe('E_LICENSE_INVALID')
      expect(store.canStart).toBe(true)
    })

    it('端末カメラの init が失敗したら、端末カメラでは開始できない', async () => {
      port.initializeErrors.builtin = { code: 'E_LICENSE_INVALID', message: 'ライセンスキーが不正です' }
      const store = useStore()
      await store.init(KEYS)
      expect(store.sdkVersions.builtin).toBeNull()
      expect(store.canStart).toBe(false)
    })

    it('init を 2 回呼んでもハンドラ登録は 1 回', async () => {
      const store = useStore()
      await store.init(KEYS)
      await store.init(KEYS)
      expect(port.resultHandlers).toHaveLength(1)
      expect(port.errorHandlers).toHaveLength(1)
      expect(port.stateHandlers).toHaveLength(1)
      expect(port.connectionHandlers).toHaveLength(1)
    })

    it('dispose の後に init すると、ハンドラが登録し直される', async () => {
      const store = useStore()
      await store.init(KEYS)
      await store.dispose()
      expect(port.disposeCalls).toBe(1)
      await store.init(KEYS)
      expect(port.resultHandlers).toHaveLength(1)
    })
  })

  describe('読み取り（端末カメラ）', () => {
    it('結果は新しい順に並び、id は連番で、101 件目で最も古いものが消えて 100 件になる', async () => {
      const store = await scanningStore()
      port.emitResult(item('A'))
      port.emitResult(item('B'))
      expect(store.results.map((r) => r.value)).toEqual(['B', 'A'])
      expect(store.results[0].id).toBe(store.results[1].id + 1)

      for (let i = 0; i < MAX_RESULTS - 1; i++) port.emitResult(item(`X${i}`))
      expect(MAX_RESULTS).toBe(100)
      expect(store.results).toHaveLength(100)
      expect(store.results.at(-1)?.value).toBe('B')
    })

    it('scanError は lastError に入り、state は scanning のまま', async () => {
      const store = await scanningStore()
      port.emitError({ code: 'E_SENSOR_TIMEOUT', message: '一時的に読み取れませんでした' })
      expect(store.lastError?.code).toBe('E_SENSOR_TIMEOUT')
      expect(store.state).toBe('scanning')
    })

    it('scanStateChange で state と activeSource が変わる', async () => {
      const store = await scanningStore()
      expect(store.state).toBe('scanning')
      expect(store.activeSource).toBe('builtin')
      port.emitState('stopped', 'builtin')
      expect(store.state).toBe('stopped')
      expect(store.activeSource).toBeNull()
      expect(store.canStart).toBe(true)
    })

    it('start は選んでいるカメラと既定のオプション（1000ms、0.1）を渡す', async () => {
      const store = useStore()
      await store.init(KEYS)
      await store.start()
      expect(port.ensurePermissionCalls).toEqual(['builtin'])
      expect(port.startCalls).toEqual([['builtin', { intervalMs: 1000, errorRate: 0.1 }]])
    })

    it('start は ensurePermission が false なら port.start を呼ばず、permissionDenied が true、lastError.code が PERMISSION_DENIED', async () => {
      port.permission.builtin = false
      const store = useStore()
      await store.init(KEYS)
      await store.start()
      expect(port.startCalls).toEqual([])
      expect(store.permissionDenied).toBe(true)
      expect(store.lastError).toEqual({ code: 'PERMISSION_DENIED', message: 'カメラの許可がありません' })
    })

    it('start は同じカメラで scanning 中なら何もしない', async () => {
      const store = await scanningStore()
      await store.start()
      expect(port.startCalls).toHaveLength(1)
      expect(store.lastError).toBeNull()
    })

    it('start を待たずに 2 回呼んでも（開始ボタンの連打）port.start は 1 回だけで、エラーも出ない', async () => {
      const store = useStore()
      await store.init(KEYS)
      const first = store.start()
      expect(store.canStart).toBe(false)
      const second = store.start()
      await Promise.all([first, second])
      expect(port.ensurePermissionCalls).toHaveLength(1)
      expect(port.startCalls).toHaveLength(1)
      expect(store.lastError).toBeNull()
    })

    it('start が E_ALREADY_SCANNING で reject したら、エラーにせず scanning とみなす（再読み込み後など）', async () => {
      port.startError = { code: 'E_ALREADY_SCANNING', message: 'すでに読み取り中です' }
      const store = useStore()
      await store.init(KEYS)
      await store.start()
      expect(store.lastError).toBeNull()
      expect(store.state).toBe('scanning')
      expect(store.activeSource).toBe('builtin')
      expect(store.canStart).toBe(false)
    })

    it('start が失敗したら lastError に入り、もう一度 start できる', async () => {
      port.startError = { code: 'E_NOT_INITIALIZED', message: 'SDK が初期化されていません' }
      const store = useStore()
      await store.init(KEYS)
      await store.start()
      expect(store.lastError?.code).toBe('E_NOT_INITIALIZED')
      expect(store.canStart).toBe(true)
    })

    it('start は未初期化なら何もしない', async () => {
      const store = useStore()
      await store.start()
      expect(port.ensurePermissionCalls).toEqual([])
      expect(port.startCalls).toEqual([])
    })

    it.each([
      { intervalMs: 99, errorRate: 0.1 },
      { intervalMs: Number.NaN, errorRate: 0.1 },
      { intervalMs: 1000, errorRate: -0.1 },
      { intervalMs: 1000, errorRate: 2 },
      { intervalMs: 1000, errorRate: Number.NaN },
    ])('start は不正なオプション %o なら port.start を呼ばず E_INVALID_ARGUMENT', async (options) => {
      const store = useStore()
      await store.init(KEYS)
      store.options = options
      await store.start()
      expect(port.startCalls).toEqual([])
      expect(store.lastError?.code).toBe('E_INVALID_ARGUMENT')
    })

    it('requestPermission が true を返したら permissionDenied が false に戻り、lastError がクリアされる', async () => {
      port.permission.builtin = false
      const store = useStore()
      await store.init(KEYS)
      await store.start()
      port.permission.builtin = true
      await store.requestPermission()
      expect(store.permissionDenied).toBe(false)
      expect(store.lastError).toBeNull()
    })

    it('stop は port.stop を呼ぶ', async () => {
      const store = await scanningStore()
      await store.stop()
      expect(port.stopCalls).toBe(1)
    })

    it('clear で results が空になる', async () => {
      const store = await scanningStore()
      port.emitResult(item('A'))
      store.clear()
      expect(store.results).toEqual([])
    })
  })

  describe('外部カメラ（BLE）', () => {
    it('外部カメラを選んでも、つながるまでは開始できない', async () => {
      const store = useStore()
      await store.init(KEYS)
      store.selectSource('external')
      expect(store.canStart).toBe(false)
      await store.start()
      expect(port.startCalls).toEqual([])
    })

    it('discover は Bluetooth の許可を確かめ、一覧を空にしてから探す。見つかったカメラは重複なしで並ぶ', async () => {
      const store = useStore()
      await store.init(KEYS)
      store.selectSource('external')
      await store.discover()
      expect(port.ensurePermissionCalls).toEqual(['external'])
      expect(port.startDiscoveryCalls).toBe(1)
      expect(store.discovering).toBe(true)

      const d = { id: DEVICE, name: 'Mock BLE Camera 01', rssi: -48 }
      port.emitDevice(d)
      port.emitDevice(d)
      port.emitDiscoveryFinish()
      expect(store.devices).toEqual([d])
      expect(store.discovering).toBe(false)
    })

    it('Bluetooth の許可がなければ探さず、PERMISSION_DENIED（Bluetooth）になる', async () => {
      port.permission.external = false
      const store = useStore()
      await store.init(KEYS)
      store.selectSource('external')
      await store.discover()
      expect(port.startDiscoveryCalls).toBe(0)
      expect(store.lastError).toEqual({ code: 'PERMISSION_DENIED', message: 'Bluetooth の許可がありません' })
    })

    it('connect 後に connected が届くと開始でき、start は external で呼ばれる', async () => {
      const store = await connectedExternalStore()
      expect(port.connectCalls).toEqual([DEVICE])
      expect(store.connection).toEqual({ state: 'connected', deviceId: DEVICE })
      expect(store.canStart).toBe(true)

      await store.start()
      expect(port.startCalls).toEqual([['external', { intervalMs: 1000, errorRate: 0.1 }]])
    })

    it('探している途中に connect したら、先に探すのをやめる', async () => {
      const store = useStore()
      await store.init(KEYS)
      await store.discover()
      await store.connect(DEVICE)
      expect(port.stopDiscoveryCalls).toBe(1)
    })

    it('connect の失敗は lastError に入る', async () => {
      port.connectError = { code: 'E_DEVICE_NOT_FOUND', message: 'カメラが見つかりません' }
      const store = useStore()
      await store.init(KEYS)
      await store.connect('XX')
      expect(store.lastError?.code).toBe('E_DEVICE_NOT_FOUND')
    })

    it('電波が切れたら（linkLost）未接続に戻り、E_LINK_LOST が出て、開始できなくなる', async () => {
      const store = await connectedExternalStore()
      await store.start()
      port.emitState('scanning', 'external')
      port.emitState('stopped', 'external')
      port.emitConnection({ state: 'disconnected', deviceId: DEVICE, reason: 'linkLost' })
      expect(store.state).toBe('stopped')
      expect(store.connection).toEqual({ state: 'disconnected', deviceId: null })
      expect(store.lastError).toEqual(LINK_LOST)
      expect(store.canStart).toBe(false)
    })

    it('自分で切断したとき（requested）はエラーを出さない', async () => {
      const store = await connectedExternalStore()
      await store.disconnect()
      expect(port.disconnectCalls).toBe(1)
      port.emitConnection({ state: 'disconnected', deviceId: DEVICE, reason: 'requested' })
      expect(store.lastError).toBeNull()
    })
  })

  describe('切り替え（同時には使わない）', () => {
    it('端末カメラで読み取り中でも、外部カメラを選べば開始できる', async () => {
      const store = await connectedExternalStore()
      store.selectSource('builtin')
      await store.start()
      port.emitState('scanning', 'builtin')

      store.selectSource('external')
      expect(store.canStart).toBe(true)
      await store.start()
      // ネイティブは「前のカメラの stopped → 次のカメラの scanning」の順で送る
      port.emitState('stopped', 'builtin')
      port.emitState('scanning', 'external')
      expect(store.state).toBe('scanning')
      expect(store.activeSource).toBe('external')
    })

    it('読み取り中でないカメラの stopped は無視する', async () => {
      const store = await scanningStore()
      port.emitState('stopped', 'external')
      expect(store.state).toBe('scanning')
      expect(store.activeSource).toBe('builtin')
    })

    it('外部カメラの結果は source と deviceId 付きで一覧に入る', async () => {
      const store = await connectedExternalStore()
      port.emitResult({ ...item('EXT-1', 'external'), deviceId: DEVICE })
      expect(store.results[0]).toMatchObject({ value: 'EXT-1', source: 'external', deviceId: DEVICE })
    })
  })
})
