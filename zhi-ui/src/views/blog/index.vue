<template>
  <BlogLayout>
    <div class="blog-home-v2 mo-home-page">
      <header class="home-hero">
        <div class="hero-inner">
          <div class="hero-copy">
            <h1>{{ blogSettings.blog_name || '我的博客' }}</h1>
            <p class="hero-intro">
              {{ blogSettings.blog_desc || '这里记录技术、读书与生活。' }}
            </p>
            <div v-if="isSearchEnabled" class="search-box">
              <input
                v-model="searchKeyword"
                type="text"
                placeholder="搜索文章、作者、标签..."
                aria-label="搜索文章"
                @keyup.enter="handleSearch"
              />
              <button type="button" @click="handleSearch">搜索</button>
            </div>
          </div>
        </div>
      </header>

      <main class="home-layout">
        <section class="home-feed">
          <article v-if="featuredArticle" class="hero-feature">
            <router-link
              v-if="featuredArticle.coverUrl"
              :to="`/blog/article/${featuredArticle.id}`"
              class="feature-cover"
            >
              <img :src="featuredArticle.coverUrl" :alt="featuredArticle.title" loading="lazy" />
            </router-link>
            <div class="feature-copy">
              <p class="feature-label">头条</p>
              <h2 class="feature-title">
                <router-link :to="`/blog/article/${featuredArticle.id}`">
                  {{ featuredArticle.title }}
                </router-link>
              </h2>
              <p v-if="featuredArticle.summary" class="feature-summary">
                {{ featuredArticle.summary }}
              </p>
              <div class="feature-meta">
                <span>{{ formatDate(featuredArticle.createTime) }}</span>
                <span class="dot-sep">·</span>
                <span>{{ featuredArticle.viewCount || 0 }} 阅读</span>
              </div>
            </div>
          </article>

          <div class="feed-head">
            <h2 class="feed-title">最新文章</h2>
            <span class="feed-count">共 {{ total }} 篇</span>
          </div>

          <p v-if="!loading && articles.length === 0" class="feed-empty">
            还没有发布文章，先去后台写一篇吧。
          </p>

          <BlogContentCard
            v-for="article in feedArticles"
            :key="article.id"
            tag="article"
            class="feed-item"
            clickable
            @click="goToArticle(article.id)"
          >
            <div class="row-date" aria-hidden="true">
              <span class="row-year">{{ formatYear(article.createTime) }}</span>
              <span class="row-day">{{ formatMonthDay(article.createTime) }}</span>
            </div>

            <div class="body">
              <div
                v-if="Number(article.isTop) === 1 || Number(article.isRecommend) === 1"
                class="flag-row"
              >
                <span v-if="Number(article.isTop) === 1" class="flag flag-top">置顶</span>
                <span v-if="Number(article.isRecommend) === 1" class="flag flag-rec">推荐</span>
              </div>
              <div v-if="article.tags?.length" class="tags">
                <router-link
                  v-for="(tag, index) in article.tags.slice(0, 2)"
                  :key="tag.id"
                  :to="`/blog/tag/${tag.id}`"
                  class="tag"
                  :class="tagClass(Number(index))"
                  @click.stop
                >
                  {{ tag.name }}
                </router-link>
              </div>
              <h3 class="title">{{ article.title }}</h3>
              <p class="excerpt">
                {{ article.summary || '这篇文章暂时没有摘要，点击进入阅读全文。' }}
              </p>
              <div class="meta">
                <router-link
                  v-if="article.authorId"
                  class="author clickable"
                  :to="`/blog/author/${article.authorId}`"
                  @click.stop
                >
                  <span class="avatar-sm">{{ (article.authorName || '作').charAt(0) }}</span>
                  {{ article.authorName || '作者' }}
                </router-link>
                <span v-else class="author">
                  <span class="avatar-sm">{{ (article.authorName || '作').charAt(0) }}</span>
                  {{ article.authorName || '作者' }}
                </span>
                <span class="dot-sep">·</span>
                <span>
                  <el-icon><View /></el-icon>
                  {{ article.viewCount || 0 }}
                </span>
                <span class="dot-sep">·</span>
                <span>
                  <el-icon><ChatDotRound /></el-icon>
                  {{ article.commentCount || 0 }}
                </span>
              </div>
            </div>
          </BlogContentCard>

          <div v-if="total > 0" class="pagination">
            <button
              class="pg"
              :disabled="currentPage <= 1"
              @click="handleCurrentChange(currentPage - 1)"
            >
              ‹
            </button>
            <template v-for="(item, idx) in pageItems" :key="`${item}-${idx}`">
              <span v-if="item === '…'" class="pg pg-ellipsis">…</span>
              <button
                v-else
                class="pg"
                :class="{ active: item === currentPage }"
                :disabled="item === currentPage"
                @click="handleCurrentChange(item as number)"
              >
                {{ item }}
              </button>
            </template>
            <button
              class="pg"
              :disabled="currentPage >= totalPages"
              @click="handleCurrentChange(currentPage + 1)"
            >
              ›
            </button>
          </div>
        </section>

        <aside v-if="isSidebarEnabled">
          <div class="sidebar-widget author-card">
            <div class="widget-title">关于博主</div>
            <div class="author-body">
              <div class="author-avatar">
                <img
                  v-if="hasBlogAvatar"
                  :src="blogSettingsStore.getBlogAvatar"
                  :alt="blogSettings.blog_author || '博主头像'"
                  loading="lazy"
                  @error="avatarLoadFailed = true"
                />
                <span v-else>{{ authorInitial }}</span>
              </div>
              <div class="author-meta">
                <div class="author-name">{{ blogSettings.blog_author || '博主' }}</div>
                <div class="author-bio">{{ blogSettings.blog_desc || '分享技术与生活的点滴' }}</div>
              </div>
            </div>
          </div>

          <div class="sidebar-widget">
            <div class="widget-title">分类导航</div>
            <div class="cat-list">
              <router-link to="/blog" class="cat-item active">
                全部文章
                <span class="count">{{ total }}</span>
              </router-link>
              <router-link
                v-for="category in categories"
                :key="category.id"
                :to="`/blog/category/${category.id}`"
                class="cat-item"
              >
                {{ category.name }}
                <span class="count">{{ category.articleCount || category.count || 0 }}</span>
              </router-link>
            </div>
          </div>

          <div class="sidebar-widget">
            <div class="widget-title">热门标签</div>
            <div class="tag-cloud">
              <router-link
                v-for="(tag, index) in tags"
                :key="tag.id || tag.name"
                :to="`/blog/tag/${tag.id}`"
                class="tc"
                :class="{ lg: index % 5 === 0, md: index % 3 === 0 }"
              >
                {{ tag.name }}
              </router-link>
            </div>
          </div>

          <div class="sidebar-widget">
            <div class="widget-title">热门文章</div>
            <router-link
              v-for="(article, index) in popularArticles.slice(0, 5)"
              :key="article.id"
              class="hot-item"
              :to="`/blog/article/${article.id}`"
            >
              <span class="rank" :class="{ top: index < 3 }">{{ index + 1 }}</span>
              <div>
                <div class="htitle">{{ article.title }}</div>
                <div class="hmeta">
                  <el-icon><View /></el-icon>
                  {{ article.viewCount || 0 }} ·
                  <el-icon><ChatDotRound /></el-icon>
                  {{ article.commentCount || 0 }}
                </div>
              </div>
            </router-link>
          </div>

          <div class="sidebar-widget">
            <div class="widget-title">联系我们</div>
            <button class="contact-entry" type="button" @click="openContact">与博主取得联系</button>
          </div>
        </aside>
      </main>

      <!-- 联系弹窗 -->
      <div
        v-if="showContact"
        ref="contactModalRef"
        class="contact-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="contact-modal-title"
        tabindex="-1"
        @click.self="closeContact"
      >
        <div class="contact-card">
          <button
            class="contact-close"
            type="button"
            aria-label="关闭联系我们弹窗"
            @click="closeContact"
          >
            &times;
          </button>
          <h3 id="contact-modal-title">联系我们</h3>
          <p>邮箱：{{ blogSettings.blog_email || 'hello@example.com' }}</p>
        </div>
      </div>
    </div>
  </BlogLayout>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, computed, watch, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { View, ChatDotRound } from '@element-plus/icons-vue'
