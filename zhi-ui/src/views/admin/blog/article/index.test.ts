import { describe, it, expect, vi } from 'vitest'
import { shallowMount, flushPromises } from '@vue/test-utils'
import { createPinia } from 'pinia'
import ArticleManage from './index.vue'
import { listArticle } from '@/api/admin/blog/article'
import { listCategory } from '@/api/admin/blog/category'
import { listTag } from '@/api/admin/blog/tag'

vi.mock('@/api/admin/blog/article', () => ({
  listArticle: vi.fn().mockResolvedValue({ rows: [], total: 0 }),
  getArticle: vi.fn(),
  delArticle: vi.fn(),
  addArticle: vi.fn(),
  updateArticle: vi.fn(),
  updateArticleTopStatus: vi.fn(),
  updateArticleRecommendStatus: vi.fn(),
  listRecycleArticle: vi.fn().mockResolvedValue({ rows: [], total: 0 }),
  restoreArticle: vi.fn(),
  purgeArticle: vi.fn()
}))

vi.mock('@/api/admin/blog/category', () => ({
  listCategory: vi.fn().mockResolvedValue({ rows: [] })
}))

vi.mock('@/api/admin/blog/tag', () => ({
  listTag: vi.fn().mockResolvedValue({ rows: [] })
}))

describe('ArticleManage 视图组件测试', () => {
  const mountPage = () =>
    shallowMount(ArticleManage, {
      global: {
        plugins: [createPinia()],
        directives: {
          hasPermi: () => {}
        },
        stubs: {
          // Element Plus 未在测试里全局注册；table-column 的默认插槽依赖 scope，
          // 未解析时会以原生元素渲染并抛出 scope.row undefined。
          'el-table-column': { template: '<div />' }
        }
      }
    })

  it('挂载时加载文章/分类/标签并渲染管理工具栏', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(listArticle).toHaveBeenCalledTimes(1)
    expect(listCategory).toHaveBeenCalledTimes(1)
    expect(listTag).toHaveBeenCalledTimes(1)

    const text = wrapper.text()
    expect(text).toContain('新增')
    expect(text).toContain('修改')
    expect(text).toContain('删除')
    expect(text).toContain('回收站')
  })
})
