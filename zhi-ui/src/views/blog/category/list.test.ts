import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import CategoryOverview from './list.vue'

const getCategoryList = vi.fn()

vi.mock('@/api/blog/category', () => ({
  getCategoryList: (...args: unknown[]) => getCategoryList(...args)
}))

const stubs = {
  BlogLayout: { template: '<div><slot /></div>' },
  BlogPageHeader: {
    props: ['title', 'description'],
    template:
      '<header><h1>{{ title }}</h1><p>{{ description }}</p><slot name="icon" /><slot /></header>'
  },
  RouterLink: { template: '<a><slot /></a>' },
  'el-icon': { template: '<i><slot /></i>' },
  'el-button': { template: '<button><slot /></button>' },
  'el-empty': {
    props: ['description'],
    template: '<div class="stub-empty">{{ description }}<slot /></div>'
  }
}

const mountPage = () =>
  mount(CategoryOverview, {
    global: {
      stubs,
      directives: { loading: {} }
    }
  })

const success = (data: unknown) => ({ code: 200, msg: '操作成功', data })

describe('分类总览页', () => {
  beforeEach(() => {
    getCategoryList.mockReset()
  })

  it('按父子关系渲染栏目地图，子分类不重复出现在根级', async () => {
    getCategoryList.mockResolvedValue(
      success([
        {
          id: 1,
          name: '技术分享',
          description: '技术相关文章和教程',
          parentId: 0,
          articleCount: 1
        },
        { id: 5, name: '前端开发', description: '前端技术', parentId: 1, articleCount: 1 },
        { id: 2, name: '生活随笔', description: '生活记录', parentId: 0, articleCount: 5 }
      ])
    )

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.findAll('.category-group')).toHaveLength(2)
    expect(wrapper.findAll('.category-root__name').map(node => node.text())).toEqual([
      '技术分享',
      '生活随笔'
    ])
    expect(wrapper.findAll('.category-child__name').map(node => node.text())).toEqual(['前端开发'])
    expect(wrapper.findAll('.category-root__count').map(node => node.text())).toEqual([
      '2 篇',
      '5 篇'
    ])
    expect(wrapper.text()).toContain('共 3 个分类 · 按主题浏览')
  })

  it('兼容 data、rows 和裸数组三种响应形态', async () => {
    getCategoryList.mockResolvedValue(success([{ id: 1, name: 'data 形态', articleCount: 1 }]))
    const dataWrapper = mountPage()
    await flushPromises()
    expect(dataWrapper.text()).toContain('data 形态')

    getCategoryList.mockResolvedValue({
      code: 200,
      rows: [{ id: 2, name: 'rows 形态', articleCount: 1 }],
      total: 1
    })
    const rowsWrapper = mountPage()
    await flushPromises()
    expect(rowsWrapper.text()).toContain('rows 形态')

    getCategoryList.mockResolvedValue([{ id: 3, name: '裸数组', articleCount: 1 }])
    const arrayWrapper = mountPage()
    await flushPromises()
    expect(arrayWrapper.text()).toContain('裸数组')
  })

  it('空分类降噪但仍保留入口', async () => {
    getCategoryList.mockResolvedValue(success([{ id: 1, name: '空栏目', articleCount: 0 }]))

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('.category-root').classes()).toContain('is-empty')
    expect(wrapper.text()).toContain('空栏目')
    expect(wrapper.text()).toContain('0 篇')
  })

  it('没有分类或接口异常时展示空状态', async () => {
    getCategoryList.mockResolvedValue(success([]))
    const emptyWrapper = mountPage()
    await flushPromises()
    expect(emptyWrapper.findAll('.category-group')).toHaveLength(0)
    expect(emptyWrapper.text()).toContain('暂无分类')

    getCategoryList.mockRejectedValue(new Error('network down'))
    const errorWrapper = mountPage()
    await flushPromises()
    expect(errorWrapper.findAll('.category-group')).toHaveLength(0)
    expect(errorWrapper.text()).toContain('暂无分类')
  })
})