import BlogLayout from '@/components/BlogLayout.vue'
import BlogContentCard from '@/components/BlogContentCard.vue'
import { getArticleList, getBlogSettings, getHotArticles } from '@/api/blog'
import { getCategoryList } from '@/api/blog/category'
import { getTagCloud } from '@/api/blog/tag'
import { useBlogSettingsStore } from '@/stores/blogSettings'
import { logger } from '@/utils/logger'
import { parseTime } from '@/utils/zhi'
import { buildPageItems } from '@/utils/pageItems'

const router = useRouter()
const blogSettingsStore = useBlogSettingsStore()

const articles = ref([])
const popularArticles = ref([])
const categories = ref([])
const tags = ref([])
const blogSettings = computed(() => blogSettingsStore.blogSettings)

// 侧边栏作者卡：头像来自博客设置 blog_avatar，无头像或加载失败时回落昵称首字
const avatarLoadFailed = ref(false)
watch(
  () => blogSettingsStore.blogSettings.blog_avatar,
  () => {
    avatarLoadFailed.value = false
  }
)
const hasBlogAvatar = computed(
  () => Boolean(blogSettingsStore.blogSettings.blog_avatar?.trim()) && !avatarLoadFailed.value
)
const authorInitial = computed(() => (blogSettings.value.blog_author || '博').charAt(0))
const loading = ref(true)
const currentPage = ref(1)
const DEFAULT_PAGE_SIZE = 5
const pageSize = computed(() => {
  const value = Number(blogSettingsStore.blogSettings.page_size)
  if (!Number.isFinite(value) || value < 1) return DEFAULT_PAGE_SIZE
  return Math.min(Math.floor(value), 50)
})
const total = ref(0)
const searchKeyword = ref('')
const showContact = ref(false)
const contactModalRef = ref<HTMLElement | null>(null)
let contactReturnFocus: HTMLElement | null = null

