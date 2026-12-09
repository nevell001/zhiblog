import { beforeEach, describe, expect, it, vi } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import Sidebar from './index.vue'
import { useAppStore } from '@/stores/app'
import { usePermissionStore } from '@/stores/permission'
import { useSettingsStore } from '@/stores/settings'

const mockRoute = vi.hoisted(() => ({ path: '/dashboard', meta: {} as Record<string, string> }))

vi.mock('@/router', () => ({
  constantRoutes: []
}))

vi.mock('vue-router', () => ({
  useRoute: () => mockRoute
}))

const routes = [
  { path: '/dashboard', meta: { title: '首页' } },
  { path: '/blog', meta: { title: '博客' } },
  { path: '/hidden', hidden: true, meta: { title: '隐藏页' } },
  { path: '/untitled', meta: {} }
]

const mountSidebar = () =>
  shallowMount(Sidebar, {
    global: {
      stubs: {
        Logo: { template: '<div class="logo-stub" />' },
        SidebarItem: { template: '<div class="sidebar-item-stub" />' },
        'el-scrollbar': { template: '<div class="scrollbar-stub"><slot /></div>' },
        'el-menu': {
          props: ['defaultActive', 'collapse'],
          template:
            '<nav class="menu-stub" :data-active="defaultActive" :data-collapse="String(collapse)"><slot /></nav>'
        }
      }
    }
  })

describe('Sidebar 组件', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    const settings = useSettingsStore()
    settings.sidebarLogo = true
    settings.sideTheme = 'theme-dark'
    settings.isDark = false
    useAppStore().sidebar.opened = false
    usePermissionStore().setSidebarRouters(routes)
  })

  it('渲染菜单、Logo 和过滤后的路由项', () => {
    const wrapper = mountSidebar()
    const menu = wrapper.find('.menu-stub')

    expect(wrapper.find('.sidebar-container').classes()).toContain('has-logo')
    expect(wrapper.find('.logo-stub').exists()).toBe(true)
    expect(menu.attributes('data-active')).toBe('/dashboard')
    expect(menu.attributes('data-collapse')).toBe('true')
    expect(menu.classes()).toContain('theme-dark')
    expect(wrapper.findAll('.sidebar-item-stub')).toHaveLength(2)
  })

  it('关闭 Logo 开关时不渲染 Logo，也不添加 has-logo', () => {
    useSettingsStore().sidebarLogo = false

    const wrapper = mountSidebar()

    expect(wrapper.find('.sidebar-container').classes()).not.toContain('has-logo')
    expect(wrapper.find('.logo-stub').exists()).toBe(false)
  })

  it('展开侧边栏时把 collapse=false 传给菜单', () => {
    useAppStore().sidebar.opened = true

    const wrapper = mountSidebar()

    expect(wrapper.find('.menu-stub').attributes('data-collapse')).toBe('false')
  })
})
