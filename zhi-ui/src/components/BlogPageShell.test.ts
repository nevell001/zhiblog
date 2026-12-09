import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BlogPageShell from './BlogPageShell.vue'

describe('BlogPageShell', () => {
  it('默认使用窄版内容宽度并渲染插槽', () => {
    const wrapper = mount(BlogPageShell, {
      slots: { default: '<p class="page-content">正文</p>' }
    })

    expect(wrapper.classes()).toContain('mo-page-shell--narrow')
    expect(wrapper.find('.page-content').text()).toBe('正文')
  })

  it('支持标准/宽版内容宽度', () => {
    const standard = mount(BlogPageShell, { props: { width: 'standard' } })
    const wide = mount(BlogPageShell, { props: { width: 'wide' } })

    expect(standard.classes()).toContain('mo-page-shell--standard')
    expect(wide.classes()).toContain('mo-page-shell--wide')
  })
})