function openContact() {
  contactReturnFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
  showContact.value = true
}

function closeContact() {
  showContact.value = false
}

// 打开时把焦点移入对话框，关闭时还给触发按钮；ESC 由全局监听处理
watch(showContact, async open => {
  if (open) {
    await nextTick()
    contactModalRef.value?.focus()
  } else if (contactReturnFocus && document.contains(contactReturnFocus)) {
    contactReturnFocus.focus()
    contactReturnFocus = null
  }
})

function handleContactKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && showContact.value) closeContact()
}

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const pageItems = computed<(number | '…')[]>(() =>
  buildPageItems(totalPages.value, currentPage.value)
)

// 首页第一页把最新一篇作为头条，其余文章进入“最新文章”列表；第二页起不再重复头条。
const featuredArticle = computed(() => (currentPage.value === 1 ? articles.value[0] : null))
const feedArticles = computed(() =>
  featuredArticle.value ? articles.value.slice(1) : articles.value
)

// 前台功能开关统一走 store 判定（search_enabled / sidebar_enabled 默认开启）
const isSearchEnabled = computed(() => blogSettingsStore.isFeatureEnabled('search_enabled'))
const isSidebarEnabled = computed(() => blogSettingsStore.isFeatureEnabled('sidebar_enabled'))

const formatDate = (date: string) => {
  return parseTime(date, '{y}-{m}-{d}')
}

const formatYear = (date: string) => parseTime(date, '{y}')
const formatMonthDay = (date: string) => parseTime(date, '{m}-{d}')

const tagClass = (index: number) => {
  return index === 0 ? 'tag-blue' : 'tag-gray'
}

const goToArticle = (id: number) => {
  if (id) router.push(`/blog/article/${id}`)
}

const handleCurrentChange = (page: number) => {
  if (loading.value || page === currentPage.value) return
  currentPage.value = page
  loadArticles()
}

// 前往独立搜索页
const handleSearch = () => {
  const keyword = searchKeyword.value.trim()
  router.push({ path: '/blog/search', query: keyword ? { q: keyword } : {} })
}

let articleRequestSeq = 0
const loadArticles = async () => {
  const seq = ++articleRequestSeq
  try {
    loading.value = true
    const params = {
      pageNum: currentPage.value,
      pageSize: pageSize.value,
      status: 1
    }
    const response = await getArticleList(params)
    // 快速翻页时只接受最后一次请求的响应，避免旧响应覆盖新页
    if (seq !== articleRequestSeq) return
    articles.value = response.rows || []
    total.value = response.total || 0
  } catch (error) {
    logger.error('加载文章失败:', error)
  } finally {
    if (seq === articleRequestSeq) loading.value = false
  }
}

const loadPopularArticles = async () => {
  try {
    const response = await getHotArticles({ pageSize: 6 })
    popularArticles.value = response.rows || []
  } catch (error) {
    logger.error('加载热门文章失败:', error)
  }
}

const loadSidebarData = async () => {
  try {
    const [categoryResponse, tagResponse] = await Promise.all([
      getCategoryList({ pageNum: 1, pageSize: 8 }),
      getTagCloud()
    ])
    categories.value = categoryResponse.rows || categoryResponse.data || []
    const tagResult = tagResponse as any
    tags.value = Array.isArray(tagResult) ? tagResult : tagResult.data || []
  } catch (error) {
    logger.error('加载侧栏数据失败:', error)
    categories.value = []
    tags.value = []
  }
}

