// ブラウザ用の実装（ExternalReaderWeb）が、Java の空実装と同じ約束で動くことを確かめる。
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ExternalReaderWeb, STUB_DELAY_MS, STUB_DEVICE } from '@/externalreader/ExternalReaderWeb'

describe('ExternalReaderWeb', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => vi.useRealTimers())

  it('初期化の前は E_NOT_INITIALIZED、source が不正なら E_INVALID_SOURCE', async () => {
    const web = new ExternalReaderWeb()
    await expect(web.startRead({ source: 'camera' })).rejects.toMatchObject({ code: 'E_NOT_INITIALIZED' })
    await expect(web.initialize({ source: 'x' as never, licenseKey: 'K' })).rejects.toMatchObject({
      code: 'E_INVALID_SOURCE',
    })
  })

  it('カメラ: reading → 決まった値が 1 件 → stopped', async () => {
    const web = new ExternalReaderWeb()
    const events: string[] = []
    await web.addListener('readStateChange', (c) => events.push(`${c.source}:${c.state}`))
    await web.addListener('readResult', (r) => events.push(`result:${r.value}`))
    await web.initialize({ source: 'camera', licenseKey: 'K' })
    await web.startRead({ source: 'camera' })
    await vi.advanceTimersByTimeAsync(STUB_DELAY_MS)
    await web.stopRead()
    expect(events).toEqual(['camera:reading', 'result:STUB-CAMERA-0001', 'camera:stopped'])
  })

  it('付属機器: つながる前は E_NOT_CONNECTED、つないだら deviceId 付きの結果が届く', async () => {
    const web = new ExternalReaderWeb()
    const results: unknown[] = []
    await web.addListener('readResult', (r) => results.push(r))
    await web.initialize({ source: 'device', licenseKey: 'K' })
    await expect(web.startRead({ source: 'device' })).rejects.toMatchObject({ code: 'E_NOT_CONNECTED' })
    const { devices } = await web.findDevices()
    await web.connect({ deviceId: devices[0].deviceId })
    await web.startRead({ source: 'device' })
    await vi.advanceTimersByTimeAsync(STUB_DELAY_MS)
    expect(results).toMatchObject([{ value: 'STUB-DEVICE-0001', source: 'device', deviceId: STUB_DEVICE.deviceId }])
  })

  it('別の SDK で開始すると、前の SDK が先に止まる', async () => {
    const web = new ExternalReaderWeb()
    const states: string[] = []
    await web.addListener('readStateChange', (c) => states.push(`${c.source}:${c.state}`))
    await web.initialize({ source: 'camera', licenseKey: 'K' })
    await web.initialize({ source: 'device', licenseKey: 'K' })
    await web.connect({ deviceId: STUB_DEVICE.deviceId })
    await web.startRead({ source: 'camera' })
    await web.startRead({ source: 'device' })
    expect(states).toEqual(['camera:reading', 'camera:stopped', 'device:reading'])
  })

  it('disconnect は読み取りを止めてから requested で切る', async () => {
    const web = new ExternalReaderWeb()
    const events: string[] = []
    await web.addListener('readStateChange', (c) => events.push(`${c.source}:${c.state}`))
    await web.addListener('connectionChange', (c) => events.push(`${c.state}:${c.reason ?? ''}`))
    await web.initialize({ source: 'device', licenseKey: 'K' })
    await web.connect({ deviceId: STUB_DEVICE.deviceId })
    await web.startRead({ source: 'device' })
    await web.disconnect()
    expect(events).toEqual(['connected:', 'device:reading', 'device:stopped', 'disconnected:requested'])
  })
})
