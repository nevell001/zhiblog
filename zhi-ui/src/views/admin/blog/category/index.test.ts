import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, type Pinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import CategoryManage from './index.vue'
import { useDict } from '@/utils/dict'
import { parseTime } from '@/utils/zhi'
import { listCategory } from '@/api/admin/blog/category'

/**
 * 行为测试（原用例只有 expect(CategoryManage).toBeDefined()，属「仅导出检查」）。
 *
 * 这份「分类管理」页面的关键行为是：挂载即按默认分页参数拉列表、把后端行渲染进表格、
 * 搜索按钮回到第 1 页。toBeDefined 在模板被清空、getList 没在 onMounted 里调用、
 * 查询参数写错时都会保持绿色，这里改成真实挂载 + mock API 断言可见结果。
 */
vi.mock('@/api/admin/blog/category', () => ({
  listCategory: vi.fn(),
  getCategory: vi.fn(),
  addCategory: vi.fn(),
  updateCategory: vi.fn(),
  delCategory: vi.fn()
}))

// 页面挂载时 useDict 会去拉字典；不 mock 的话 jsdom 会发出真实请求，
// CI 上拿不到后端就变成未处理的 ERR_NETWORK，把整个 job 判红。
vi.mock('@/api/system/dict/data', () => ({
  getDicts: vi.fn().mockResolvedValue({ data: [] })
}))

const rows = [
  { id: 1, name: '前端工程', sort: 1, createTime: '2026-01-01 10:00:00' },
  { id: 2, name: '后端工程', sort: 2, createTime: '2026-01-02 10:00:00' }
]

const mountPage = async (pinia: Pinia = createPinia()) => {
  const wrapper = mount(CategoryManage, {
    global: {
      plugins: [pinia, [ElementPlus, { locale: zhCn }]],
      // 这几个是 bootstrap.ts 挂在 globalProperties 上的全局方法，组件里直接用
      config: { globalProperties: { useDict, parseTime } },
      mocks: { $modal: { msgSuccess: vi.fn(), msgError: vi.fn(), confirm: vi.fn() } },
      directives: { hasPermi: {} },
      stubs: { RightToolbar: true, Pagination: true }
    }
  })
  await flushPromises()
  return wrapper
}

describe('分类管理页（行为）', () => {
  beforeEach(() => {
    vi.mocked(listCategory).mockReset()
    vi.mocked(listCategory).mockResolvedValue({ code: 200, rows, total: rows.length } as never)
  })

  it('挂载后按默认分页参数拉取列表，并把后端数据渲染进表格', async () => {
    const wrapper = await mountPage()

    expect(vi.mocked(listCategory)).toHaveBeenCalledWith(
      expect.objectContaining({ pageNum: 1, pageSize: 10 })
    )
    const body = wrapper.findAll('.el-table__body tbody tr')
    expect(body).toHaveLength(2)
    expect(body[0].text()).toContain('前端工程')
    expect(body[1].text()).toContain('后端工程')
  })

  it('后端返回空列表时表格为空，不渲染假数据', async () => {
    vi.mocked(listCategory).mockResolvedValue({ code: 200, rows: [], total: 0 } as never)
    const wrapper = await mountPage()

    expect(wrapper.findAll('.el-table__body tbody tr')).toHaveLength(0)
    expect(wrapper.text()).not.toContain('前端工程')
  })

  it('点「搜索」按名称查询并回到第一页', async () => {
    const wrapper = await mountPage()
    vi.mocked(listCategory).mockClear()

    await wrapper.find('input[placeholder="请输入分类名称"]').setValue('前端')
    const search = wrapper
      .findAll('button')
      .find(button => button.text().replace(/\s+/g, '') === '搜索')
    expect(search, '应能找到「搜索」按钮').toBeTruthy()
    await search!.trigger('click')
    await flushPromises()

    expect(vi.mocked(listCategory)).toHaveBeenCalledWith(
      expect.objectContaining({ name: '前端', pageNum: 1 })
    )
  })
})
