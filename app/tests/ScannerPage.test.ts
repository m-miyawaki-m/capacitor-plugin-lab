import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { h as render } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createVuetify } from 'vuetify'
import { VApp } from 'vuetify/components'
import { FakeScannerPort } from './fakeScannerPort'

// 画面は composition.ts の useScannerStore だけを使う。ここで偽のポートを持つ store に差し替える。
const h = vi.hoisted(() => ({ port: null as unknown as InstanceType<typeof FakeScannerPort> }))
vi.mock('@/composition', async () => {
  const { defineScannerStore } = await import('@/stores/scanner')
  const { FakeScannerPort } = await import('./fakeScannerPort')
  h.port = new FakeScannerPort()
  return { useScannerStore: defineScannerStore(h.port) }
})

import ScannerPage from '@/pages/ScannerPage.vue'

const mountPage = async () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  // v-app-bar などのレイアウト部品は v-app の中でしか描画できないので、v-app で包んでマウントする。
  const wrapper = mount(
    { render: () => render(VApp, () => render(ScannerPage)) },
    { global: { plugins: [pinia, createVuetify()] }, attachTo: document.body },
  )
  await flushPromises()
  return wrapper
}

describe('ScannerPage', () => {
  beforeEach(() => {
    vi.stubEnv('VITE_SCANNER_LICENSE_KEY', 'MOCK-LAB-0001')
    vi.stubEnv('VITE_EXTERNAL_SCANNER_LICENSE_KEY', 'BLE-LAB-0001')
    Object.assign(h.port, new FakeScannerPort())
  })

  afterEach(() => {
    vi.unstubAllEnvs()
    document.body.innerHTML = ''
  })

  it('マウント時に 2 つのライセンスキーで init し、両方の SDK バージョンが表示される', async () => {
    const wrapper = await mountPage()
    expect(h.port.initializeCalls).toEqual([
      ['builtin', 'MOCK-LAB-0001'],
      ['external', 'BLE-LAB-0001'],
    ])
    expect(wrapper.get('[data-testid="sdk-versions"]').text()).toBe('端末 v1.0.0 / 外部 v2.0.0')
  })

  it('開始ボタンを押すと port.start が呼ばれ、scanning 中は開始ボタンが disabled', async () => {
    const wrapper = await mountPage()
    const startButton = () => wrapper.get('[data-testid="start"]')
    expect(startButton().attributes('disabled')).toBeUndefined()

    await startButton().trigger('click')
    await flushPromises()
    expect(h.port.startCalls).toEqual([['builtin', { intervalMs: 1000, errorRate: 0.1 }]])

    h.port.emitState('scanning')
    await flushPromises()
    expect(startButton().attributes('disabled')).toBeDefined()
    expect(wrapper.get('[data-testid="state"]').text()).toContain('SCANNING')
  })

  it('結果が届くと一覧に値と形式が出る', async () => {
    const wrapper = await mountPage()
    h.port.emitResult({ value: 'A8F3K2QZ', format: 'qr', scannedAt: new Date(), source: 'builtin' })
    await flushPromises()
    const list = wrapper.get('[data-testid="results"]').text()
    expect(list).toContain('A8F3K2QZ')
    expect(list).toContain('QR')
  })

  it('permissionDenied のとき「許可を求める」ボタンが出て、押すと ensurePermission が呼ばれる', async () => {
    h.port.permission.builtin = false
    const wrapper = await mountPage()
    expect(wrapper.find('[data-testid="request-permission"]').exists()).toBe(false)

    await wrapper.get('[data-testid="start"]').trigger('click')
    await flushPromises()
    const button = wrapper.get('[data-testid="request-permission"]')
    expect(button.text()).toContain('許可を求める')

    h.port.permission.builtin = true
    await button.trigger('click')
    await flushPromises()
    expect(h.port.ensurePermissionCalls).toEqual(['builtin', 'builtin'])
    expect(wrapper.find('[data-testid="request-permission"]').exists()).toBe(false)
  })

  it('lastError のメッセージが表示される', async () => {
    const wrapper = await mountPage()
    h.port.emitError({ code: 'E_SENSOR_TIMEOUT', message: '一時的に読み取れませんでした' })
    await flushPromises()
    expect(document.body.textContent).toContain('一時的に読み取れませんでした')
    wrapper.unmount()
  })

  it('ライセンスキーが不正なら開始ボタンは押せず、エラーが表示される', async () => {
    h.port.initializeErrors.builtin = { code: 'E_LICENSE_INVALID', message: 'ライセンスキーが不正です' }
    const wrapper = await mountPage()
    expect(wrapper.get('[data-testid="start"]').attributes('disabled')).toBeDefined()
    expect(document.body.textContent).toContain('ライセンスキーが不正です')
  })

  it('外部カメラを選ぶと接続の欄が出て、探す → 接続 → 開始の順に進められる', async () => {
    const wrapper = await mountPage()
    expect(wrapper.find('[data-testid="connection"]').exists()).toBe(false)

    await wrapper.get('[data-testid="source-external"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="connection"]').text()).toBe('未接続')
    // つながるまでは開始できない
    expect(wrapper.get('[data-testid="start"]').attributes('disabled')).toBeDefined()

    await wrapper.get('[data-testid="discover"]').trigger('click')
    await flushPromises()
    expect(h.port.startDiscoveryCalls).toBe(1)
    h.port.emitDevice({ id: 'AA:BB:CC:00:00:01', name: 'Mock BLE Camera 01', rssi: -48 })
    await flushPromises()
    expect(wrapper.get('[data-testid="devices"]').text()).toContain('Mock BLE Camera 01')

    await wrapper.get('[data-testid="connect-AA:BB:CC:00:00:01"]').trigger('click')
    await flushPromises()
    expect(h.port.connectCalls).toEqual(['AA:BB:CC:00:00:01'])
    h.port.emitConnection({ state: 'connected', deviceId: 'AA:BB:CC:00:00:01' })
    await flushPromises()
    expect(wrapper.get('[data-testid="connection"]').text()).toBe('接続済み')

    await wrapper.get('[data-testid="start"]').trigger('click')
    await flushPromises()
    expect(h.port.startCalls).toEqual([['external', { intervalMs: 1000, errorRate: 0.1 }]])

    await wrapper.get('[data-testid="disconnect"]').trigger('click')
    await flushPromises()
    expect(h.port.disconnectCalls).toBe(1)
  })

  it('読み取り中は、どちらのカメラで読み取っているかが出る', async () => {
    const wrapper = await mountPage()
    h.port.emitState('scanning', 'external')
    await flushPromises()
    expect(wrapper.get('[data-testid="active-source"]').text()).toContain('外部カメラ')
  })

  it('アンマウント時に dispose する', async () => {
    const wrapper = await mountPage()
    wrapper.unmount()
    await flushPromises()
    expect(h.port.disposeCalls).toBe(1)
  })
})
