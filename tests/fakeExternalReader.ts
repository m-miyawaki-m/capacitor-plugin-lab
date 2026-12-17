// テスト用の偽物の ExternalReader。呼ばれたメソッドを記録し、イベントを好きなときに流せる。
import { vi } from 'vitest'
import type { PermissionState, PluginListenerHandle } from '@capacitor/core'
import type {
  ConnectionChange,
  ExternalReaderPlugin,
  ReadError,
  ReadResult,
  ReadStateChange,
} from '@/externalreader'

type Events = {
  readResult: ReadResult
  readError: ReadError
  readStateChange: ReadStateChange
  connectionChange: ConnectionChange
}

export function createFakeExternalReader() {
  const listeners: { [K in keyof Events]?: ((e: Events[K]) => void)[] } = {}
  const permissions = { camera: 'granted' as PermissionState, bluetooth: 'granted' as PermissionState }

  const plugin = {
    getSdkInfo: vi.fn(async () => ({ camera: '1.0.0', device: '2.0.0' })),
    initialize: vi.fn(async () => {}),
    startRead: vi.fn(async () => {}),
    stopRead: vi.fn(async () => {}),
    findDevices: vi.fn(async () => ({ devices: [{ deviceId: 'D1', name: 'Device 1', rssi: -40 }] })),
    connect: vi.fn(async () => {}),
    disconnect: vi.fn(async () => {}),
    checkPermissions: vi.fn(async () => ({ ...permissions })),
    requestPermissions: vi.fn(async () => ({ ...permissions })),
    addListener: vi.fn(async (name: keyof Events, cb: (e: never) => void): Promise<PluginListenerHandle> => {
      ;(listeners[name] ??= []).push(cb as never)
      return { remove: async () => {} }
    }),
    removeAllListeners: vi.fn(async () => {
      for (const k of Object.keys(listeners)) delete listeners[k as keyof Events]
    }),
  }

  return {
    plugin: plugin as unknown as ExternalReaderPlugin & typeof plugin,
    permissions,
    /** ネイティブからイベントが届いたことにする */
    emit<K extends keyof Events>(name: K, event: Events[K]) {
      for (const cb of listeners[name] ?? []) (cb as (e: Events[K]) => void)(event)
    },
  }
}