const loadBlogSettings = async () => {
  try {
    const response = await getBlogSettings()
    const settings = response.data || {}
    blogSettingsStore.updateBlogSettings(settings)
  } catch (error) {
    logger.error('加载设置失败:', error)
  }
}

onMounted(async () => {
  window.addEventListener('keydown', handleContactKeydown)
  // 先拿 blog_setting（含 page_size），再决定首页每页拉多少篇
  await loadBlogSettings()
  pageSizeReady = true
  await Promise.all([loadArticles(), loadPopularArticles(), loadSidebarData()])
})

onUnmounted(() => {
  window.removeEventListener('keydown', handleContactKeydown)
})

// 设置里改了每页文章数后：回到第 1 页并重新按新 pageSize 拉取
let pageSizeReady = false
watch(pageSize, () => {
  if (!pageSizeReady) return
  if (currentPage.value !== 1) currentPage.value = 1
  loadArticles()
})
</script>

<style scoped>
.mo-home-page {
  min-height: 100vh;
  padding-top: var(--mo-sp-10);
  background: var(--mo-n50);
  color: var(--mo-n800);
  font-family: var(--mo-font-ui);
}

.mo-home-page .home-hero {
  padding: var(--mo-sp-11) var(--mo-sp-7) var(--mo-sp-9);
  background: var(--mo-n0);
  border-bottom: 1px solid var(--mo-n200);
  color: var(--mo-n900);
  text-align: center;
}

.mo-home-page .hero-inner {
  width: min(var(--mo-page-width-narrow), 100%);
  margin: 0 auto;
}

.mo-home-page .hero-copy {
  min-width: 0;
}

.mo-home-page .home-hero h1 {
  max-width: 820px;
  margin: 0 auto var(--mo-sp-4);
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-home-title-size);
  font-weight: 700;
  line-height: 1.08;
  letter-spacing: -0.02em;
}

.mo-home-page .home-hero h1::after {
  content: '';
  display: block;
  width: var(--mo-sp-9);
  height: 3px;
  margin: var(--mo-sp-5) auto 0;
  background: var(--mo-p600);
}

.mo-home-page .hero-intro {
  max-width: 640px;
  margin: 0 auto var(--mo-sp-6);
  color: var(--mo-n600);
  font-size: var(--mo-fs-lg);
  line-height: 1.8;
}

.mo-home-page .hero-feature {
  margin-bottom: var(--mo-sp-7);
  padding-bottom: var(--mo-sp-7);
  border-bottom: 1px solid var(--mo-n200);
}

.mo-home-page .feature-cover {
  display: block;
  margin-bottom: var(--mo-sp-5);
  overflow: hidden;
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  aspect-ratio: 3 / 1;
}

.mo-home-page .feature-cover img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.mo-home-page .feature-copy {
  max-width: 760px;
}

.mo-home-page .feature-label {
  margin: 0 0 var(--mo-sp-3);
  color: var(--mo-p700);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-xs);
  font-weight: 700;
}

.mo-home-page .feature-title {
  margin: 0 0 var(--mo-sp-3);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-3xl);
  font-weight: 700;
  line-height: 1.3;
}

.mo-home-page .feature-title a {
  color: var(--mo-n900);
  text-decoration: none;
}

.mo-home-page .feature-title a:hover {
  color: var(--mo-p700);
}

.mo-home-page .feature-summary {
  display: -webkit-box;
  margin: 0 0 var(--mo-sp-4);
  overflow: hidden;
  color: var(--mo-n600);
  font-size: var(--mo-fs-md);
  line-height: 1.8;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
}

.mo-home-page .feature-meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--mo-sp-2);
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
}

/* 搜索与标题共用左对齐基线：编辑式布局刻意不居中，避免和右侧头条形成两个视觉中心。 */
.mo-home-page .home-hero .search-box {
  display: flex;
  align-items: center;
  max-width: var(--mo-page-width-narrow);
  width: 100%;
  margin: 0 auto;
  padding: 0;
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  background: var(--mo-n0);
}

.mo-home-page .home-hero .search-box input {
  flex: 1;
  min-width: 0;
  padding: var(--mo-sp-3) var(--mo-sp-4);
  border: none;
  outline: none;
  background: transparent;
  color: var(--mo-n800);
  font-size: var(--mo-fs-md);
}

.mo-home-page .home-hero .search-box button {
  padding: var(--mo-sp-3) var(--mo-sp-5);
  border: none;
  border-radius: 0 var(--mo-r-sm) var(--mo-r-sm) 0;
  background: var(--mo-p600);
  color: var(--mo-on-primary);
  font-size: var(--mo-fs-md);
  font-weight: 500;
  cursor: pointer;
}

