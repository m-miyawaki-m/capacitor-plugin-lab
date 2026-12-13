import { describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { defineScannerStore } from '@/stores/scanner'
import { createCapacitorScannerPort } from '@/infrastructure/capacitorScannerAdapter'

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms))

// 偽物を使わず、store → アダプター → 本物のプラグイン（ブラウザ用の実装）までつないで確かめる。
describe('Web 実装との結合', () => {
  it('開始すると結果が届き、停止すると stopped になって結果が止まる', async () => {
    setActivePinia(createPinia())
    const store = defineScannerStore(createCapacitorScannerPort())()
    await store.init('MOCK-LAB-0001')
    expect(store.sdkVersion).toBe('1.0.0-web')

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
})
