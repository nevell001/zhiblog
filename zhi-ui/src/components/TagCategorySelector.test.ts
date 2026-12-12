import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent } from 'vue'
import TagCategorySelector from './TagCategorySelector.vue'
import { addTag, listTag } from '@/api/admin/blog/tag'

vi.mock('@/api/admin/blog/tag', () => ({
  listTag: vi.fn(),
  addTag: vi.fn()
}))

vi.mock('@/api/admin/blog/category', () => ({
  listCategory: vi.fn()
}))

const ElSelectStub = defineComponent({
  name: 'ElSelect',
  props: {
    modelValue: {
      type: Array,
      default: () => []
    }
  },
  emits: ['update:modelValue', 'change'],
  template: '<div class="el-select-stub"><slot /></div>'
})

const mountSelector = (selectedTags: number[] = []) =>
  mount(TagCategorySelector, {
    props: {
      selectedTags,
      showCategory: false,
      showTags: true
    },
    global: {
      stubs: {
        'el-form-item': { template: '<div><slot /></div>' },
        'el-select': ElSelectStub,
        'el-option': { template: '<div><slot /></div>' },
        'el-tag': { template: '<span><slot /></span>' }
      }
    }
  })

describe('TagCategorySelector 组件', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(addTag).mockResolvedValue({ code: 200, msg: '操作成功' })
  })

  it('输入不存在的标签后自动创建并选中', async () => {
    vi.mocked(listTag)
      .mockResolvedValueOnce({ code: 200, rows: [] })
      .mockResolvedValueOnce({ code: 200, rows: [{ id: 9, name: '新标签' }] })

    const wrapper = mountSelector()
    await flushPromises()

    wrapper.findComponent(ElSelectStub).vm.$emit('change', ['新标签'])
    await flushPromises()

    expect(addTag).toHaveBeenCalledWith(
      expect.objectContaining({
        name: '新标签',
        description: '自动创建的标签：新标签'
      })
    )
    expect(wrapper.emitted('update:selectedTags')?.at(-1)?.[0]).toEqual([9])
    expect(wrapper.find('.quick-add-tag').exists()).toBe(false)
  })

  it('输入已存在的标签时直接复用 ID，不重复创建', async () => {
    vi.mocked(listTag).mockResolvedValueOnce({
      code: 200,
      rows: [{ id: 3, name: 'Vue' }]
    })

    const wrapper = mountSelector()
    await flushPromises()

    wrapper.findComponent(ElSelectStub).vm.$emit('change', ['Vue'])
    await flushPromises()

    expect(addTag).not.toHaveBeenCalled()
    expect(wrapper.emitted('update:selectedTags')?.at(-1)?.[0]).toEqual([3])
  })
})
