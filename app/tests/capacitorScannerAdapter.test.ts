import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { MockScannerPlugin, PermissionStatus } from 'capacitor-mock-scanner'
import { createCapacitorScannerPort } from '@/infrastructure/capacitorScannerAdapter'
import type {
  ConnectionChange,
  ExternalDevice,
  ScanItemInput,
  ScannerError,
  ScannerSource,
  ScannerState,
} from '@/domain/scanner'

type Listener = (data: unknown) => void

/** テスト用の偽プラグイン。addListener で登録された関数を emit で呼べる。 */
const createFakePlugin = () => {
  const listeners = new Map<string, Listener[]>()
  const plugin = {
    getSdkInfo: vi.fn(async () => ({ builtin: { version: '1.0.0' }, external: { version: '2.0.0' } })),
    initialize: vi.fn(async () => {}),
    startScan: vi.fn(async () => {}),
    stopScan: vi.fn(async () => {}),
    startDiscovery: vi.fn(async () => {}),
    stopDiscovery: vi.fn(async () => {}),
    connect: vi.fn(async () => {}),
    disconnect: vi.fn(async () => {}),
    checkPermissions: vi.fn(async (): Promise<PermissionStatus> => ({ camera: 'granted', bluetooth: 'granted' })),
    requestPermissions: vi.fn(async (): Promise<PermissionStatus> => ({ camera: 'granted', bluetooth: 'granted' })),
    addListener: vi.fn(async (event: string, fn: Listener) => {
      listeners.set(event, [...(listeners.get(event) ?? []), fn])
      return { remove: async () => {} }
    }),
    removeAllListeners: vi.fn(async () => {
      listeners.clear()
    }),
  }
  const emit = (event: string, data: unknown) => listeners.get(event)?.forEach((fn) => fn(data))
  return { plugin: plugin as unknown as MockScannerPlugin & typeof plugin, emit }
}

