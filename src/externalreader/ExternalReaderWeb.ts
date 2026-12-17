// ブラウザ（npm run dev）用の実装。Java の空実装（android/app/src/stub）と同じ動きをする。
// Java には対応するクラスがない（Capacitor が Android ではこのクラスを使わない）。
import { WebPlugin } from '@capacitor/core'
import type { DeviceInfo } from './DeviceInfo'
import type { ExternalReaderPlugin, PermissionStatus } from './ExternalReaderPlugin'
import { readerException } from './ReaderException'
import type { ReaderSource } from './ReaderSource'
import type { ReadResult } from './ReadResult'
import type { SdkInfo } from './SdkInfo'

/** 結果が届くまでの時間（Java の空実装と同じ） */
export const STUB_DELAY_MS = 500
export const STUB_DEVICE: DeviceInfo = { deviceId: '00:00:00:00:00:01', name: 'Stub Device', rssi: -50 }

export class ExternalReaderWeb extends WebPlugin implements ExternalReaderPlugin {
  private initialized: Record<ReaderSource, boolean> = { camera: false, device: false }
  private reading: ReaderSource | null = null
  private connectedDeviceId: string | null = null
  private timer: ReturnType<typeof setTimeout> | null = null

  async getSdkInfo(): Promise<SdkInfo> {
    return { camera: '0.0.0-web', device: '0.0.0-web' }
  }

  async initialize(options: { source: ReaderSource; licenseKey: string }): Promise<void> {
    const source = this.requireSource(options?.source)
    if (!options.licenseKey) throw readerException('E_LICENSE_INVALID', 'ライセンスキーが空です')
    this.initialized[source] = true
  }

  async startRead(options: { source: ReaderSource }): Promise<void> {
    const source = this.requireSource(options?.source)
    if (!this.initialized[source]) throw readerException('E_NOT_INITIALIZED', 'SDK が初期化されていません')
    if (this.reading === source) throw readerException('E_ALREADY_READING', 'すでに読み取り中です')
    if (source === 'device' && !this.connectedDeviceId) {
      throw readerException('E_NOT_CONNECTED', '付属機器につながっていません')
    }
    this.endRead()
    this.reading = source
    this.notifyListeners('readStateChange', { source, state: 'reading' })
    this.timer = setTimeout(() => {
      const result: ReadResult = {
        value: source === 'camera' ? 'STUB-CAMERA-0001' : 'STUB-DEVICE-0001',
        format: 'qr',
        readAt: new Date().toISOString(),
        source,
        ...(source === 'device' && this.connectedDeviceId ? { deviceId: this.connectedDeviceId } : {}),
      }
      this.notifyListeners('readResult', result)
    }, STUB_DELAY_MS)
  }

  async stopRead(): Promise<void> {
    this.endRead()
  }

  async findDevices(): Promise<{ devices: DeviceInfo[] }> {
    if (!this.initialized.device) throw readerException('E_NOT_INITIALIZED', 'SDK が初期化されていません')
    return { devices: [{ ...STUB_DEVICE }] }
  }

  async connect(options: { deviceId: string }): Promise<void> {
    if (!this.initialized.device) throw readerException('E_NOT_INITIALIZED', 'SDK が初期化されていません')
    if (!options?.deviceId) throw readerException('E_INVALID_ARGUMENT', 'deviceId を指定してください')
    if (this.connectedDeviceId) throw readerException('E_ALREADY_CONNECTED', '付属機器にはすでにつながっています')
    if (options.deviceId !== STUB_DEVICE.deviceId) {
      throw readerException('E_DEVICE_NOT_FOUND', `付属機器が見つかりません: ${options.deviceId}`)
    }
    this.connectedDeviceId = options.deviceId
    this.notifyListeners('connectionChange', { state: 'connected', deviceId: options.deviceId })
  }

  async disconnect(): Promise<void> {
    if (!this.connectedDeviceId) return
    if (this.reading === 'device') this.endRead()
    const deviceId = this.connectedDeviceId
    this.connectedDeviceId = null
    this.notifyListeners('connectionChange', { state: 'disconnected', deviceId, reason: 'requested' })
  }

  async checkPermissions(): Promise<PermissionStatus> {
    return { camera: 'granted', bluetooth: 'granted' }
  }

  async requestPermissions(): Promise<PermissionStatus> {
    return { camera: 'granted', bluetooth: 'granted' }
  }

  private requireSource(source: unknown): ReaderSource {
    if (source !== 'camera' && source !== 'device') {
      throw readerException('E_INVALID_SOURCE', `source は camera か device を指定してください: ${String(source)}`)
    }
    return source
  }

  private endRead(): void {
    if (this.reading === null) return
    if (this.timer !== null) clearTimeout(this.timer)
    const source = this.reading
    this.timer = null
    this.reading = null
    this.notifyListeners('readStateChange', { source, state: 'stopped' })
  }
}
