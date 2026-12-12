import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TagOverview from './list.vue'

const getTagCloud = vi.fn()

vi.mock('@/api/blog/tag', () => ({
  getTagCloud: (...args: unknown[]) => getTagCloud(...args)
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
  mount(TagOverview, {
    global: {
      stubs,
      directives: { loading: {} }
    }
  })

const cloud = (data: unknown) => ({ code: 200, msg: '操作成功', data })

const rowNames = (wrapper: ReturnType<typeof mountPage>) =>
  wrapper.findAll('.tag-row__name').map(row => row.text())

describe('标签总览页', () => {
  beforeEach(() => {
    getTagCloud.mockReset()
  })

  it('按文章数排序并展示最近文章', async () => {
    getTagCloud.mockResolvedValue(
      cloud([
        {
          id: 6,
          name: '后端开发',
          color: '#337ecc',
          article_count: 3,
          latest_article_title: 'Spring Boot 实践'
        },
        {
          id: 2,
          name: 'Vue.js',
          color: '#4fc08d',
          article_count: 2,
          latest_article_title: 'Vue 3 组合式 API'
        }
      ])
    )

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.findAll('.tag-row')).toHaveLength(2)
    expect(rowNames(wrapper)).toEqual(['后端开发', 'Vue.js'])
    expect(wrapper.findAll('.tag-row__count').map(node => node.text())).toEqual(['3 篇', '2 篇'])
    expect(wrapper.text()).toContain('最近：Spring Boot 实践')
  })

  it('隐藏没有已发布文章的标签，并在页头显示有效标签数', async () => {
    getTagCloud.mockResolvedValue(
      cloud([
        { id: 1, name: '有文章', article_count: 2 },
        { id: 2, name: '空标签', article_count: 0 }
      ])
    )

    const wrapper = mountPage()
    await flushPromises()

    expect(rowNames(wrapper)).toEqual(['有文章'])
    expect(wrapper.text()).toContain('共 1 个标签 · 按文章数排序')
    expect(wrapper.text()).not.toContain('空标签')
  })

  it('标签颜色只作为行标记变量，不写入正文颜色', async () => {
    getTagCloud.mockResolvedValue(
      cloud([
        { id: 1, name: '有颜色', color: '#f7df1e', article_count: 1 },
        { id: 2, name: '无颜色', article_count: 1 }
      ])
    )

    const wrapper = mountPage()
    await flushPromises()

    const colored = wrapper.findAll('.tag-row').find(row => row.text().includes('有颜色'))!
    const uncolored = wrapper.findAll('.tag-row').find(row => row.text().includes('无颜色'))!
    expect(colored.html()).toContain('--tag-accent: #f7df1e')
    expect(uncolored.html()).not.toContain('--tag-accent')
  })

  it('兼容 data、rows 和裸数组三种响应形态', async () => {
    getTagCloud.mockResolvedValue(cloud([{ id: 1, name: 'data 形态', article_count: 1 }]))
    const dataWrapper = mountPage()
    await flushPromises()
    expect(dataWrapper.text()).toContain('data 形态')

    getTagCloud.mockResolvedValue({
      code: 200,
      rows: [{ id: 2, name: 'rows 形态', article_count: 1 }],
      total: 1
    })
    const rowsWrapper = mountPage()
    await flushPromises()
    expect(rowsWrapper.text()).toContain('rows 形态')

    getTagCloud.mockResolvedValue([{ id: 3, name: '裸数组', article_count: 1 }])
    const arrayWrapper = mountPage()
    await flushPromises()
    expect(arrayWrapper.text()).toContain('裸数组')
  })

  it('接口异常或没有有效标签时展示空状态', async () => {
    getTagCloud.mockResolvedValue(cloud([]))
    const emptyWrapper = mountPage()
    await flushPromises()
    expect(emptyWrapper.findAll('.tag-row')).toHaveLength(0)
    expect(emptyWrapper.text()).toContain('暂无标签')

    getTagCloud.mockRejectedValue(new Error('network down'))
    const errorWrapper = mountPage()
    await flushPromises()
    expect(errorWrapper.findAll('.tag-row')).toHaveLength(0)
    expect(errorWrapper.text()).toContain('暂无标签')
  })
})
