import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { initBlogSettings } from './blogSettings'
import { useSettingsStore } from '@/stores/settings'
import { getConfigKey } from '@/api/system/config'
import { getBlogSettingsAnonymous } from '@/api/blog/setting'
import { getToken } from '@/utils/auth'

vi.mock('@/api/system/config', () => ({
  getConfigKey: vi.fn()
}))

vi.mock('@/api/blog/setting', () => ({
  getBlogSettingsAnonymous: vi.fn()
}))

vi.mock('@/utils/auth', () => ({
  getToken: vi.fn(() => 'token')
}))

describe('blogSettings 工具', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    document.documentElement.removeAttribute('style')
    document.documentElement.classList.remove('theme-mo-blog')
    setActivePinia(createPinia())
    vi.mocked(getConfigKey).mockImplementation(async key => ({
      configKey: key,
      configName: key,
      configValue: ''
    }))
  })

  it('应该从公开博客设置的 theme_color 键初始化主题色（blog_setting 单一来源）', async () => {
    vi.mocked(getBlogSettingsAnonymous).mockResolvedValue({
      code: 200,
      msg: 'ok',
      data: { theme_color: '#1d4ed8' }
    } as any)

    await initBlogSettings()

    expect(getBlogSettingsAnonymous).toHaveBeenCalled()
    expect(getConfigKey).not.toHaveBeenCalledWith('theme_color', { silent: true })
    expect(useSettingsStore().theme).toBe('#1d4ed8')
    expect(document.documentElement.style.getPropertyValue('--el-color-primary')).toBe('#1d4ed8')
    expect(document.documentElement.style.getPropertyValue('--mo-p600')).toBe('#1d4ed8')
  })

  it('未登录也要应用 theme_color（公开接口匿名可见）', async () => {
    vi.mocked(getToken).mockReturnValue(undefined as any)
    vi.mocked(getBlogSettingsAnonymous).mockResolvedValue({
      code: 200,
      msg: 'ok',
      data: { theme_color: '#1d4ed8' }
    } as any)

    await initBlogSettings()

    expect(getConfigKey).not.toHaveBeenCalled()
    expect(document.documentElement.style.getPropertyValue('--mo-p600')).toBe('#1d4ed8')
  })
})
