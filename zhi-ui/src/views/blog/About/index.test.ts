import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import About from '../about.vue'

const source = readFileSync(resolve(__dirname, '../about.vue'), 'utf8')

const getSettings = vi.fn()
const getPage = vi.fn()
const getStats = vi.fn()

vi.mock('@/api/blog/setting', () => ({
  getBlogSettingsAnonymous: (...args: unknown[]) => getSettings(...args)
}))
vi.mock('@/api/blog/page', () => ({
  getPublishedPageBySlug: (...args: unknown[]) => getPage(...args)
}))
vi.mock('@/api/statistics', () => ({
  getPublicStatisticsOverview: (...args: unknown[]) => getStats(...args)
}))

const settings = {
  blog_author: '测试作者',
  author_title: '测试职位',
  blog_desc: '测试简介',
  blog_email: 'test@example.com',
  github_url: 'github.com/test',
  blog_avatar: '/avatar.png'
}

const mountPage = async () => {
  getSettings.mockResolvedValue({ data: settings })
  getPage.mockResolvedValue({ data: { content: '## 标题\n\n正文内容' } })
  getStats.mockResolvedValue({
    data: { articleCount: 1200, categoryCount: 5, tagCount: 8, commentCount: 30, totalViews: 2000 }
  })

  const wrapper = mount(About, {
    global: {
      plugins: [createPinia()],
      stubs: {
        BlogLayout: { template: '<div><slot /></div>' },
        'el-icon': { template: '<i><slot /></i>' }
      }
    }
  })
  await flushPromises()
  return wrapper
}

describe('About 页面', () => {
  beforeEach(() => {
    getSettings.mockReset()
    getPage.mockReset()
    getStats.mockReset()
  })

  it('渲染作者信息、统计数据和联系方式', async () => {
    const wrapper = await mountPage()

    expect(wrapper.find('.mo-page-header__title').text()).toBe('测试作者')
    expect(wrapper.find('.mo-page-header__description').text()).toBe('测试职位')
    expect(wrapper.find('.about-desc').text()).toBe('测试简介')
    expect(wrapper.findAll('.stat-item')).toHaveLength(5)
    expect(wrapper.text()).toContain('1.2K')
    expect(wrapper.text()).toContain('2.0K')
    expect(wrapper.find('a[href="mailto:test@example.com"]').exists()).toBe(true)
    expect(wrapper.find('a[href="https://github.com/test"]').exists()).toBe(true)
  })

  it('渲染 about 页面的 Markdown 内容', async () => {
    const wrapper = await mountPage()

    expect(wrapper.find('.about-content').text()).toContain('正文内容')
    expect(wrapper.find('.about-content').find('h2').text()).toBe('标题')
  })

  it('没有 about 页面时显示空态，不崩溃', async () => {
    getPage.mockResolvedValue({ data: null })
    getSettings.mockResolvedValue({ data: {} })
    getStats.mockResolvedValue({ data: {} })

    const wrapper = mount(About, {
      global: {
        plugins: [createPinia()],
        stubs: {
          BlogLayout: { template: '<div><slot /></div>' },
          'el-icon': { template: '<i><slot /></i>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.find('.about-content').text()).toContain('暂无关于内容')
    expect(wrapper.find('.contact-empty').text()).toContain('暂无公开联系方式')
  })

  it('深色模式下标题与正文使用重映射后的文字色阶', () => {
    const darkBlock = source.slice(source.indexOf('html.dark'))
    expect(darkBlock).toContain('color: var(--mo-n200)')
    expect(darkBlock).toContain('color: var(--mo-n500)')
    expect(darkBlock).not.toMatch(/(?:^|[;{\s])color:\s*var\(--mo-n(?:0|50|800|900)\)/)
  })

  it('深色模式下正文链接使用浅色阶', () => {
    const darkBlock = source.slice(source.indexOf('html.dark'))
    expect(darkBlock).toContain('html.dark .about-content :deep(a)')
    expect(darkBlock).toContain('color: var(--mo-p300)')
    expect(darkBlock).toContain('html.dark .about-content :deep(a:hover)')
    expect(darkBlock).toContain('color: var(--mo-p200)')
  })
})
