import { describe, expect, it } from 'vitest'
import { defineComponent } from 'vue'
import { mount } from '@vue/test-utils'
import { useBlogThemeClass } from './useBlogThemeClass'

const Harness = defineComponent({
  setup() {
    useBlogThemeClass()
    return () => null
  }
})

describe('useBlogThemeClass', () => {
  it('挂载时给 body 加博客主题类，卸载时清理', () => {
    const wrapper = mount(Harness)
    expect(document.body.classList.contains('blog-theme')).toBe(true)

    wrapper.unmount()
    expect(document.body.classList.contains('blog-theme')).toBe(false)
  })
})
