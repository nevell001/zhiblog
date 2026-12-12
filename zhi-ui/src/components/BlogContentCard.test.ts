import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BlogContentCard from './BlogContentCard.vue'

describe('BlogContentCard', () => {
  it('渲染默认 div 容器和内容', () => {
    const wrapper = mount(BlogContentCard, {
      slots: { default: '<h3 class="card-title">标题</h3>' }
    })

    expect(wrapper.element.tagName).toBe('DIV')
    expect(wrapper.classes()).toContain('mo-content-card')
    expect(wrapper.find('.card-title').text()).toBe('标题')
  })

  it('支持自定义标签和 clickable 状态', () => {
    const wrapper = mount(BlogContentCard, {
      props: { tag: 'article', clickable: true },
      attrs: { class: 'result-card' },
      slots: { default: '内容' }
    })

    expect(wrapper.element.tagName).toBe('ARTICLE')
    expect(wrapper.classes()).toContain('result-card')
    expect(wrapper.classes()).toContain('mo-content-card--clickable')
  })
})
