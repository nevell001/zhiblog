import { describe, expect, it, vi } from 'vitest'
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

  it('可点击卡片可聚焦并通过 Enter/Space 激活，普通卡片没有多余语义', async () => {
    const onClick = vi.fn()
    const wrapper = mount(BlogContentCard, {
      props: { tag: 'article', clickable: true },
      attrs: { onClick },
      slots: { default: '<a class="inner-link" href="/x">内部链接</a>' }
    })

    expect(wrapper.attributes('role')).toBe('link')
    expect(wrapper.attributes('tabindex')).toBe('0')

    await wrapper.trigger('keydown', { key: 'Enter' })
    expect(onClick).toHaveBeenCalledTimes(1)
    await wrapper.trigger('keydown', { key: ' ' })
    expect(onClick).toHaveBeenCalledTimes(2)

    // 内部链接自己的 Enter 不应冒泡成整卡跳转
    await wrapper.find('.inner-link').trigger('keydown', { key: 'Enter' })
    expect(onClick).toHaveBeenCalledTimes(2)

    const plain = mount(BlogContentCard, { slots: { default: '普通内容' } })
    expect(plain.attributes('role')).toBeUndefined()
    expect(plain.attributes('tabindex')).toBeUndefined()
  })
})