.mo-home-page .home-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: var(--mo-sp-7);
  max-width: var(--mo-page-width-wide);
  margin: 0 auto;
  padding: var(--mo-sp-7);
}

.mo-home-page .home-feed {
  min-width: 0;
}

.mo-home-page .feed-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--mo-sp-4);
  margin-bottom: var(--mo-sp-4);
  padding-bottom: var(--mo-sp-3);
  border-bottom: 1px solid var(--mo-n200);
}

.mo-home-page .feed-title {
  margin: 0;
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-2xl);
  font-weight: 700;
}

.mo-home-page .feed-count {
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
}

.mo-home-page .feed-empty {
  margin: 0;
  padding: var(--mo-sp-8) var(--mo-sp-5);
  border: 1px dashed var(--mo-n200);
  border-radius: var(--mo-r-md);
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
  text-align: center;
}

.mo-home-page .feed-item {
  display: grid;
  grid-template-columns: var(--mo-sp-10) minmax(0, 1fr);
  gap: var(--mo-sp-5);
  margin-bottom: var(--mo-sp-3);
  padding: var(--mo-sp-5);
}

.mo-home-page .row-date {
  display: flex;
  flex-direction: column;
  gap: var(--mo-sp-1);
  padding-top: var(--mo-sp-1);
  border-right: 1px solid var(--mo-n200);
  color: var(--mo-n500);
}

.mo-home-page .row-year {
  font-size: var(--mo-fs-xs);
  letter-spacing: 0.08em;
}

.mo-home-page .row-day {
  color: var(--mo-n700);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-xl);
  font-weight: 700;
  line-height: 1.1;
}

.mo-home-page .feed-item .body {
  min-width: 0;
}

.mo-home-page .feed-item .tags {
  display: flex;
  gap: var(--mo-sp-2);
  margin-bottom: var(--mo-sp-2);
}

.mo-home-page .feed-item .title {
  margin: 0 0 var(--mo-sp-2);
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-xl);
  font-weight: 600;
  line-height: 1.4;
}

.mo-home-page .feed-item .excerpt {
  display: -webkit-box;
  margin: 0 0 var(--mo-sp-3);
  overflow: hidden;
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
  line-height: 1.7;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.mo-home-page .feed-item .meta {
  display: flex;
  align-items: center;
  gap: var(--mo-sp-3);
  color: var(--mo-n500);
  font-size: var(--mo-fs-xs);
}

.mo-home-page .feed-item .meta .author {
  display: flex;
  align-items: center;
  gap: var(--mo-sp-2);
  color: var(--mo-n600);
  font-weight: 500;
  text-decoration: none;
}
.mo-home-page .feed-item .meta .author.clickable {
  cursor: pointer;
}
.mo-home-page .feed-item .meta .author.clickable:hover {
  color: var(--mo-p600);
}

.mo-home-page .avatar-sm {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--mo-p100);
  /* p600 在 p100 上只有 3.55:1，小字号用 p700 达到 AA（4.68:1） */
  color: var(--mo-p700);
  font-size: var(--mo-fs-xs);
  font-weight: 600;
}

.mo-home-page .dot-sep {
  color: var(--mo-n500);
}

.mo-home-page .sidebar-widget {
  margin-bottom: var(--mo-sp-5);
  padding: var(--mo-sp-5);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-lg);
  background: var(--mo-n0);
}

.mo-home-page .author-body {
  display: flex;
  align-items: center;
  gap: var(--mo-sp-3);
}

.mo-home-page .author-avatar {
  width: 56px;
  height: 56px;
  flex-shrink: 0;
  border-radius: 50%;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--mo-p100);
  color: var(--mo-p600);
  font-weight: 700;
  font-size: var(--mo-fs-lg);
}

.mo-home-page .author-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.mo-home-page .author-meta {
  min-width: 0;
}

.mo-home-page .author-name {
  font-weight: 600;
  color: var(--mo-n800);
}

.mo-home-page .author-bio {
  font-size: var(--mo-fs-sm);
  color: var(--mo-n500);
  line-height: 1.5;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.mo-home-page .widget-title {
  display: flex;
  align-items: center;
  gap: var(--mo-sp-2);
  margin-bottom: var(--mo-sp-3);
  color: var(--mo-n800);
  font-size: var(--mo-fs-sm);
  font-weight: 600;
}

.mo-home-page .widget-title::before {
  content: '';
  width: 3px;
  height: 16px;
  border-radius: 2px;
  background: var(--mo-p500);
}

.mo-home-page .cat-list {
  display: flex;
  flex-direction: column;
  gap: var(--mo-sp-1);
}

.mo-home-page .cat-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--mo-sp-2) var(--mo-sp-3);
  border-radius: var(--mo-r-md);
  color: var(--mo-n600);
  font-size: var(--mo-fs-sm);
  cursor: pointer;
  text-decoration: none;
}

