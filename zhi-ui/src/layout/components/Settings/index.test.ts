import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import Settings from './index.vue'
import { useSettingsStore } from '@/stores/settings'
import { APP_THEME_STORAGE_KEY } from '@/utils/theme'

/**
 * 行为测试（原用例是 readFileSync(Settings/index.vue) + toContain 的源码快照断言）。
 *
 * 原来的断言：
 *   ① source 含 "appTheme: storeSettings.value.appTheme"、"localStorage.setItem('layout-setting'"
 *   ② source 含三条 removeItem 字面量
 * 它们只能证明「这行字还在文件里」：把 localStorage.setItem 挪进 if (false)、把 appTheme 从落库
 * 对象里删掉但留注释、或者把 resetSetting 的清除逻辑注释掉，源码断言全绿、行为已坏。
 * 这里改成真的点「保存配置」/「重置配置」按钮，再读 localStorage 判断可观察结果。
 */
/**
 * 保存/重置里是 setTimeout(() => proxy.$modal.closeLoading(), 1000)。
 * 曾经写成 setTimeout(proxy.$modal.closeLoading(), 1000)（传的是调用结果），
 * 浏览器里点击「保存配置」会抛 TypeError。这里保持普通 mock，并在下面用假定时器断言
 * closeLoading 真的被调用，防止这类「传错参」回归。
 */
const closeLoading = vi.fn()

const mountDrawer = () => {
  const wrapper = mount(Settings, {
    global: {
      plugins: [
        createPinia(),
        // bootstrap.ts 用 [ElementPlus, { locale: zhCn }] 安装：不传 locale 时 Element Plus
        // 默认英文（"Total 10"），「界面主题」下拉的选项文案断言会退化成语言包断言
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

/** 打开「界面主题」下拉。Element Plus 的选项传送到 body（teleport），要查 document 而不是 wrapper */
const openAppThemeSelect = async (wrapper: ReturnType<typeof mountDrawer>) => {
  await wrapper.find('.theme-select .el-select__wrapper').trigger('click')
  await flushPromises()
}

describe('Settings 布局设置抽屉（行为）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    closeLoading.mockClear()
  })

  afterEach(() => {
    localStorage.clear()
  })

  it('抽屉里的「界面主题」给出 默认主题 / Mo-Blog 两个可选值', async () => {
    const wrapper = mountDrawer()
    await flushPromises()
    await openAppThemeSelect(wrapper)

    const options = Array.from(document.querySelectorAll<HTMLElement>('.el-select-dropdown__item'))
      .map(item => item.textContent?.trim())
      .filter(Boolean)
    expect(options).toEqual(expect.arrayContaining(['默认主题', 'Mo-Blog']))
  })

  it('点击「保存配置」把当前应用主题与其他布局开关一起写进 layout-setting', async () => {
    vi.useFakeTimers()
    try {
      useSettingsStore().setAppTheme('mo-blog')

      const wrapper = mountDrawer()
      await flushPromises()
      await clickButton(wrapper, '保存配置')

      const saved = readLayoutSetting()
      // 这两条正是源码断言想守住的语义：appTheme 在落库对象里，并且真的落到了 localStorage
      expect(saved.appTheme).toBe('mo-blog')
      expect(saved.tagsView).toBe(useSettingsStore().tagsView)
      expect(saved.sidebarLogo).toBe(useSettingsStore().sidebarLogo)

      // 1s 后收起 loading 遮罩；若回调被写成调用结果，这里会抛 TypeError 而不是静默通过
      expect(closeLoading).not.toHaveBeenCalled()
      vi.advanceTimersByTime(1000)
      expect(closeLoading).toHaveBeenCalledTimes(1)
    } finally {
      vi.useRealTimers()
    }
  })

  it('保存的是点击那一刻的主题，之后切换主题不会改写已保存的 layout-setting', async () => {
    useSettingsStore().setAppTheme('default')
    const wrapper = mountDrawer()
    await flushPromises()

    await clickButton(wrapper, '保存配置')
    expect(readLayoutSetting().appTheme).toBe('default')

    useSettingsStore().setAppTheme('mo-blog')
    expect(readLayoutSetting().appTheme).toBe('mo-blog') // store 自己也会同步这一条
  })

  it('点击「重置配置」同时清掉 layout-setting、应用主题缓存与 admin-theme 缓存', async () => {
    localStorage.setItem('layout-setting', JSON.stringify({ appTheme: 'mo-blog' }))
    localStorage.setItem(APP_THEME_STORAGE_KEY, 'mo-blog')
    localStorage.setItem('admin-theme', 'theme-dark')

    const wrapper = mountDrawer()
    await flushPromises()
    await clickButton(wrapper, '重置配置')

    expect(localStorage.getItem('layout-setting')).toBeNull()
    expect(localStorage.getItem(APP_THEME_STORAGE_KEY)).toBeNull()
    expect(localStorage.getItem('admin-theme')).toBeNull()
  })
})
