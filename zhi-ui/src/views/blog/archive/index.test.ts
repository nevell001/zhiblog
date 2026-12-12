import { describe, expect, it, vi, beforeEach } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import Archive from './index.vue'

const getArticleArchive = vi.fn()
const getArticleCalendar = vi.fn()
const getArticlesByArchive = vi.fn()

vi.mock('@/api/blog/article', () => ({
  getArticleArchive: (...args: unknown[]) => getArticleArchive(...args),
  getArticleCalendar: (...args: unknown[]) => getArticleCalendar(...args),
  getArticlesByArchive: (...args: unknown[]) => getArticlesByArchive(...args)
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: vi.fn() })
}))

const stubs = {
  BlogLayout: { template: '<div><slot /></div>' },
  RouterLink: { template: '<a><slot /></a>' },
  'el-button': { template: '<button><slot /></button>' },
  'el-icon': { template: '<span><slot /></span>' },
  'el-empty': {
    props: ['description'],
    template: '<div class="stub-empty">{{ description }}</div>'
  }
}

const mountPage = () =>
  mount(Archive, {
    global: {
      stubs,
      directives: { loading: {} }
    }
  })

describe('归档日历页', () => {
  beforeEach(() => {
    getArticleArchive.mockReset()
    getArticleCalendar.mockReset()
    getArticlesByArchive.mockReset()

    getArticleArchive.mockResolvedValue({
      data: [
        { archive_date: '2026-02', article_count: 2 },
        { archive_date: '2026-01', article_count: 1 }
      ]
    })
    getArticleCalendar.mockResolvedValue({
      data: [
        { archive_month: '2026-02', archive_day: 3, article_count: 1 },
        { archive_month: '2026-02', archive_day: 10, article_count: 1 },
        { archive_month: '2026-01', archive_day: 15, article_count: 1 }
      ]
    })
    getArticlesByArchive.mockImplementation(
      (_year: number, _month: number, query: { day?: number }) => {
        if (query?.day === 3) {
          return Promise.resolve({
            code: 200,
            rows: [{ id: 1, title: '二月的第一篇文章', summary: '摘要' }],
            total: 1
          })
        }
        return Promise.resolve({
          code: 200,
          rows: [
            { id: 1, title: '二月的第一篇文章', summary: '摘要' },
            { id: 2, title: '二月的第二篇文章', summary: '摘要' }
          ],
          total: 2
        })
      }
    )
  })

  it('加载年历后默认选中最近有文章的月份', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(getArticleArchive).toHaveBeenCalled()
    expect(getArticleCalendar).toHaveBeenCalledWith(2026)
    expect(wrapper.find('.year-title').text()).toBe('2026')
    expect(wrapper.find('.calendar-title').text()).toBe('2 月')
    expect(wrapper.findAll('.archive-article')).toHaveLength(2)
    expect(wrapper.text()).toContain('二月的第一篇文章')
  })

  it('可以切换到上一年', async () => {
    getArticleArchive.mockResolvedValue({
      data: [
        { archive_date: '2026-02', article_count: 1 },
        { archive_date: '2025-11', article_count: 1 }
      ]
    })
    getArticleCalendar.mockImplementation((year: number) =>
      Promise.resolve({
        data:
          year === 2025
            ? [{ archive_month: '2025-11', archive_day: 8, article_count: 1 }]
            : [{ archive_month: '2026-02', archive_day: 3, article_count: 1 }]
      })
    )
    getArticlesByArchive.mockResolvedValue({ code: 200, rows: [], total: 0 })

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('.year-title').text()).toBe('2026')
    const olderButton = wrapper.findAll('button').find(button => button.text() === '上一年')
    await olderButton?.trigger('click')
    await flushPromises()

    expect(wrapper.find('.year-title').text()).toBe('2025')
    expect(getArticleCalendar).toHaveBeenCalledWith(2025)
  })

  it('没有归档数据时仍渲染空日历和空状态', async () => {
    getArticleArchive.mockResolvedValue({ data: [] })
    getArticleCalendar.mockResolvedValue({ data: [] })
    getArticlesByArchive.mockResolvedValue({ code: 200, rows: [], total: 0 })

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('.year-title').text()).toBe(String(new Date().getFullYear()))
    expect(wrapper.findAll('.month-tile')).toHaveLength(12)
    expect(wrapper.findAll('.archive-article')).toHaveLength(0)
    expect(wrapper.find('.stub-empty').exists()).toBe(true)
  })

  it('点击有文章的日期后按天筛选列表', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const dayButton = wrapper.findAll('.day.has-articles')[0]
    await dayButton.trigger('click')
    await flushPromises()

    expect(getArticlesByArchive).toHaveBeenLastCalledWith(
      2026,
      2,
      expect.objectContaining({ day: 3 })
    )
    expect(wrapper.findAll('.archive-article')).toHaveLength(1)
    expect(wrapper.text()).toContain('二月的第一篇文章')
  })
})
