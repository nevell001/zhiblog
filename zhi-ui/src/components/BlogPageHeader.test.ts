import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BlogPageHeader from './BlogPageHeader.vue'

describe('BlogPageHeader', () => {
  it('渲染标题、描述和三个插槽', () => {
    const wrapper = mount(BlogPageHeader, {
      props: { title: '文章分类', description: '浏览分类下的文章' },
      slots: {
        icon: '<span class="test-icon">I</span>',
        meta: '<span class="test-meta">12 篇文章</span>',
        actions: '<button class="test-action">返回首页</button>'
      }
    })

    expect(wrapper.find('.mo-page-header__title').text()).toBe('文章分类')
    expect(wrapper.find('.mo-page-header__description').text()).toBe('浏览分类下的文章')
    expect(wrapper.find('.test-icon').exists()).toBe(true)
    expect(wrapper.find('.test-meta').text()).toBe('12 篇文章')
    expect(wrapper.find('.test-action').text()).toBe('返回首页')
  })

  it('没有描述和插槽时不渲染空区域', () => {
    const wrapper = mount(BlogPageHeader, { props: { title: '文章标签' } })

    expect(wrapper.find('.mo-page-header__description').exists()).toBe(false)
    expect(wrapper.find('.mo-page-header__icon').exists()).toBe(false)
    expect(wrapper.find('.mo-page-header__meta').exists()).toBe(false)
    expect(wrapper.find('.mo-page-header__actions').exists()).toBe(false)
  })
})
