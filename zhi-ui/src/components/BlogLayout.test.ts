import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, type Pinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent, h } from 'vue'
import BlogLayout from '@/components/BlogLayout.vue'
import { useBlogSettingsStore } from '@/stores/blogSettings'

/**
 * 行为测试（原用例是 readFileSync(BlogLayout.vue) + toContain 的源码快照断言，属 design-layout.test.ts）。
 *
 * 原来的断言及为什么守不住：
 *   - toContain('v-if="userStore.token && userStore.name"')：只证明这个字符串还在模板里。
 *     改成 v-if="userStore.token"（残留 token、用户名为空时重新渲染出空用户名菜单），源码断言全绿。
 *   - toContain("router.push('/admin/blog/article')")：只证明字面量还在。
 *     改成 router.push('/admin') 或 window.location.href='/login?redirect=/admin' 同样通过。
 * 这里真的挂载组件：设好 store → 看渲染结果 → 点「管理后台」→ 看 router 实际去向。
 */
const getBlogSettingsAnonymous = vi.fn()
const getFrontFriendLinkList = vi.fn()
const getPublishedPages = vi.fn()
const getUnreadCount = vi.fn()

vi.mock('@/api/blog/setting', () => ({
  getBlogSettingsAnonymous: (...args: unknown[]) => getBlogSettingsAnonymous(...args)
}))
vi.mock('@/api/blog/friendLink', () => ({
  getFrontFriendLinkList: (...args: unknown[]) => getFrontFriendLinkList(...args)
}))
vi.mock('@/api/blog/page', () => ({
  getPublishedPages: (...args: unknown[]) => getPublishedPages(...args)
}))
vi.mock('@/api/blog/notification', () => ({
  getUnreadCount: (...args: unknown[]) => getUnreadCount(...args),
  getNotificationList: vi.fn().mockResolvedValue({ data: [] }),
  markAllAsRead: vi.fn(),
  markAsRead: vi.fn()
}))

/** 用 pinia 插件预置 user store：必须在组件 setup 读到 store 之前写好，否则会被 store 自己的初始状态覆盖 */
const createSeededPinia = (user: { token: string; name: string; userType: string }) => {
  const pinia: Pinia = createPinia()
  pinia.use(({ store }) => {
    if (store.$id === 'user') Object.assign(store.$state, user)
  })
  return pinia
}

const mountLayout = async (
  user: { token: string; name: string; userType: string },
  options: { pinia?: Pinia } = {}
) => {
  const Empty = defineComponent({ render: () => h('div') })
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: Empty }]
  })
  await router.push('/blog')

  const wrapper = mount(BlogLayout, {
    attachTo: document.body,
    global: {
      plugins: [options.pinia ?? createSeededPinia(user), [ElementPlus, { locale: zhCn }], router],
      // el-popover 把面板和触发器一起渲染，不依赖 popper 的 teleport
      stubs: {
        'el-popover': {
          template: '<div class="stub-popover"><slot /><slot name="reference" /></div>'
        }
      }
    }
  })
  await flushPromises()
  return { wrapper, router }
}

const navRight = () => document.querySelector('.nav-right') as HTMLElement

/** 打开用户下拉菜单并返回其中的菜单项文案（Element Plus 把菜单 teleport 到 body） */
const openUserMenu = async (wrapper: Awaited<ReturnType<typeof mountLayout>>['wrapper']) => {
  await wrapper.find('.nav-right .el-dropdown .user-info').trigger('click')
  await flushPromises()
  return Array.from(document.querySelectorAll<HTMLElement>('.el-dropdown-menu__item')).map(item =>
    (item.textContent || '').trim()
  )
}