.mo-home-page .cat-item:hover,
.mo-home-page .cat-item.active {
  background: var(--mo-p50);
  color: var(--mo-p700);
  font-weight: 500;
}

.mo-home-page .cat-item .count {
  padding: 2px var(--mo-sp-2);
  border-radius: var(--mo-r-full);
  background: var(--mo-n100);
  color: var(--mo-n600);
  font-size: var(--mo-fs-xs);
}

.mo-home-page .tag-cloud {
  display: flex;
  flex-wrap: wrap;
  gap: var(--mo-sp-2);
}

.mo-home-page .tc {
  padding: var(--mo-sp-1) var(--mo-sp-3);
  border-radius: var(--mo-r-full);
  background: var(--mo-n100);
  color: var(--mo-n600);
  font-size: var(--mo-fs-xs);
  text-decoration: none;
}

.mo-home-page .tc:hover,
.mo-home-page .tc.lg {
  background: var(--mo-p50);
  color: var(--mo-p700);
}

.mo-home-page .tc.md {
  background: var(--mo-n100);
  color: var(--mo-n600);
}

.mo-home-page .hot-item {
  display: flex;
  gap: var(--mo-sp-2);
  align-items: flex-start;
  margin-bottom: var(--mo-sp-3);
  color: inherit;
  text-decoration: none;
  cursor: pointer;
}

.mo-home-page .hot-item:focus-visible {
  outline: 2px solid var(--mo-p600);
  outline-offset: 2px;
}

.mo-home-page .rank {
  width: 24px;
  flex-shrink: 0;
  color: var(--mo-n500);
  font-size: var(--mo-fs-lg);
  font-weight: 700;
  text-align: center;
}

.mo-home-page .rank.top {
  color: var(--mo-p600);
}

.mo-home-page .htitle {
  color: var(--mo-n800);
  font-size: var(--mo-fs-sm);
  font-weight: 500;
  line-height: 1.4;
}

.mo-home-page .hot-item:hover .htitle {
  color: var(--mo-p600);
}

.mo-home-page .hmeta {
  margin-top: 2px;
  color: var(--mo-n500);
  font-size: var(--mo-fs-xs);
}

.mo-home-page .contact-entry {
  width: 100%;
  padding: var(--mo-sp-2) var(--mo-sp-3);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  background: var(--mo-n0);
  color: var(--mo-n600);
  font-size: var(--mo-fs-sm);
  text-align: center;
  cursor: pointer;
  transition:
    border-color 0.2s ease,
    color 0.2s ease;
}

.mo-home-page .contact-entry:hover {
  border-color: var(--mo-p600);
  color: var(--mo-p600);
}

.mo-home-page .pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--mo-sp-2);
  padding: var(--mo-sp-7) 0;
}

.mo-home-page .pg {
  min-width: 34px;
  height: 34px;
  padding: 0 var(--mo-sp-2);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--mo-n0);
  color: var(--mo-n600);
  font-size: var(--mo-fs-sm);
  cursor: pointer;
}

.mo-home-page .pg:disabled:not(.active) {
  opacity: 0.45;
  cursor: not-allowed;
}

.mo-home-page .pg-ellipsis {
  border: none;
  background: transparent;
  cursor: default;
}

