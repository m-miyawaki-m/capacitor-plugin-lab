import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { MockScannerPlugin, PermissionStatus } from 'capacitor-mock-scanner'
import { createCapacitorScannerPort } from '@/infrastructure/capacitorScannerAdapter'
import type { ScanItemInput, ScannerError, ScannerState } from '@/domain/scanner'

type Listener = (data: unknown) => void

/** テスト用の偽プラグイン。addListener で登録された関数を emit で呼べる。 */
const createFakePlugin = () => {
  const listeners = new Map<string, Listener[]>()
  const plugin = {
    getSdkInfo: vi.fn(async () => ({ version: '1.0.0' })),
    initialize: vi.fn(async () => {}),
    startScan: vi.fn(async () => {}),
    stopScan: vi.fn(async () => {}),
    checkPermissions: vi.fn(async (): Promise<PermissionStatus> => ({ camera: 'granted' })),
    requestPermissions: vi.fn(async (): Promise<PermissionStatus> => ({ camera: 'granted' })),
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

  it('initialize は plugin.initialize の後に getSdkInfo を呼び、{ sdkVersion } を返す', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.initialize('MOCK-LAB-0001')).resolves.toEqual({ sdkVersion: '1.0.0' })
    expect(fake.plugin.initialize).toHaveBeenCalledWith({ licenseKey: 'MOCK-LAB-0001' })
    expect(fake.plugin.initialize.mock.invocationCallOrder[0]).toBeLessThan(
      fake.plugin.getSdkInfo.mock.invocationCallOrder[0],
    )
  })

  it('initialize の失敗は同じ code と message の ScannerError になる', async () => {
    fake.plugin.initialize.mockRejectedValueOnce(
      Object.assign(new Error('ライセンスキーが不正です'), { code: 'E_LICENSE_INVALID' }),
    )
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.initialize('x')).rejects.toEqual({ code: 'E_LICENSE_INVALID', message: 'ライセンスキーが不正です' })
  })

  it('scanResult の scannedAt（ISO 文字列）は Date に変換される', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    const received: ScanItemInput[] = []
    port.onResult((item) => received.push(item))
    await Promise.resolve()
    fake.emit('scanResult', { value: 'A8F3K2QZ', format: 'qr', scannedAt: '2026-12-13T00:00:00.123Z' })
    expect(received).toEqual([{ value: 'A8F3K2QZ', format: 'qr', scannedAt: new Date('2026-12-13T00:00:00.123Z') }])
  })

  it('scanError と scanStateChange はそのままの形で届く', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    const errors: ScannerError[] = []
    const states: ScannerState[] = []
    port.onError((e) => errors.push(e))
    port.onStateChange((s) => states.push(s))
    fake.emit('scanError', { code: 'E_SENSOR_TIMEOUT', message: '一時的に読み取れませんでした' })
    fake.emit('scanStateChange', { state: 'scanning' })
    expect(errors).toEqual([{ code: 'E_SENSOR_TIMEOUT', message: '一時的に読み取れませんでした' }])
    expect(states).toEqual(['scanning'])
  })

  it('start は { intervalMs, errorRate } をそのまま渡す', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await port.start({ intervalMs: 500, errorRate: 0.2 })
    expect(fake.plugin.startScan).toHaveBeenCalledWith({ intervalMs: 500, errorRate: 0.2 })
  })

  it('start の失敗は同じ code と message の ScannerError になる', async () => {
    fake.plugin.startScan.mockRejectedValueOnce(
      Object.assign(new Error('カメラの許可がありません'), { code: 'PERMISSION_DENIED' }),
    )
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.start({ intervalMs: 1000, errorRate: 0.1 })).rejects.toEqual({
      code: 'PERMISSION_DENIED',
      message: 'カメラの許可がありません',
    })
  })

  it('code のないエラーは code UNKNOWN になる', async () => {
    fake.plugin.startScan.mockRejectedValueOnce(new Error('boom'))
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.start({ intervalMs: 1000, errorRate: 0.1 })).rejects.toEqual({ code: 'UNKNOWN', message: 'boom' })
  })

  it('ensurePermission は granted なら requestPermissions を呼ばずに true', async () => {
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.ensurePermission()).resolves.toBe(true)
    expect(fake.plugin.requestPermissions).not.toHaveBeenCalled()
  })

  it.each([
    { check: 'prompt', request: 'granted', expected: true },
    { check: 'prompt', request: 'denied', expected: false },
    { check: 'prompt-with-rationale', request: 'granted', expected: true },
    { check: 'denied', request: 'denied', expected: false },
    { check: 'denied', request: 'granted', expected: true },
  ] as const)('ensurePermission は check=$check なら requestPermissions($request) の結果で決める', async (c) => {
    fake.plugin.checkPermissions.mockResolvedValueOnce({ camera: c.check })
    fake.plugin.requestPermissions.mockResolvedValueOnce({ camera: c.request })
    const port = createCapacitorScannerPort(fake.plugin)
    await expect(port.ensurePermission()).resolves.toBe(c.expected)
    expect(fake.plugin.requestPermissions).toHaveBeenCalledTimes(1)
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
