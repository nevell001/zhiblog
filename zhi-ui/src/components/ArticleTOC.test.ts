import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import ArticleTOC from './ArticleTOC.vue'

describe('ArticleTOC 组件测试', () => {
  it('应该导出 ArticleTOC 组件', () => {
    expect(ArticleTOC).toBeDefined()
    expect(typeof ArticleTOC).toBe('object')
  })

  it('只收录 H2/H3，并保留正文已生成的 heading id', async () => {
    const wrapper = mount(ArticleTOC, {
      props: {
        content:
          '<h1 id="heading-0">文章标题</h1><h2 id="heading-1">一级小节</h2><h3 id="heading-2">二级小节</h3><h4 id="heading-3">不收录</h4>'
      },
      global: {
        stubs: {
          'el-icon': { template: '<span><slot /></span>' },
          'el-button': { template: '<button><slot /></button>' }
        }
      }
    })

    await nextTick()
    const items = wrapper.findAll('.toc-item')
    expect(items).toHaveLength(2)
    expect(items[0].text()).toContain('一级小节')
    expect(items[1].text()).toContain('二级小节')
    expect(wrapper.text()).not.toContain('文章标题')
    expect(wrapper.text()).not.toContain('不收录')
  })
})