.mo-home-page .pg.active {
  border-color: var(--el-color-primary, #409eff);
  background: var(--el-color-primary, #409eff);
  /* 亮色主色（#409eff/#00d4ff）上的白字不达 AA，改用与主色配对的前景色 */
  color: var(--mo-on-primary, #fff);
}

/* 置顶/推荐标识（与上传裁剪比例、分页排序同期的后台能力前台化） */
.mo-home-page .flag-row {
  display: flex;
  gap: var(--mo-sp-1);
  margin-bottom: var(--mo-sp-2);
}

.mo-home-page .flag {
  padding: var(--mo-sp-1) var(--mo-sp-2);
  border-radius: var(--mo-r-full);
  font-size: var(--mo-fs-xs);
  font-weight: 600;
  line-height: 1.6;
}

.mo-home-page .flag-top {
  /* 浅色下 EP 的 danger 文字在 light-9 上只有 2.6:1，改用同色系深色字 */
  color: #b91c1c;
  background: #fef2f2;
  border: 1px solid #fecaca;
}

.mo-home-page .flag-rec {
  /* warning 文字在 light-9 上只有 2.0:1，改用 amber-700 */
  color: #b45309;
  background: #fffbeb;
  border: 1px solid #fde68a;
}

html.dark .mo-home-page .flag-top {
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
  border-color: var(--el-color-danger-light-5);
}

html.dark .mo-home-page .flag-rec {
  color: var(--el-color-warning);
  background: var(--el-color-warning-light-9);
  border-color: var(--el-color-warning-light-5);
}

.mo-home-page .tag {
  display: inline-flex;
  align-items: center;
  padding: var(--mo-sp-1) var(--mo-sp-3);
  border-radius: var(--mo-r-full);
  font-size: var(--mo-fs-xs);
  font-weight: 500;
}

.mo-home-page .tag-blue {
  background: var(--mo-p50);
  color: var(--mo-p700);
}

.mo-home-page .tag-gray {
  background: var(--mo-n100);
  color: var(--mo-n600);
}

.mo-home-page .search-result-note {
  margin-bottom: var(--mo-sp-4);
  color: var(--mo-n600);
  font-size: var(--mo-fs-sm);
}

.mo-home-page .search-result-note button {
  margin-left: var(--mo-sp-3);
  color: var(--mo-p600);
}

@media (max-width: 768px) {
  .mo-home-page .home-hero {
    padding: var(--mo-sp-7) var(--mo-sp-4);
  }

  .mo-home-page .hero-inner {
    grid-template-columns: 1fr;
    gap: var(--mo-sp-7);
  }

  .mo-home-page .home-hero h1 {
    font-size: var(--mo-fs-3xl);
  }

  .mo-home-page .feed-item {
    grid-template-columns: var(--mo-sp-9) minmax(0, 1fr);
    gap: var(--mo-sp-4);
    padding: var(--mo-sp-4);
  }

  .mo-home-page .feed-item .title {
    font-size: var(--mo-fs-lg);
  }

  .mo-home-page .home-layout {
    grid-template-columns: 1fr;
    gap: var(--mo-sp-4);
    padding: var(--mo-sp-4);
  }
}

.contact-modal {
  outline: none;
  position: fixed;
  inset: 0;
  z-index: 200;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--mo-sp-5);
  background: rgba(28, 25, 23, 0.42);
  backdrop-filter: blur(4px);
}

.contact-card {
  position: relative;
  width: min(400px, 100%);
  padding: var(--mo-sp-7);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-lg);
  background: var(--mo-n0);
  box-shadow: var(--mo-shadow-md);
}

.contact-card h3 {
  margin: 0 0 var(--mo-sp-3);
  color: var(--mo-n900);
  font-size: var(--mo-fs-xl);
  font-weight: 700;
  letter-spacing: 0;
}

.contact-card p {
  margin: 0;
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
  line-height: 1.7;
}

.contact-close {
  position: absolute;
  top: 14px;
  right: 16px;
  border: none;
  background: transparent;
  color: var(--mo-n500);
  cursor: pointer;
  font-size: var(--mo-fs-2xl);
  line-height: 1;
}

.contact-close:hover {
  color: var(--mo-p600);
}

/* 深色模式 */
/* 默认主题深色：将深色覆盖规则引用的 --mo-n* 映射到 --el-* 变量（Tech Blue 深蓝），
   使博客首页与默认主题深色配色一致。Mo-Blog 主题深色用 :root 棕色原值（不需映射）。 */
html.dark .mo-home-page {
  --mo-n900: var(--el-bg-color);
  --mo-n800: var(--el-bg-color-overlay);
  --mo-n700: var(--el-border-color);
  --mo-n500: var(--el-text-color-regular);
  --mo-n400: var(--el-text-color-regular);
  --mo-n300: var(--el-text-color-regular);
  --mo-n200: var(--el-text-color-primary);
  --mo-n100: var(--el-text-color-primary);
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
}

/* Mo-Blog 主题深色：恢复棕色色阶（覆盖默认主题映射）
   n300/n400 是次要文字色，深色下必须是浅灰（原 #57534e/#78716c 比背景还深） */
html.dark.theme-mo-blog .mo-home-page {
  --mo-n900: #1c1917;
  --mo-n800: #292524;
  --mo-n700: #44403c;
  --mo-n500: #a8a29e;
  --mo-n400: #a8a29e;
  --mo-n300: #a8a29e;
  --mo-n200: #d6d3d1;
  --mo-n100: #f5f5f4;
  background: var(--mo-n900);
  color: var(--mo-n200);
}

html.dark .mo-home-page .home-hero {
  background: var(--mo-n900);
  border-bottom-color: var(--mo-n800);
}

html.dark .mo-home-page .home-hero h1 {
  color: var(--mo-n100);
}

html.dark .mo-home-page .hero-intro {
  color: var(--mo-n300);
}

html.dark .mo-home-page .hero-feature {
  border-bottom-color: var(--mo-n700);
}

html.dark .mo-home-page .feature-cover {
  border-color: var(--mo-n700);
}

html.dark .mo-home-page .feature-label {
  color: var(--mo-p300);
}

html.dark .mo-home-page .feature-title a {
  color: var(--mo-n100);
}

html.dark .mo-home-page .feature-title a:hover {
  color: var(--mo-p300);
}

html.dark .mo-home-page .feature-summary,
html.dark .mo-home-page .feature-meta {
  color: var(--mo-n300);
}

html.dark .mo-home-page .home-hero h1::after {
  background: var(--mo-p400);
}

html.dark .mo-home-page .home-hero .search-box {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
}

html.dark .mo-home-page .home-hero .search-box input {
  color: var(--mo-n100);
}

html.dark .mo-home-page .feed-head {
  border-bottom-color: var(--mo-n800);
}

html.dark .mo-home-page .feed-empty {
  border-color: var(--mo-n700);
  color: var(--mo-n400);
}

html.dark .mo-home-page .feed-title {
  color: var(--mo-n100);
}

html.dark .mo-home-page .feed-count,
html.dark .mo-home-page .row-year {
  color: var(--mo-n400);
}

html.dark .mo-home-page .row-date {
  border-right-color: var(--mo-n700);
}

html.dark .mo-home-page .row-day {
  color: var(--mo-n200);
}

html.dark .mo-home-page .feed-item .title {
  color: var(--mo-n100);
}

html.dark .mo-home-page .feed-item .excerpt,
html.dark .mo-home-page .feed-item .meta {
  color: var(--mo-n500);
}

html.dark .mo-home-page .feed-item .meta .author {
  color: var(--mo-n400);
}

html.dark .mo-home-page .sidebar-widget {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
}

html.dark .mo-home-page .widget-title {
  color: var(--mo-n100);
}

html.dark .mo-home-page .cat-item {
  color: var(--mo-n400);
}

html.dark .mo-home-page .cat-item:hover,
html.dark .mo-home-page .cat-item.active {
  background: var(--mo-p50);
  color: var(--mo-p300);
}

html.dark .mo-home-page .cat-item .count {
  background: var(--mo-n700);
  color: var(--mo-n200);
}

html.dark .mo-home-page .tc {
  background: var(--mo-n700);
  color: var(--mo-n200);
}

html.dark .mo-home-page .tc:hover,
html.dark .mo-home-page .tc.lg {
  background: var(--mo-p50);
  color: var(--mo-p300);
}

html.dark .mo-home-page .htitle {
  color: var(--mo-n200);
}

html.dark .mo-home-page .htitle:hover {
  color: var(--mo-p300);
}

html.dark .mo-home-page .hmeta {
  color: var(--mo-n500);
}

html.dark .mo-home-page .pg {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
  color: var(--mo-n400);
}

html.dark .mo-home-page .pg.active {
  background: var(--el-color-primary, #409eff);
  border-color: var(--el-color-primary, #409eff);
  color: var(--mo-on-primary, #fff);
}

html.dark .mo-home-page .tag-blue {
  background: var(--mo-p50);
  color: var(--mo-p300);
}

html.dark .mo-home-page .tag-gray {
  background: var(--mo-n700);
  color: var(--mo-n200);
}

html.dark .mo-home-page .search-result-note {
  color: var(--mo-n300);
}

html.dark .mo-home-page .search-result-note button {
  color: var(--mo-p300);
}

html.dark .contact-card {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
}

html.dark .contact-card h3 {
  color: var(--mo-n100);
}

html.dark .contact-card p {
  color: var(--mo-n400);
}

html.dark .contact-close {
  color: var(--mo-n400);
}

html.dark .contact-close:hover {
  color: var(--mo-p300);
}

html.dark .mo-home-page .contact-entry {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
  color: var(--mo-n400);
}

html.dark .mo-home-page .contact-entry:hover {
  border-color: var(--mo-p600);
  color: var(--mo-p300);
}

/* p600 不参与深色重映射（Mo-Blog 下仍是深竹青），深色下强调色文字改用 p300 */
html.dark .mo-home-page .avatar-sm,
html.dark .mo-home-page .rank.top {
  color: var(--mo-p300);
}

html.dark .mo-home-page .feed-item .meta .author.clickable:hover {
  color: var(--mo-p300);
}
</style>
