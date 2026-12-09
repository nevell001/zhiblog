import { beforeEach, describe, expect, it } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import Logo from './Logo.vue'

const mountLogo = (collapse = false) =>
  shallowMount(Logo, {
    props: { collapse },
    global: {
      stubs: {
        RouterLink: {
          props: ['to'],
          template: '<a :data-to="to"><slot /></a>'
        }
      }
    }
  })

describe('Logo 组件', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
  })

  it('渲染标题并链接到首页', () => {
    const wrapper = mountLogo()

    expect(wrapper.find('.sidebar-title').text()).toBe('ZhiBlog')
    expect(wrapper.find('a').attributes('data-to')).toBe('/')
    expect(wrapper.find('.sidebar-logo').attributes('src')).toBeTruthy()
  })

  it('折叠时添加 collapse 类，展开时不添加', () => {
    expect(mountLogo(true).find('.sidebar-logo-container').classes()).toContain('collapse')
    expect(mountLogo(false).find('.sidebar-logo-container').classes()).not.toContain('collapse')
  })

  it('折叠时只显示图标，展开时显示标题', () => {
    const collapsed = mountLogo(true)
    const expanded = mountLogo(false)

    expect(collapsed.find('.sidebar-logo').exists()).toBe(true)
    expect(collapsed.findAll('.sidebar-title')).toHaveLength(0)
    expect(expanded.findAll('.sidebar-title')).toHaveLength(1)
  })
})
