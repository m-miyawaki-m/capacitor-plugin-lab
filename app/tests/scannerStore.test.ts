import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { defineScannerStore, MAX_RESULTS } from '@/stores/scanner'
import { FakeScannerPort } from './fakeScannerPort'

const KEY = 'MOCK-LAB-0001'
const item = (value: string) => ({ value, format: 'qr', scannedAt: new Date('2026-12-13T00:00:00Z') })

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
    await store.init(KEY)
    await store.start()
    port.emitState('scanning')
    return store
  }

  it('init は sdkVersion を設定する', async () => {
    const store = useStore()
    await store.init(KEY)
    expect(port.initializeCalls).toEqual([KEY])
    expect(store.sdkVersion).toBe('1.0.0')
    expect(store.canStart).toBe(true)
  })

  it('init が E_LICENSE_INVALID で失敗したら lastError に入り、sdkVersion は null、canStart は false', async () => {
    port.initializeError = { code: 'E_LICENSE_INVALID', message: 'ライセンスキーが不正です' }
    const store = useStore()
    await store.init('')
    expect(store.lastError).toEqual({ code: 'E_LICENSE_INVALID', message: 'ライセンスキーが不正です' })
    expect(store.sdkVersion).toBeNull()
    expect(store.canStart).toBe(false)
  })

  it('init を 2 回呼んでもハンドラ登録は 1 回', async () => {
    const store = useStore()
    await store.init(KEY)
    await store.init(KEY)
    expect(port.resultHandlers).toHaveLength(1)
    expect(port.errorHandlers).toHaveLength(1)
    expect(port.stateHandlers).toHaveLength(1)
  })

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

  it('scanStateChange で state が変わる', async () => {
    const store = await scanningStore()
    expect(store.state).toBe('scanning')
    port.emitState('stopped')
    expect(store.state).toBe('stopped')
    expect(store.canStart).toBe(true)
  })

  it('start は ensurePermission が false なら port.start を呼ばず、permissionDenied が true、lastError.code が PERMISSION_DENIED', async () => {
    port.permission = false
    const store = useStore()
    await store.init(KEY)
    await store.start()
    expect(port.startCalls).toEqual([])
    expect(store.permissionDenied).toBe(true)
    expect(store.lastError?.code).toBe('PERMISSION_DENIED')
  })

  it('start は scanning 中なら何もしない', async () => {
    const store = await scanningStore()
    await store.start()
    expect(port.startCalls).toHaveLength(1)
    expect(store.lastError).toBeNull()
  })

  it('start を待たずに 2 回呼んでも（開始ボタンの連打）port.start は 1 回だけで、エラーも出ない', async () => {
    const store = useStore()
    await store.init(KEY)
    const first = store.start()
    expect(store.canStart).toBe(false)
    const second = store.start()
    await Promise.all([first, second])
    expect(port.ensurePermissionCalls).toBe(1)
    expect(port.startCalls).toHaveLength(1)
    expect(store.lastError).toBeNull()
  })

  it('start が E_ALREADY_SCANNING で reject したら、エラーにせず scanning とみなす（再読み込み後など）', async () => {
    port.startError = { code: 'E_ALREADY_SCANNING', message: 'すでに読み取り中です' }
    const store = useStore()
    await store.init(KEY)
    await store.start()
    expect(store.lastError).toBeNull()
    expect(store.state).toBe('scanning')
    expect(store.canStart).toBe(false)
  })

  it('start が失敗した後は、もう一度 start できる', async () => {
    port.startError = { code: 'E_NOT_INITIALIZED', message: 'SDK が初期化されていません' }
    const store = useStore()
    await store.init(KEY)
    await store.start()
    expect(store.canStart).toBe(true)
  })

  it('start は sdkVersion がない（未初期化）なら何もしない', async () => {
    const store = useStore()
    await store.start()
    expect(port.ensurePermissionCalls).toBe(0)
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
    await store.init(KEY)
    store.options = options
    await store.start()
    expect(port.startCalls).toEqual([])
    expect(store.lastError?.code).toBe('E_INVALID_ARGUMENT')
  })

  it('start は既定のオプション（1000ms、0.1）を渡す', async () => {
    const store = useStore()
    await store.init(KEY)
    await store.start()
    expect(port.startCalls).toEqual([{ intervalMs: 1000, errorRate: 0.1 }])
  })

  it('start が E_NOT_INITIALIZED で reject したら lastError に入る', async () => {
    port.startError = { code: 'E_NOT_INITIALIZED', message: 'SDK が初期化されていません' }
    const store = useStore()
    await store.init(KEY)
    await store.start()
    expect(store.lastError?.code).toBe('E_NOT_INITIALIZED')
  })

  it('requestPermission が true を返したら permissionDenied が false に戻り、lastError がクリアされる', async () => {
    port.permission = false
    const store = useStore()
    await store.init(KEY)
    await store.start()
    port.permission = true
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

  it('dispose の後に init すると、ハンドラが登録し直される', async () => {
    const store = useStore()
    await store.init(KEY)
    await store.dispose()
    expect(port.disposeCalls).toBe(1)
    await store.init(KEY)
    expect(port.resultHandlers).toHaveLength(1)
  })
})
