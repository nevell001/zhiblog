import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const homeView = readFileSync(resolve(__dirname, 'index.vue'), 'utf8')
const articleDetailView = readFileSync(resolve(__dirname, 'article/detail.vue'), 'utf8')
const blogLayout = readFileSync(resolve(__dirname, '../../components/BlogLayout.vue'), 'utf8')
const articleTOC = readFileSync(resolve(__dirname, '../../components/ArticleTOC.vue'), 'utf8')
const forgotPasswordView = readFileSync(resolve(__dirname, 'auth/ForgotPassword.vue'), 'utf8')
const registerView = readFileSync(resolve(__dirname, 'auth/Register.vue'), 'utf8')
const categoryView = readFileSync(resolve(__dirname, 'category/index.vue'), 'utf8')
const categoryOverviewView = readFileSync(resolve(__dirname, 'category/list.vue'), 'utf8')
const tagView = readFileSync(resolve(__dirname, 'tag/index.vue'), 'utf8')
const tagOverviewView = readFileSync(resolve(__dirname, 'tag/list.vue'), 'utf8')
const archiveView = readFileSync(resolve(__dirname, 'archive/index.vue'), 'utf8')
const aboutView = readFileSync(resolve(__dirname, 'about.vue'), 'utf8')
const articleCard = readFileSync(resolve(__dirname, '../../components/ArticleCard.vue'), 'utf8')
const articleListSkeleton = readFileSync(
  resolve(__dirname, '../../components/ArticleListSkeleton.vue'),
  'utf8'
)

const publicBlogSurfaces = [
  homeView,
  articleDetailView,
  blogLayout,
  articleTOC,
  forgotPasswordView,
  registerView,
  categoryView,
  categoryOverviewView,
  tagView,
  tagOverviewView,
  archiveView,
  aboutView
]