describe('createCapacitorScannerPort', () => {
  let fake: ReturnType<typeof createFakePlugin>

  beforeEach(() => {
    fake = createFakePlugin()
  })

  it('initialize は source 付きで plugin.initialize を呼んだ後に getSdkInfo を呼び、そのカメラの { sdkVersion } を返す', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.initialize('external', 'BLE-LAB-0001')).resolves.toEqual({ sdkVersion: '2.0.0' })
    expect(fake.plugin.initialize).toHaveBeenCalledWith({ source: 'external', licenseKey: 'BLE-LAB-0001' })
    expect(fake.plugin.initialize.mock.invocationCallOrder[0]).toBeLessThan(
      fake.plugin.getSdkInfo.mock.invocationCallOrder[0],
    )
  })

  it('initialize の失敗は同じ code と message の ScannerError になる', async () => {
    fake.plugin.initialize.mockRejectedValueOnce(
      Object.assign(new Error('ライセンスキーが不正です'), { code: 'E_LICENSE_INVALID' }),
    )
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.initialize('builtin', 'x')).rejects.toEqual({ code: 'E_LICENSE_INVALID', message: 'ライセンスキーが不正です' })
  })

  it('scanResult の scannedAt（ISO 文字列）は Date に変換され、source と deviceId はそのまま届く', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    const received: ScanItemInput[] = []
    port.onResult((item) => received.push(item))
    await Promise.resolve()
    fake.emit('scanResult', { value: 'A8F3K2QZ', format: 'qr', scannedAt: '2026-12-13T00:00:00.123Z', source: 'builtin' })
    fake.emit('scanResult', {
      value: 'EXT-1',
      format: 'datamatrix',
      scannedAt: '2026-12-13T00:00:00.123Z',
      source: 'external',
      deviceId: 'AA:BB',
    })
    expect(received).toEqual([
      { value: 'A8F3K2QZ', format: 'qr', scannedAt: new Date('2026-12-13T00:00:00.123Z'), source: 'builtin' },
      {
        value: 'EXT-1',
        format: 'datamatrix',
        scannedAt: new Date('2026-12-13T00:00:00.123Z'),
        source: 'external',
        deviceId: 'AA:BB',
      },
    ])
  })

  it('scanError と scanStateChange はそのままの形で届く', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    const errors: ScannerError[] = []
    const states: Array<[ScannerState, ScannerSource]> = []
    port.onError((e) => errors.push(e))
    port.onStateChange((s, source) => states.push([s, source]))
    fake.emit('scanError', { source: 'builtin', code: 'E_SENSOR_TIMEOUT', message: '一時的に読み取れませんでした' })
    fake.emit('scanStateChange', { source: 'external', state: 'scanning' })
    expect(errors).toEqual([{ code: 'E_SENSOR_TIMEOUT', message: '一時的に読み取れませんでした' }])
    expect(states).toEqual([['scanning', 'external']])
  })

  it('start は source と { intervalMs, errorRate } をそのまま渡す', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await port.start('external', { intervalMs: 500, errorRate: 0.2 })
    expect(fake.plugin.startScan).toHaveBeenCalledWith({ source: 'external', intervalMs: 500, errorRate: 0.2 })
  })

  it('start の失敗は同じ code と message の ScannerError になる', async () => {
    fake.plugin.startScan.mockRejectedValueOnce(
      Object.assign(new Error('カメラの許可がありません'), { code: 'PERMISSION_DENIED' }),
    )
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.start('builtin', { intervalMs: 1000, errorRate: 0.1 })).rejects.toEqual({
      code: 'PERMISSION_DENIED',
      message: 'カメラの許可がありません',
    })
  })

  it('code のないエラーは code UNKNOWN になる', async () => {
    fake.plugin.startScan.mockRejectedValueOnce(new Error('boom'))
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.start('builtin', { intervalMs: 1000, errorRate: 0.1 })).rejects.toEqual({ code: 'UNKNOWN', message: 'boom' })
  })

  it('ensurePermission は granted なら requestPermissions を呼ばずに true', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.ensurePermission('builtin')).resolves.toBe(true)
    expect(fake.plugin.requestPermissions).not.toHaveBeenCalled()
  })

  it.each([
    { check: 'prompt', request: 'granted', expected: true },
    { check: 'prompt', request: 'denied', expected: false },
    { check: 'prompt-with-rationale', request: 'granted', expected: true },
    { check: 'denied', request: 'denied', expected: false },
    { check: 'denied', request: 'granted', expected: true },
  ] as const)('ensurePermission は check=$check なら requestPermissions($request) の結果で決める', async (c) => {
    fake.plugin.checkPermissions.mockResolvedValueOnce({ camera: c.check, bluetooth: 'granted' })
    fake.plugin.requestPermissions.mockResolvedValueOnce({ camera: c.request, bluetooth: 'granted' })
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.ensurePermission('builtin')).resolves.toBe(c.expected)
    expect(fake.plugin.requestPermissions).toHaveBeenCalledWith({ permissions: ['camera'] })
  })

  it('外部カメラの ensurePermission は bluetooth の権限を見て、bluetooth だけを求める', async () => {
    fake.plugin.checkPermissions.mockResolvedValueOnce({ camera: 'granted', bluetooth: 'prompt' })
    fake.plugin.requestPermissions.mockResolvedValueOnce({ camera: 'granted', bluetooth: 'denied' })
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.ensurePermission('external')).resolves.toBe(false)
    expect(fake.plugin.requestPermissions).toHaveBeenCalledWith({ permissions: ['bluetooth'] })
  })

  it('外部カメラのメソッドはそのままプラグインに渡り、失敗は ScannerError になる', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await port.startDiscovery()
    await port.stopDiscovery()
    await port.connect('AA:BB')
    await port.disconnect()
    expect(fake.plugin.startDiscovery).toHaveBeenCalledTimes(1)
    expect(fake.plugin.stopDiscovery).toHaveBeenCalledTimes(1)
    expect(fake.plugin.connect).toHaveBeenCalledWith({ deviceId: 'AA:BB' })
    expect(fake.plugin.disconnect).toHaveBeenCalledTimes(1)

    fake.plugin.connect.mockRejectedValueOnce(
      Object.assign(new Error('カメラが見つかりません'), { code: 'E_DEVICE_NOT_FOUND' }),
    )
    await expect(port.connect('XX')).rejects.toEqual({ code: 'E_DEVICE_NOT_FOUND', message: 'カメラが見つかりません' })
  })

  it('deviceFound・discoveryFinish・connectionStateChange はアプリの形で届く', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    const devices: ExternalDevice[] = []
    const connections: ConnectionChange[] = []
    let finished = 0
    port.onDeviceFound((d) => devices.push(d))
    port.onDiscoveryFinish(() => finished++)
    port.onConnectionChange((c) => connections.push(c))
    fake.emit('deviceFound', { deviceId: 'AA:BB', name: 'Cam', rssi: -50 })
    fake.emit('discoveryFinish', {})
    fake.emit('connectionStateChange', { state: 'connected', deviceId: 'AA:BB' })
    fake.emit('connectionStateChange', { state: 'disconnected', deviceId: 'AA:BB', reason: 'linkLost' })
    expect(devices).toEqual([{ id: 'AA:BB', name: 'Cam', rssi: -50 }])
    expect(finished).toBe(1)
    expect(connections).toEqual([
      { state: 'connected', deviceId: 'AA:BB' },
      { state: 'disconnected', deviceId: 'AA:BB', reason: 'linkLost' },
    ])
  })

  it('stop は stopScan を呼ぶ', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await port.stop()
    expect(fake.plugin.stopScan).toHaveBeenCalledTimes(1)
  })

  it('dispose は removeAllListeners を呼ぶ', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await port.dispose()
    expect(fake.plugin.removeAllListeners).toHaveBeenCalledTimes(1)
  })
})
