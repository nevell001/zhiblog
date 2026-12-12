import { onBeforeUnmount, onMounted } from 'vue'

const BLOG_THEME_CLASS = 'blog-theme'

/**
 * 把博客主题变量挂到 body 上，覆盖 Teleport 到 body 的 Element 弹层。
 * 博客布局和独立认证页都需要调用；离开页面时清理，避免污染后台。
 */
export function useBlogThemeClass(): void {
  onMounted(() => {
    document.body.classList.add(BLOG_THEME_CLASS)
  })

  onBeforeUnmount(() => {
    document.body.classList.remove(BLOG_THEME_CLASS)
  })
}
