import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import Settings from './index.vue'
import { useSettingsStore } from '@/stores/settings'

/**
 * 行为测试：真的点「保存配置」/「重置配置」按钮，再读 localStorage 判断可观察结果。
 *
 * 保存/重置里是 setTimeout(() => proxy.$modal.closeLoading(), 1000)。
 * 曾经写成 setTimeout(proxy.$modal.closeLoading(), 1000)（传的是调用结果），
 * 浏览器里点击「保存配置」会抛 TypeError。这里保持普通 mock，并在下面用假定时器断言
 * closeLoading 真的被调用，防止这类「传错参」回归。
 */
const closeLoading = vi.fn()

const mountDrawer = () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  const wrapper = mount(Settings, {
    global: {
      plugins: [
        pinia,
        // bootstrap.ts 用 [ElementPlus, { locale: zhCn }] 安装：不传 locale 时 Element Plus
        // 默认英文，组件内文案会出现语言包差异
        [ElementPlus, { locale: zhCn }]
      ],
      config: {
        globalProperties: {
          $modal: { loading: vi.fn(), closeLoading }
        }
      }
    }
  })
  ;(wrapper.vm as unknown as { openSetting: () => void }).openSetting()
  return wrapper
}

const buttonByText = (wrapper: ReturnType<typeof mountDrawer>, text: string) =>
  wrapper.findAll('button').find(button => button.text().replace(/\s+/g, '') === text)

const clickButton = async (wrapper: ReturnType<typeof mountDrawer>, text: string) => {
  const button = buttonByText(wrapper, text)
  expect(button, `抽屉里应能找到「${text}」按钮`).toBeTruthy()
  await button!.trigger('click')
  await flushPromises()
}

const readLayoutSetting = () => JSON.parse(localStorage.getItem('layout-setting') || '{}')

describe('Settings 布局设置抽屉（行为）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    closeLoading.mockClear()
  })

  afterEach(() => {
    localStorage.clear()
  })

  it('不再渲染已移除的「界面主题」选择，主色控件仍在', async () => {
    const wrapper = mountDrawer()
    await flushPromises()

    expect(wrapper.text()).not.toContain('界面主题')
    expect(wrapper.find('.theme-select').exists()).toBe(false)
    expect(wrapper.find('.el-color-picker').exists()).toBe(true)
  })

  it('点击「保存配置」把当前布局开关写进 layout-setting', async () => {
    vi.useFakeTimers()
    try {
      const wrapper = mountDrawer()
      await flushPromises()
      const store = useSettingsStore()
      store.tagsView = false
      await clickButton(wrapper, '保存配置')

      const saved = readLayoutSetting()
      expect(saved.tagsView).toBe(false)
      expect(saved.sidebarLogo).toBe(store.sidebarLogo)
      expect(saved).not.toHaveProperty('appTheme')

      // 1s 后收起 loading 遮罩；若回调被写成调用结果，这里会抛 TypeError 而不是静默通过
      expect(closeLoading).not.toHaveBeenCalled()
      vi.advanceTimersByTime(1000)
      expect(closeLoading).toHaveBeenCalledTimes(1)
    } finally {
      vi.useRealTimers()
    }
  })

  it('保存的是点击那一刻的布局开关，之后修改不会改写已保存的 layout-setting', async () => {
    const wrapper = mountDrawer()
    await flushPromises()
    const store = useSettingsStore()
    store.tagsView = false
    await clickButton(wrapper, '保存配置')
    expect(readLayoutSetting().tagsView).toBe(false)

    store.tagsView = true
    expect(readLayoutSetting().tagsView).toBe(false)
  })

  it('点击「重置配置」同时清掉 layout-setting 与 admin-theme 缓存', async () => {
    localStorage.setItem('layout-setting', JSON.stringify({ tagsView: false }))
    localStorage.setItem('admin-theme', 'theme-dark')

    const wrapper = mountDrawer()
    await flushPromises()
    await clickButton(wrapper, '重置配置')

    expect(localStorage.getItem('layout-setting')).toBeNull()
    expect(localStorage.getItem('admin-theme')).toBeNull()
  })
})
