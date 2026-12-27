import { describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import BlogHome from './index.vue'
import { useUserStore } from '@/stores/user'
import { useBlogSettingsStore } from '@/stores/blogSettings'
import { getArticleList } from '@/api/blog'

vi.mock('@/api/blog', () => ({
  getArticleList: vi.fn().mockResolvedValue({ rows: [], total: 0 }),
  getBlogSettings: vi.fn().mockResolvedValue({ data: {} }),
  getHotArticles: vi.fn().mockResolvedValue({ rows: [], total: 0 }),
  searchArticles: vi.fn().mockResolvedValue({ rows: [], total: 0 })
}))

vi.mock('@/api/blog/category', () => ({
  // /blog/category/list 不分页，分类数组在 data 里
  getCategoryList: vi.fn().mockResolvedValue({ code: 200, data: [] })
}))

vi.mock('@/api/blog/tag', () => ({
  getTagCloud: vi.fn().mockResolvedValue({ data: [] })
}))

vi.mock('@/api/blog/friendLink', () => ({
  getFrontFriendLinkList: vi.fn().mockResolvedValue({ rows: [] })
}))

const router = createRouter({
  history: createMemoryHistory(),
  routes: [{ path: '/blog', component: BlogHome }]
})

const stubs = {
  'el-avatar': { template: '<span><slot /></span>' },
  'el-button': { template: '<button><slot /></button>' },
  'el-dropdown': { template: '<div><slot /><slot name="dropdown" /></div>' },
  'el-dropdown-item': { template: '<div><slot /></div>' },
  'el-dropdown-menu': { template: '<div><slot /></div>' },
  'el-icon': { template: '<span><slot /></span>' }
}

describe('博客首页运行时渲染', () => {
  it('没有后端数据时也应该渲染首屏结构', async () => {
    router.push('/blog')
    await router.isReady()

    const wrapper = mount(BlogHome, {
      global: {
        plugins: [createPinia(), router],
        stubs
      }
    })

    await Promise.resolve()

    expect(wrapper.find('.mo-home-page').exists()).toBe(true)
    expect(wrapper.find('.home-hero h1').text()).toBe('我的博客')
    expect(wrapper.find('.blog-top-nav').exists()).toBe(true)
  })

  it('侧边栏作者卡渲染博主头像，且设置变化后立即跟随', async () => {
    router.push('/blog')
    await router.isReady()

    const pinia = createPinia()
    const blogSettingsStore = useBlogSettingsStore(pinia)
    blogSettingsStore.updateBlogSettings({
      blog_avatar: '/profile/avatar/a.png',
      blog_author: '知博主',
      blog_desc: '写点东西'
    })

    const wrapper = mount(BlogHome, {
      global: { plugins: [pinia, router], stubs }
    })
    await Promise.resolve()

    const card = wrapper.find('.author-card')
    expect(card.exists()).toBe(true)
    expect(card.find('.author-name').text()).toBe('知博主')
    const img = card.find('.author-avatar img')
    expect(img.exists()).toBe(true)
    expect(img.attributes('src')).toContain('/profile/avatar/a.png')

    // 后台换头像后前台必须立即跟上，而不是停留在旧地址
    blogSettingsStore.updateBlogSettings({ blog_avatar: '/profile/avatar/b.png' })
    await Promise.resolve()
    expect(wrapper.find('.author-avatar img').attributes('src')).toContain('/profile/avatar/b.png')
  })

  it('没有博主头像时作者卡回落昵称首字', async () => {
    router.push('/blog')
    await router.isReady()

    const pinia = createPinia()
    useBlogSettingsStore(pinia).updateBlogSettings({ blog_avatar: '', blog_author: '知博主' })

    const wrapper = mount(BlogHome, {
      global: { plugins: [pinia, router], stubs }
    })
    await Promise.resolve()

    const avatar = wrapper.find('.author-avatar')
    expect(avatar.find('img').exists()).toBe(false)
    expect(avatar.text()).toBe('知')
  })

  it('存在旧 token 时也应该渲染首屏，不应被用户下拉菜单阻断', async () => {
    router.push('/blog')
    await router.isReady()

    const pinia = createPinia()
    const userStore = useUserStore(pinia)
    userStore.token = 'stale-token'

    const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {})

    const wrapper = mount(BlogHome, {
      global: {
        plugins: [pinia, router],
        stubs
      }
    })

    await Promise.resolve()

    expect(wrapper.find('.mo-home-page').exists()).toBe(true)
    expect(wrapper.find('.home-hero h1').text()).toBe('我的博客')
    expect(consoleErrorSpy).not.toHaveBeenCalledWith(
      expect.stringContaining('Vue运行时错误:'),
      expect.anything()
    )

    consoleErrorSpy.mockRestore()
  })

  it('首页每页文章数按 blog_setting.page_size 取数', async () => {
    router.push('/blog')
    await router.isReady()

    const pinia = createPinia()
    useBlogSettingsStore(pinia).updateBlogSettings({ page_size: 10 })
    const listMock = vi.mocked(getArticleList)
    listMock.mockClear()
    listMock.mockResolvedValue({ rows: [], total: 0 })

    mount(BlogHome, { global: { plugins: [pinia, router], stubs } })
    await flushPromises()

    expect(listMock).toHaveBeenCalledWith(
      expect.objectContaining({ pageNum: 1, pageSize: 10, status: 1 })
    )
  })
})