describe('BlogLayout 顶部导航用户区（行为）', () => {
  beforeEach(() => {
    document.body.innerHTML = ''
    getBlogSettingsAnonymous.mockResolvedValue({ data: {} })
    getFrontFriendLinkList.mockResolvedValue({ data: [] })
    getPublishedPages.mockResolvedValue({ data: [] })
    getUnreadCount.mockResolvedValue({ data: 0 })
  })

  it('页脚品牌位渲染博主头像，无头像时回落站点名首字', async () => {
    getBlogSettingsAnonymous.mockResolvedValue({
      data: { blog_avatar: '/profile/avatar/me.png', blog_name: '知博' }
    })

    const { wrapper } = await mountLayout({ token: '', name: '', userType: '01' })

    const img = wrapper.find('.footer-logo img')
    expect(img.exists()).toBe(true)
    expect(img.attributes('src')).toContain('/profile/avatar/me.png')
    wrapper.unmount()

    document.body.innerHTML = ''
    getBlogSettingsAnonymous.mockResolvedValue({ data: { blog_avatar: '', blog_name: '知博' } })

    const empty = await mountLayout({ token: '', name: '', userType: '01' })
    expect(empty.wrapper.find('.footer-logo img').exists()).toBe(false)
    expect(empty.wrapper.find('.footer-logo').text()).toBe('知')
    empty.wrapper.unmount()
  })

  it('挂载时总是重新拉取公开设置，不再被 60 秒节流跳过', async () => {
    getBlogSettingsAnonymous.mockResolvedValue({
      data: { blog_avatar: '/profile/avatar/new.png', blog_name: '知博' }
    })

    // 同一个 pinia 实例贯穿两次挂载，模拟 SPA 内 store 跨路由常驻
    const pinia = createSeededPinia({ token: '', name: '', userType: '01' })

    const first = await mountLayout({ token: '', name: '', userType: '01' }, { pinia })
    // 模拟 store 刚被别的页面写满 60 秒窗口：旧实现会直接 return，页脚停留在旧头像
    useBlogSettingsStore(pinia).lastUpdate = Date.now()
    first.wrapper.unmount()
    const callsAfterFirst = getBlogSettingsAnonymous.mock.calls.length

    document.body.innerHTML = ''
    const second = await mountLayout({ token: '', name: '', userType: '01' }, { pinia })

    expect(getBlogSettingsAnonymous.mock.calls.length).toBeGreaterThan(callsAfterFirst)
    expect(second.wrapper.find('.footer-logo img').attributes('src')).toContain(
      '/profile/avatar/new.png'
    )
    second.wrapper.unmount()
  })

  it('token 与昵称都在时才渲染用户菜单', async () => {
    const { wrapper } = await mountLayout({ token: 'token-1', name: '博主', userType: '01' })

    expect(wrapper.find('.nav-right .user-info').exists()).toBe(true)
    expect(wrapper.find('.nav-right .user-info .username').text()).toBe('博主')
    wrapper.unmount()
  })

  it('只有残留 token、用户名为空时不渲染空用户名菜单，改为展示登录入口', async () => {
    const { wrapper } = await mountLayout({ token: 'stale-token', name: '', userType: '01' })

    expect(wrapper.find('.nav-right .user-info').exists()).toBe(false)
    expect(navRight().textContent).toContain('登录')
    wrapper.unmount()
  })

  it('「管理后台」入口只对 userType 00 的用户显示', async () => {
    const admin = await mountLayout({ token: 'token-1', name: '管理员', userType: '00' })
    expect(await openUserMenu(admin.wrapper)).toContain('管理后台')
    admin.wrapper.unmount()

    document.body.innerHTML = ''
    const blogger = await mountLayout({ token: 'token-1', name: '访客', userType: '01' })
    expect(await openUserMenu(blogger.wrapper)).not.toContain('管理后台')
    blogger.wrapper.unmount()
  })

  it('点击「管理后台」跳转到后台文章管理页', async () => {
    const { wrapper, router } = await mountLayout({
      token: 'token-1',
      name: '管理员',
      userType: '00'
    })

    await openUserMenu(wrapper)
    const entry = Array.from(
      document.querySelectorAll<HTMLElement>('.el-dropdown-menu__item')
    ).find(item => (item.textContent || '').includes('管理后台'))
    expect(entry, '管理员应看到「管理后台」菜单项').toBeTruthy()
    entry!.click()
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/admin/blog/article')
    wrapper.unmount()
  })

  it('通知铃铛是可聚焦按钮，并把未读数写进无障碍名称', async () => {
    getUnreadCount.mockResolvedValue({ data: 3 })
    const { wrapper } = await mountLayout({ token: 'token-1', name: '博主', userType: '01' })

    const bell = wrapper.find('.notif-trigger')
    expect(bell.element.tagName).toBe('BUTTON')
    expect(bell.attributes('type')).toBe('button')
    expect(bell.attributes('aria-label')).toContain('3')
    expect(bell.attributes('tabindex')).not.toBe('-1')
    wrapper.unmount()
  })
})