describe('blog design layout guards', () => {
  it('公共博客页面不应使用装饰性渐变', () => {
    const sources = [
      homeView,
      articleDetailView,
      blogLayout,
      categoryView,
      categoryOverviewView,
      tagView,
      tagOverviewView,
      archiveView,
      aboutView,
      articleCard,
      articleListSkeleton
    ]
    for (const source of sources) {
      expect(source).not.toMatch(/gradient/i)
    }
  })

  it('首页 hero 使用左对齐编辑式布局，不再使用居中渐变横幅', () => {
    expect(homeView).toContain('class="hero-inner"')
    expect(homeView).toContain('class="hero-feature"')
    expect(homeView).toContain('class="feature-cover"')
    expect(homeView).toContain('aspect-ratio: 3 / 1')
    expect(homeView).toContain('class="feed-item"')
    expect(homeView).toContain('text-align: center;')
    expect(homeView).toContain('margin: 0 auto;')
    expect(homeView).toContain('font-family: var(--mo-font-reading);')
    expect(homeView).not.toContain('linear-gradient(135deg, var(--mo-p600), var(--mo-p800))')
  })

  it('首页分类导航和热门标签应能跳转到对应列表页', () => {
    expect(homeView).toContain('class="cat-item active"')
    expect(homeView).toContain('to="/blog"')
    expect(homeView).toContain(':to="`/blog/category/${category.id}`"')
    expect(homeView).toContain(':to="`/blog/tag/${tag.id}`"')
  })

  it('文章详情页不应被旧卡片布局类压缩', () => {
    expect(articleDetailView).toContain('class="mo-article-page"')
    expect(articleDetailView).not.toContain('class="article-detail mo-article-page"')
    expect(articleDetailView).not.toContain('padding-top: 64px;')
  })

  it('文章详情页应支持主题深色变量并允许内容列收缩', () => {
    expect(articleDetailView).toContain('html.dark .mo-article-page')
    expect(articleDetailView).toContain('.mo-article-page .article-content {\n  min-width: 0;')
    expect(articleDetailView).toContain('.mo-article-page .article-side {\n  min-width: 0;')
    expect(articleDetailView).toContain(
      '.mo-article-page .content-body :deep(table) {\n  display: block;'
    )
  })

  it('博客核心页面不应混入旧版高饱和配色', () => {
    const legacyBlue = /#4a7bff|#6b8cff/i

    publicBlogSurfaces.forEach(surface => {
      expect(surface).not.toMatch(legacyBlue)
    })
    expect(homeView).not.toContain('tag-pink')
    expect(homeView).not.toContain('tag-green')
    expect(homeView).not.toContain('tag-amber')
    expect(homeView).not.toContain('.hero-section')
    expect(articleDetailView).not.toContain('.article-detail {')
    expect(articleDetailView).not.toContain('html.dark .article-detail {')
  })

  it('公共博客页面不应直接输出生产调试日志', () => {
    publicBlogSurfaces.forEach(surface => {
      expect(surface).not.toMatch(/console\.(warn|error|log)/)
    })
  })

  it('目录组件应使用当前主题色和可清理的滚动监听', () => {
    expect(articleTOC).not.toContain('@media (prefers-color-scheme: dark)')
    expect(articleTOC).toContain('html.dark .article-toc')
    expect(articleTOC).toContain('const handleScroll')
    expect(articleTOC).not.toContain("window.addEventListener('scroll', () =>")
    // 目录条目与高亮扫描必须是同一集合：只收非空 H2/H3，不能扫 H1~H6
    expect(articleTOC).toContain("querySelectorAll('h2, h3')")
    expect(articleTOC).not.toContain("querySelectorAll('h1, h2, h3, h4, h5, h6')")
  })

  it('分类和标签页主布局不应横向溢出', () => {
    expect(categoryView).toContain('min-width: 0;')
    expect(categoryView).not.toContain('grid-template-columns: minmax(0, 1fr) 300px;')
    expect(categoryView).toContain('.category-article__link')
    expect(categoryOverviewView).toContain('grid-template-columns: repeat(2, minmax(0, 1fr));')
    expect(categoryOverviewView).toContain('min-width: 0;')

    expect(tagView).toContain('min-width: 0;')
    expect(tagView).not.toContain('grid-template-columns: minmax(0, 1fr) 300px;')
    expect(tagView).toContain('.tag-article__link')
    expect(tagOverviewView).toContain('grid-template-columns: repeat(2, minmax(0, 1fr));')
    expect(tagOverviewView).toContain('min-width: 0;')
  })

  it('找回密码页应复用当前博客认证主题布局', () => {
    expect(forgotPasswordView).toContain('class="blog-forgot-password-container mo-auth-page"')
    expect(forgotPasswordView).toContain('<BlogLayout>')
    expect(forgotPasswordView).not.toContain('<BlogNav')
    expect(forgotPasswordView).not.toContain("from '@/components/BlogNav.vue'")
    expect(forgotPasswordView).toContain("from '@/components/BlogLayout.vue'")
    expect(forgotPasswordView).toContain('html.dark .mo-auth-page')
    expect(forgotPasswordView).toContain("router.push('/blog/auth/login')")
  })

  it('关于页应降噪为当前主题页面结构', () => {
    expect(aboutView).toContain('class="about-page mo-about-page"')
    expect(aboutView).toContain('class="about-shell"')
    expect(aboutView).toContain('<BlogPageHeader')
    expect(aboutView).toContain('variant="panel"')
    expect(aboutView).toContain('class="about-stat-strip"')
    expect(aboutView).toContain('var(--mo-p600)')
    expect(aboutView).toContain('var(--mo-n50)')
    expect(aboutView).not.toContain('email-icon')
    expect(aboutView).not.toContain('github-icon')
    expect(aboutView).not.toContain('weibo-icon')
    expect(aboutView).not.toContain('hero-section')
    expect(aboutView).not.toContain('hero-wave-bg')
    expect(aboutView).not.toContain('hero-bottom-wave')
    expect(aboutView).not.toContain('linear-gradient(135deg, #0f766e 0%, #134e4a 100%)')
  })

  it('归档页不应保留旧浅紫和深紫独立配色', () => {
    const archiveLegacyColors = /#f8f9ff|#f5f5ff|#e8e9ff|#e5e5ff|#2e2e45|#3a3a55/i

    expect(archiveView).not.toMatch(archiveLegacyColors)
    expect(archiveView).toContain('background: var(--mo-n50);')
    expect(archiveView).toContain('html.dark .archive-page')
  })

  it('博客用户菜单进入管理后台应直接访问后台路由', () => {
    expect(blogLayout).toContain("router.push('/admin/blog/article')")
    expect(blogLayout).not.toContain("window.location.href = '/login?redirect=/admin'")
  })

  it('列表型页面头部和封面标记应保持低饱和', () => {
    const heavyHeaderGradient = 'linear-gradient(135deg, #0f766e 0%, #134e4a 100%)'
    const heavyBadgeGradient =
      'linear-gradient(135deg, rgba(15, 118, 110, 0.95), rgba(17, 94, 89, 0.95))'
    const heavyOverlayGradient =
      'linear-gradient(135deg, rgba(15, 118, 110, 0.3) 0%, rgba(17, 94, 89, 0.3) 100%)'

    expect(categoryView).not.toContain(heavyHeaderGradient)
    expect(tagView).not.toContain(heavyHeaderGradient)
    expect(archiveView).not.toContain(heavyHeaderGradient)
    expect(categoryView).not.toContain(heavyBadgeGradient)
    expect(tagView).not.toContain(heavyBadgeGradient)
    expect(archiveView).not.toContain(heavyOverlayGradient)
    expect(categoryView).toContain('background: var(--mo-n50);')
    expect(tagView).toContain('background: var(--mo-n50);')
    expect(archiveView).toContain('background: var(--mo-n50);')
  })

  it('公共博客页面应减少装饰性动效和过大圆角', () => {
    expect(archiveView).not.toContain('animation: bounce 2s ease-in-out infinite')
    expect(archiveView).not.toContain('animation: pulse 2s ease-in-out infinite')
    expect(archiveView).not.toMatch(/border-radius:\s*(1[2-9]|[2-9][0-9])px/)
    expect(categoryView).not.toMatch(/border-radius:\s*(1[2-9]|[2-9][0-9])px/)
    expect(tagView).not.toMatch(/border-radius:\s*(1[2-9]|[2-9][0-9])px/)
  })

  it('博客布局不应在只有旧 token 且用户信息为空时渲染用户下拉菜单', () => {
    expect(blogLayout).toContain('v-if="userStore.token && userStore.name"')
  })

  it('首页和公共布局应复用全局 mo 主题 token', () => {
    // 检查组件是否使用了全局变量
    expect(homeView).toContain('var(--mo-p600)')
    expect(homeView).toContain('var(--mo-n50)')
    expect(blogLayout).toContain('var(--mo-p600)')
    expect(blogLayout).toContain('var(--mo-n50)')
  })

  it('文章详情页应复用全局 mo 主题 token', () => {
    expect(articleDetailView).not.toMatch(/--[pn][0-9]+:/)
    expect(articleDetailView).not.toContain('var(--p')
    expect(articleDetailView).not.toContain('var(--n')
    expect(articleDetailView).toContain('var(--mo-p600)')
    expect(articleDetailView).toContain('var(--mo-n50)')
  })

  it('分类和标签页应复用全局 mo 主题 token', () => {
    const themeHardcodes = /#0f766e|#134e4a|#115e59|#1c1917|#292524|#fafaf9|#f0fdfa|#e7e5e4/i

    expect(categoryView).not.toMatch(themeHardcodes)
    expect(categoryOverviewView).not.toMatch(themeHardcodes)
    expect(tagView).not.toMatch(themeHardcodes)
    expect(tagOverviewView).not.toMatch(themeHardcodes)
    expect(categoryView).toContain('var(--mo-p700)')
    expect(categoryView).toContain('var(--mo-n50)')
    expect(categoryOverviewView).toContain('var(--mo-p600)')
    expect(tagView).toContain('var(--mo-n50)')
    expect(tagOverviewView).toContain('var(--mo-p600)')
  })

  it('归档页应复用全局 mo 主题 token', () => {
    const themeHardcodes = /#0f766e|#134e4a|#115e59|#1c1917|#292524|#fafaf9|#f0fdfa|#e7e5e4/i

    expect(archiveView).not.toMatch(themeHardcodes)
    expect(archiveView).toContain('var(--mo-p600)')
    expect(archiveView).toContain('var(--mo-n50)')
  })

  it('博客认证页应复用全局 mo 主题 token', () => {
    const themeHardcodes = /#0f766e|#134e4a|#115e59|#1c1917|#292524|#fafaf9|#f0fdfa|#e7e5e4/i

    expect(registerView).not.toMatch(themeHardcodes)
    expect(forgotPasswordView).not.toMatch(themeHardcodes)
    expect(registerView).toContain('var(--mo-p600)')
    expect(forgotPasswordView).toContain('var(--mo-p600)')
  })
})
