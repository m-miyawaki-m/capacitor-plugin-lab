import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { h as render } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createVuetify } from 'vuetify'
import { VApp } from 'vuetify/components'
import type { createFakeExternalReader } from './fakeExternalReader'

// 画面は store 経由で ExternalReader を使う。@/externalreader の ExternalReader だけを偽物に差し替える。
const h = vi.hoisted(() => ({ fake: null as unknown as ReturnType<typeof createFakeExternalReader> }))
vi.mock('@/externalreader', async (importOriginal) => {
  const { createFakeExternalReader } = await import('./fakeExternalReader')
  h.fake = createFakeExternalReader()
  return { ...(await importOriginal<typeof import('@/externalreader')>()), ExternalReader: h.fake.plugin }
})

import ReaderPage from '@/pages/ReaderPage.vue'

const mountPage = async () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  // v-app-bar などのレイアウト部品は v-app の中でしか描画できないので、v-app で包んでマウントする。
  const wrapper = mount(
    { render: () => render(VApp, () => render(ReaderPage)) },
    { global: { plugins: [pinia, createVuetify()] }, attachTo: document.body },
  )
  await flushPromises()
  return wrapper
}

describe('ReaderPage', () => {
  beforeEach(() => {
    vi.stubEnv('VITE_CAMERA_SDK_LICENSE_KEY', 'CAM-KEY')
    vi.stubEnv('VITE_DEVICE_SDK_LICENSE_KEY', 'DEV-KEY')
    vi.clearAllMocks()
  })

  afterEach(() => {
    vi.unstubAllEnvs()
    document.body.innerHTML = ''
  })

  it('マウント時に 2 つのライセンスキーで初期化し、SDK のバージョンを出す', async () => {
    const wrapper = await mountPage()
    expect(h.fake.plugin.initialize).toHaveBeenCalledWith({ source: 'camera', licenseKey: 'CAM-KEY' })
    expect(h.fake.plugin.initialize).toHaveBeenCalledWith({ source: 'device', licenseKey: 'DEV-KEY' })
    expect(wrapper.get('[data-testid="sdk-versions"]').text()).toBe('カメラ 1.0.0 / 付属機器 2.0.0')
    wrapper.unmount()
  })

  it('開始で startRead を呼び、届いた結果が一覧に並ぶ', async () => {
    const wrapper = await mountPage()
    await wrapper.get('[data-testid="start"]').trigger('click')
    await flushPromises()
    expect(h.fake.plugin.startRead).toHaveBeenCalledWith({ source: 'camera' })

    h.fake.emit('readStateChange', { source: 'camera', state: 'reading' })
    h.fake.emit('readResult', { value: 'HELLO', format: 'qr', readAt: '2026-12-17T00:00:00Z', source: 'camera' })
    await flushPromises()
    expect(wrapper.get('[data-testid="state"]').text()).toContain('カメラで読み取り中')
    expect(wrapper.get('[data-testid="results"]').text()).toContain('HELLO')
    wrapper.unmount()
  })

  it('付属機器を選ぶと、探す → 接続ができる', async () => {
    const wrapper = await mountPage()
    await wrapper.get('[data-testid="source-device"]').trigger('click')
    await wrapper.get('[data-testid="find"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="connect-D1"]').trigger('click')
    await flushPromises()
    expect(h.fake.plugin.connect).toHaveBeenCalledWith({ deviceId: 'D1' })
    wrapper.unmount()
  })
})
