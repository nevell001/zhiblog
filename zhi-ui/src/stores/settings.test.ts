import { describe, it, expect, beforeEach } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useSettingsStore } from './settings'

describe('Settings Store 测试', () => {
  beforeEach(() => {
    localStorage.clear()
    document.documentElement.classList.remove('dark')
    setActivePinia(createPinia())
  })

  describe('初始状态', () => {
    it('应该初始化为默认值', () => {
      const store = useSettingsStore()
      expect(store.theme).toBeDefined()
      expect(store.theme).toBe('#0f766e')
      expect(store.sideTheme).toBeDefined()
      expect(store.showSettings).toBeDefined()
      expect(store.topNav).toBeDefined()
      expect(store.showTagsView).toBeDefined()
      expect(store.fixedHeader).toBeDefined()
      expect(store.showSidebarLogo).toBeDefined()
      expect(store.dynamicTitle).toBeDefined()
    })
  })

  describe('changeSetting', () => {
    it('应该更新设置', () => {
      const store = useSettingsStore()
      store.changeSetting({
        key: 'showSettings',
        value: true
      })
      expect(store.showSettings).toBe(true)
    })

    it('应该支持更新主题', () => {
      const store = useSettingsStore()
      store.changeSetting({
        key: 'theme',
        value: '#FF0000'
      })
      expect(store.theme).toBe('#FF0000')
    })

    it('旧的 Mo-Blog 主题偏好不会再生效', () => {
      localStorage.setItem('app-theme', 'mo-blog')
      localStorage.setItem('layout-setting', JSON.stringify({ appTheme: 'mo-blog' }))
      const store = useSettingsStore()
      expect((store as unknown as Record<string, unknown>).appTheme).toBeUndefined()
      expect(document.documentElement.classList.contains('theme-mo-blog')).toBe(false)
    })

    it('应该支持切换侧边栏主题', () => {
      const store = useSettingsStore()
      store.changeSetting({
        key: 'sideTheme',
        value: 'theme-light'
      })
      expect(store.sideTheme).toBe('theme-light')
    })

    it('应该支持切换顶部导航', () => {
      const store = useSettingsStore()
      store.changeSetting({
        key: 'topNav',
        value: true
      })
      expect(store.topNav).toBe(true)
    })

    it('应该支持切换标签页视图', () => {
      const store = useSettingsStore()
      store.changeSetting({
        key: 'showTagsView',
        value: false
      })
      expect(store.showTagsView).toBe(false)
    })

    it('应该支持固定头部', () => {
      const store = useSettingsStore()
      store.changeSetting({
        key: 'fixedHeader',
        value: true
      })
      expect(store.fixedHeader).toBe(true)
    })
  })

  describe('setTitle', () => {
    it('应该设置标题', () => {
      const store = useSettingsStore()
      store.setTitle('New Title')
      expect(store.title).toBe('New Title')
    })
  })

  describe('toggleTheme', () => {
    it('应该按顺序循环切换主题模式 (light -> dark -> system)', () => {
      const store = useSettingsStore()
      // 初始应为 system
      expect(store.themeMode).toBe('system')

      store.toggleTheme() // -> light
      expect(store.themeMode).toBe('light')

      store.toggleTheme() // -> dark
      expect(store.themeMode).toBe('dark')
      expect(store.isDark).toBe(true)
      expect(document.documentElement.classList.contains('dark')).toBe(true)

      store.toggleTheme() // -> system
      expect(store.themeMode).toBe('system')
    })
  })

  describe('setServerMessage', () => {
    it('应该设置服务器消息', () => {
      const store = useSettingsStore()
      store.setServerMessage('Test message')
      expect(store.serverMessage).toBe('Test message')
    })
  })

  describe('setIsShowUpload', () => {
    it('应该设置上传状态', () => {
      const store = useSettingsStore()
      store.setIsShowUpload(true)
      expect(store.isShowUpload).toBe(true)
    })
  })
})
