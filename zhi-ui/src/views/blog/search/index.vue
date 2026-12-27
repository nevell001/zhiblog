<template>
  <BlogLayout>
    <BlogPageShell class="search-page" width="narrow">
      <BlogPageHeader
        variant="inline"
        title="搜索文章"
        :description="isSearchEnabled ? '输入关键词，检索标题与正文内容' : '搜索功能已关闭'"
      >
        <div v-if="isSearchEnabled" class="search-form">
          <input
            v-model="keyword"
            type="text"
            placeholder="输入关键词搜索文章..."
            aria-label="搜索文章"
            @keyup.enter="runSearch"
          />
          <button type="button" @click="runSearch">搜索</button>
        </div>
      </BlogPageHeader>

      <div v-if="isSearchEnabled" class="search-body">
        <div v-if="loading" v-loading="loading" class="search-loading"></div>

        <template v-else-if="hasSearched">
          <el-empty v-if="searchError" :description="searchError">
            <el-button type="primary" @click="doSearch(currentPage)">重新搜索</el-button>
          </el-empty>
          <template v-else>
            <div v-if="results.length > 0" class="search-summary">
              找到 {{ total }} 篇与
              <strong>“{{ query }}”</strong>
              相关的文章
            </div>
            <el-empty v-else-if="query" description="没有找到相关文章，换个关键词试试吧">
              <el-button type="primary" @click="resetSearch">清除搜索</el-button>
            </el-empty>

            <BlogContentCard
              v-for="article in results"
              :key="article.id"
              tag="article"
              class="result-card"
              clickable
              @click="goArticle(article.id)"
            >
              <div class="result-card-title">{{ article.title }}</div>
              <p v-if="article.summary" class="result-card-excerpt">{{ article.summary }}</p>
              <div class="result-card-meta">
                <span class="author">{{ article.authorName || '作者' }}</span>
                <span class="dot">·</span>
                <span>{{ formatDate(article.createTime) }}</span>
                <span class="dot">·</span>
                <span>
                  <el-icon><View /></el-icon>
                  {{ article.viewCount || 0 }}
                </span>
                <span class="dot">·</span>
                <span>
                  <el-icon><ChatDotRound /></el-icon>
                  {{ article.commentCount || 0 }}
                </span>
              </div>
            </BlogContentCard>

            <div v-if="total > pageSize" class="search-pagination">
              <button :disabled="currentPage <= 1" @click="changePage(currentPage - 1)">
                上一页
              </button>
              <span class="page-info">第 {{ currentPage }} / {{ totalPages }} 页</span>
              <button :disabled="currentPage >= totalPages" @click="changePage(currentPage + 1)">
                下一页
              </button>
            </div>
          </template>
        </template>
      </div>
    </BlogPageShell>
  </BlogLayout>
</template>

<script setup lang="ts" name="BlogSearch">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { View, ChatDotRound } from '@element-plus/icons-vue'
import BlogLayout from '@/components/BlogLayout.vue'
import BlogPageShell from '@/components/BlogPageShell.vue'
import BlogPageHeader from '@/components/BlogPageHeader.vue'
import BlogContentCard from '@/components/BlogContentCard.vue'
import { searchArticles } from '@/api/blog/article'
import { createRequestGuard } from '@/utils/requestGuard'
import { useBlogSettingsStore } from '@/stores/blogSettings'
import { parseTime } from '@/utils/zhi'
import logger from '@/utils/logger'

const route = useRoute()
const router = useRouter()
const blogSettingsStore = useBlogSettingsStore()

const blogSettings = computed(() => blogSettingsStore.blogSettings)
const isSearchEnabled = computed(() => blogSettingsStore.isFeatureEnabled('search_enabled'))

