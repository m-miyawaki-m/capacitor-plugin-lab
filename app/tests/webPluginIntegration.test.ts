import { describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { defineScannerStore } from '@/stores/scanner'
import { createCapacitorScannerPort } from '@/infrastructure/capacitorScannerAdapter'

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms))
const KEYS = { builtin: 'MOCK-LAB-0001', external: 'BLE-LAB-0001' }

// 偽物を使わず、store → アダプター → 本物のプラグイン（ブラウザ用の実装）までつないで確かめる。
describe('Web 実装との結合', () => {
  it('開始すると結果が届き、停止すると stopped になって結果が止まる', async () => {
    setActivePinia(createPinia())
    const store = defineScannerStore(createCapacitorScannerPort())()
    await store.init(KEYS)
    expect(store.sdkVersions).toEqual({ builtin: '1.0.0-web', external: '2.0.0-web' })

    store.options = { intervalMs: 100, errorRate: 0 }
    await store.start()
    await wait(350)
    expect(store.state).toBe('scanning')
    expect(store.results.length).toBeGreaterThan(0)

    await store.stop()
    expect(store.state).toBe('stopped')
    const count = store.results.length
    await wait(300)
    expect(store.results).toHaveLength(count)
    await store.dispose()
  })

  it('外部カメラ: 探す → つなぐ → 読み取る → 端末カメラに切り替えると外部カメラは止まる', async () => {
    setActivePinia(createPinia())
    const store = defineScannerStore(createCapacitorScannerPort())()
    await store.init(KEYS)
    store.options = { intervalMs: 100, errorRate: 0 }

    store.selectSource('external')
    await store.discover()
    await wait(400)
    expect(store.devices.length).toBeGreaterThan(0)

    await store.connect(store.devices[0].id)
    await wait(400)
    expect(store.connection.state).toBe('connected')

    await store.start()
    await wait(250)
    expect(store.activeSource).toBe('external')
    expect(store.results[0]).toMatchObject({ source: 'external', deviceId: store.devices[0].id })

    store.selectSource('builtin')
    await store.start()
    expect(store.activeSource).toBe('builtin')
    await wait(250)
    expect(store.results[0].source).toBe('builtin')

    await store.stop()
    await store.disconnect()
    expect(store.connection.state).toBe('disconnected')
    await store.dispose()
  })
})
