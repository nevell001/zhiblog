import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import { defineComponent, h } from 'vue'
import App from './App.vue'

/**
 * 行为测试（原用例只有 expect(module.default).toBeDefined()，属「仅导出检查」）。
 *
 * 根组件的唯一职责就是把当前路由渲染到根级 router-view 里：这份看似空壳的 App.vue
 * 如果漏掉 <router-view />（或者被误改成静态目录页），动态路由安装后首屏就是空白页，
 * 而 toBeDefined 永远抓不到。这里真实挂载 App + 真 router，断言路由内容被渲染出来。
 */
const Page = (text: string) => defineComponent({ render: () => h('p', { class: 'page' }, text) })

const mountApp = async (path: string) => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/blog', component: Page('博客首页') },
      { path: '/admin/dashboard', component: Page('后台首页') },
      { path: '/:pathMatch(.*)*', component: Page('404') }
    ]
  })
  await router.push(path)
  return mount(App, { global: { plugins: [router] } })
}

describe('App 根组件', () => {
  it('把当前路由渲染在根级 router-view 里', async () => {
    const wrapper = await mountApp('/blog')

    expect(wrapper.find('.page').text()).toBe('博客首页')
  })

  it('路由切换后根级视图跟着换（SPA 不整页刷新）', async () => {
    const wrapper = await mountApp('/blog')
    expect(wrapper.find('.page').text()).toBe('博客首页')

    await (wrapper.vm.$router as { push: (to: string) => Promise<unknown> }).push(
      '/admin/dashboard'
    )
    await wrapper.vm.$nextTick()

    expect(wrapper.find('.page').text()).toBe('后台首页')
  })
})