const keyword = ref('')
const query = ref('')
const results = ref([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const hasSearched = ref(false)
const searchError = ref('')

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

const formatDate = (date: string) => {
  return parseTime(date, '{y}-{m}-{d}')
}

const requestGuard = createRequestGuard()

const doSearch = async (page = 1) => {
  const kw = keyword.value.trim() || String(route.query.q || '').trim()
  if (!kw) {
    hasSearched.value = true
    results.value = []
    total.value = 0
    return
  }
  // 同步 URL，便于分享与刷新
  router.replace({ path: '/blog/search', query: kw ? { q: kw } : {} })

  loading.value = true
  try {
    const params = { pageNum: page, pageSize: pageSize.value }
    const token = requestGuard.next()
    const response = await searchArticles(kw, params)
    // 连续输入/快速翻页时，慢的旧响应不能覆盖新结果
    if (!requestGuard.isLatest(token)) return
    results.value = response.rows || []
    total.value = response.total || 0
    query.value = kw
    keyword.value = kw
    currentPage.value = page
    hasSearched.value = true
    searchError.value = ''
  } catch (error) {
    // 区分"请求失败"与"无结果"：失败时给出错误提示和重试入口，而不是伪装成搜索无结果
    logger.error('搜索请求失败:', error)
    results.value = []
    total.value = 0
    query.value = kw
    keyword.value = kw
    hasSearched.value = true
    searchError.value = '搜索失败，请检查网络后重试'
  } finally {
    loading.value = false
  }
}

const changePage = (page: number) => {
  if (page < 1) return
  doSearch(page)
}

// 供模板点击/回车调用的无参入口
const runSearch = () => {
  doSearch(1)
}

const resetSearch = () => {
  keyword.value = ''
  results.value = []
  total.value = 0
  query.value = ''
  hasSearched.value = false
  router.replace('/blog/search')
}

const goArticle = (id: number) => {
  if (id) router.push(`/blog/article/${id}`)
}

// 从 URL 初始化或关键词变化时重新搜索
const initialKeyword = String(route.query.q || '').trim()
if (initialKeyword) {
  keyword.value = initialKeyword
  doSearch(1)
}

watch(
  () => route.query.q,
  q => {
    const next = String(q || '').trim()
    if (next && next !== query.value) {
      keyword.value = next
      doSearch(1)
    }
  }
)
</script>

<style scoped>
.search-form {
  display: flex;
  gap: var(--mo-sp-2);
  max-width: 560px;
}
.search-form input {
  flex: 1;
  padding: var(--mo-sp-2) var(--mo-sp-3);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  font-size: var(--mo-fs-sm);
  outline: none;
  background: var(--mo-n0);
  color: var(--mo-n800);
}
.search-form input:focus {
  border-color: var(--mo-p600);
}
.search-form button {
  padding: 0 var(--mo-sp-5);
  border: none;
  border-radius: var(--mo-r-md);
  background: var(--mo-p600);
  color: var(--mo-on-primary);
  font-size: var(--mo-fs-sm);
  cursor: pointer;
}
.search-loading {
  min-height: 160px;
}

html.dark .search-form input,
html.dark .search-pagination button {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
  color: var(--mo-n100);
}
.search-summary {
  margin-bottom: var(--mo-sp-3);
  font-size: var(--mo-fs-sm);
  color: var(--el-text-color-secondary, #606266);
}
.result-card {
  padding: var(--mo-sp-4) var(--mo-sp-5);
  margin-bottom: var(--mo-sp-3);
}
.result-card-title {
  font-size: var(--mo-fs-lg);
  font-weight: 600;
  color: var(--el-text-color-primary, #303133);
}
.result-card:hover .result-card-title {
  color: var(--mo-primary-text, #409eff);
}
.result-card-excerpt {
  margin: var(--mo-sp-2) 0 var(--mo-sp-2);
  font-size: var(--mo-fs-sm);
  line-height: 1.6;
  color: var(--el-text-color-regular, #606266);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.result-card-meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--mo-sp-2);
  font-size: var(--mo-fs-xs);
  color: var(--el-text-color-secondary, #909399);
}
.result-card-meta .author {
  color: var(--mo-primary-text, #409eff);
}
.dot {
  color: var(--el-border-color, #dcdfe6);
}
.search-pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--mo-sp-3);
  margin-top: var(--mo-sp-6);
}
.search-pagination button {
  padding: var(--mo-sp-2) var(--mo-sp-4);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  background: var(--mo-n0);
  color: var(--mo-n600);
  cursor: pointer;
}
.search-pagination button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}
.page-info {
  font-size: var(--mo-fs-sm);
  color: var(--el-text-color-secondary, #909399);
}
</style>
