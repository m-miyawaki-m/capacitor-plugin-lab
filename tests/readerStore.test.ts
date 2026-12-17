import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { defineReaderStore, LINK_LOST, MAX_RESULTS } from '@/stores/reader'
import { readerException } from '@/externalreader'
import { createFakeExternalReader } from './fakeExternalReader'

const KEYS = { camera: 'CAM', device: 'DEV' }

async function setup() {
  const fake = createFakeExternalReader()
  const store = defineReaderStore(fake.plugin)()
  await store.init(KEYS)
  return { fake, store }
}

describe('reader store', () => {
  beforeEach(() => setActivePinia(createPinia()))

  it('init でリスナーを先に登録し、2 つの SDK を初期化する', async () => {
    const { fake, store } = await setup()
    expect(fake.plugin.addListener.mock.invocationCallOrder[0]).toBeLessThan(
      fake.plugin.initialize.mock.invocationCallOrder[0],
    )
    expect(fake.plugin.initialize).toHaveBeenCalledWith({ source: 'camera', licenseKey: 'CAM' })
    expect(fake.plugin.initialize).toHaveBeenCalledWith({ source: 'device', licenseKey: 'DEV' })
    expect(store.initialized).toEqual({ camera: true, device: true })
    expect(store.sdkInfo).toEqual({ camera: '1.0.0', device: '2.0.0' })
  })

  it('片方の初期化が失敗しても、もう片方は使える', async () => {
    const fake = createFakeExternalReader()
    fake.plugin.initialize.mockImplementationOnce(async () => {
      throw readerException('E_LICENSE_INVALID', 'bad')
    })
    const store = defineReaderStore(fake.plugin)()
    await store.init(KEYS)
    expect(store.initialized).toEqual({ camera: false, device: true })
    expect(store.lastError?.code).toBe('E_LICENSE_INVALID')
  })

  it('カメラで開始すると startRead を呼び、届いた状態と結果を映す', async () => {
    const { fake, store } = await setup()
    await store.start()
    expect(fake.plugin.startRead).toHaveBeenCalledWith({ source: 'camera' })
    fake.emit('readStateChange', { source: 'camera', state: 'reading' })
    fake.emit('readResult', { value: 'A', format: 'qr', readAt: '2026-12-17T00:00:00Z', source: 'camera' })
    expect(store.reading).toBe('camera')
    expect(store.results[0]).toMatchObject({ id: 1, value: 'A' })
  })

  it('結果は新しい順に最大 MAX_RESULTS 件', async () => {
    const { fake, store } = await setup()
    for (let i = 0; i < MAX_RESULTS + 5; i++) {
      fake.emit('readResult', { value: String(i), format: 'qr', readAt: '2026-12-17T00:00:00Z', source: 'camera' })
    }
    expect(store.results).toHaveLength(MAX_RESULTS)
    expect(store.results[0].value).toBe(String(MAX_RESULTS + 4))
  })

  it('切り替えでは「前の stopped → 次の reading」の順で届き、読み取り中の SDK が入れ替わる', async () => {
    const { fake, store } = await setup()
    fake.emit('readStateChange', { source: 'camera', state: 'reading' })
    fake.emit('readStateChange', { source: 'camera', state: 'stopped' })
    fake.emit('readStateChange', { source: 'device', state: 'reading' })
    expect(store.reading).toBe('device')
    // 古い stopped が遅れて届いても、今の SDK は消さない
    fake.emit('readStateChange', { source: 'camera', state: 'stopped' })
    expect(store.reading).toBe('device')
  })

  it('権限が無く、求めても拒否されたら開始しない', async () => {
    const { fake, store } = await setup()
    fake.permissions.camera = 'denied'
    await store.start()
    expect(fake.plugin.requestPermissions).toHaveBeenCalledWith({ permissions: ['camera'] })
    expect(fake.plugin.startRead).not.toHaveBeenCalled()
    expect(store.permissionDenied).toBe(true)
    expect(store.lastError?.code).toBe('PERMISSION_DENIED')
  })

  it('E_ALREADY_READING はエラーにせず、画面を読み取り中に合わせる', async () => {
    const { fake, store } = await setup()
    fake.plugin.startRead.mockImplementationOnce(async () => {
      throw readerException('E_ALREADY_READING', 'already')
    })
    await store.start()
    expect(store.reading).toBe('camera')
    expect(store.lastError).toBeNull()
  })

  it('付属機器は、つながるまで開始できない', async () => {
    const { fake, store } = await setup()
    store.selectSource('device')
    expect(store.canStart).toBe(false)
    await store.findDevices()
    expect(store.devices).toEqual([{ deviceId: 'D1', name: 'Device 1', rssi: -40 }])
    await store.connect('D1')
    expect(fake.plugin.connect).toHaveBeenCalledWith({ deviceId: 'D1' })
    fake.emit('connectionChange', { state: 'connected', deviceId: 'D1' })
    expect(store.connection).toEqual({ state: 'connected', deviceId: 'D1' })
    expect(store.canStart).toBe(true)
    await store.start()
    expect(fake.plugin.requestPermissions).not.toHaveBeenCalled()
    expect(fake.plugin.startRead).toHaveBeenCalledWith({ source: 'device' })
  })

  it('電波が切れたら未接続に戻し、LINK_LOST を出す', async () => {
    const { fake, store } = await setup()
    fake.emit('connectionChange', { state: 'connected', deviceId: 'D1' })
    fake.emit('readStateChange', { source: 'device', state: 'reading' })
    fake.emit('readStateChange', { source: 'device', state: 'stopped' })
    fake.emit('connectionChange', { state: 'disconnected', deviceId: 'D1', reason: 'linkLost' })
    expect(store.reading).toBeNull()
    expect(store.connection).toEqual({ state: 'disconnected', deviceId: null })
    expect(store.lastError).toEqual(LINK_LOST)
  })

  it('dispose でリスナーをすべて外す', async () => {
    const { fake, store } = await setup()
    await store.dispose()
    expect(fake.plugin.removeAllListeners).toHaveBeenCalled()
  })
})
