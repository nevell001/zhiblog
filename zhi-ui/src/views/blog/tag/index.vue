<template>
  <BlogLayout>
    <div class="tag-detail-page">
      <BlogPageHeader
        variant="band"
        width="wide"
        :title="tagName || '文章标签'"
        :description="tagDescription || '浏览标签“' + tagName + '”下的所有文章'"
      >
        <template #icon>
          <el-icon><PriceTag /></el-icon>
        </template>
        <template #meta>
          <span class="tag-stat">
            <el-icon><DocumentCopy /></el-icon>
            {{ total }} 篇文章
          </span>
          <span v-if="tagCreateTime" class="tag-stat">
            <el-icon><Calendar /></el-icon>
            创建于 {{ formatDate(tagCreateTime) }}
          </span>
        </template>
        <template #actions>
          <router-link to="/blog/tag" class="tag-back-link">
            <el-button plain>全部标签</el-button>
          </router-link>
        </template>
      </BlogPageHeader>

      <main class="tag-detail-main">
        <div class="tag-article-head">
          <h2>该标签下的文章</h2>
          <span>{{ total }} 篇</span>
        </div>

        <ArticleListSkeleton v-if="loading" />

        <ArticleEmptyState
          v-else-if="articleList.length === 0"
          :icon="PriceTag"
          description="该标签下还没有文章，敬请期待..."
        />

        <div v-else class="tag-article-list">
          <article v-for="article in articleList" :key="article.id" class="tag-article">
            <router-link :to="'/blog/article/' + article.id" class="tag-article__link">
              <span class="tag-article__date" aria-hidden="true">
                <span class="tag-article__year">{{ articleYear(article.createTime) }}</span>
                <strong>{{ articleMonthDay(article.createTime) }}</strong>
              </span>

              <span class="tag-article__body">
                <span class="tag-article__title">{{ article.title }}</span>
                <span v-if="article.summary" class="tag-article__summary">
                  {{ article.summary }}
                </span>
                <span class="tag-article__meta">
                  <span v-if="article.authorName">{{ article.authorName }}</span>
                  <span v-if="viewCountEnabled">· {{ article.viewCount || 0 }} 阅读</span>
                  <span v-if="article.commentCount">· {{ article.commentCount }} 评论</span>
                </span>
              </span>
            </router-link>
          </article>
        </div>

        <BlogPager
          v-if="!loading && total > 0"
          :total="total"
          :page-size="queryParams.pageSize"
          :page-num="queryParams.pageNum"
          @page-change="handlePageChange"
        />
      </main>
    </div>
  </BlogLayout>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from '@/plugins/element-plus-service'
import { Calendar, DocumentCopy, PriceTag } from '@element-plus/icons-vue'
import BlogLayout from '@/components/BlogLayout.vue'
import BlogPageHeader from '@/components/BlogPageHeader.vue'
import ArticleEmptyState from '@/components/ArticleEmptyState.vue'
import ArticleListSkeleton from '@/components/ArticleListSkeleton.vue'
import BlogPager from '@/components/BlogPager.vue'
import { getArticlesByTag, getTagDetail } from '@/api/blog/tag'
import { useBlogSettingsStore } from '@/stores/blogSettings'
import { logger } from '@/utils/logger'

const route = useRoute()
const blogSettingsStore = useBlogSettingsStore()

const tagName = ref('')
const tagDescription = ref('')
const tagCreateTime = ref('')
const total = ref(0)
const loading = ref(false)
const articleList = ref<any[]>([])

const queryParams = reactive({
  pageNum: 1,
  pageSize: 10,
  tagId: null as number | null
})

const viewCountEnabled = computed(() => blogSettingsStore.isFeatureEnabled('view_count_enabled'))

const loadTagArticles = async (page = queryParams.pageNum) => {
  if (!queryParams.tagId) {
    articleList.value = []
    return
  }

  loading.value = true
  try {
    const response = await getArticlesByTag(queryParams.tagId, {
      ...queryParams,
      pageNum: page
    })

    let rows: any[] = []
    let totalCount = 0

    if (response && Array.isArray(response.rows)) {
      rows = response.rows
      totalCount = response.total || 0
    } else if (response && Array.isArray(response)) {
      rows = response
      totalCount = response.length
    } else if (response && Array.isArray(response.data)) {
      rows = response.data
      totalCount = response.total || response.data.length
    }

    queryParams.pageNum = page
    articleList.value = rows
    total.value = totalCount
  } catch (error) {
    logger.error('获取标签文章失败:', error)
    ElMessage.error('获取文章列表失败')
  } finally {
    loading.value = false
  }
}

const loadTagDetail = async (tagId: number) => {
  try {
    const response = await getTagDetail(tagId)
    const tag = response.data || response

    tagName.value = tag.name || ''
    const description = tag.description || ''
    // 后台快速创建留下的占位描述对读者没有信息量，按无描述处理。
    tagDescription.value = description.startsWith('自动创建的标签：') ? '' : description
    tagCreateTime.value = tag.createTime || ''

    if (tag.articleCount !== undefined && tag.articleCount !== null) {
      total.value = Number(tag.articleCount) || 0
    }
  } catch (error) {
    logger.error('获取标签详情失败:', error)
    ElMessage.error('获取标签详情失败')
  }
}

const handlePageChange = (page: number) => {
  loadTagArticles(page)
}

const formatDate = (dateString: string) => {
  if (!dateString) return ''
  const date = new Date(dateString)
  if (Number.isNaN(date.getTime())) return dateString
  return date.toLocaleDateString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  })
}

const articleYear = (dateString: string) => {
  const date = new Date(dateString)
  return Number.isNaN(date.getTime()) ? '' : String(date.getFullYear())
}

const articleMonthDay = (dateString: string) => {
  const date = new Date(dateString)
  if (Number.isNaN(date.getTime())) return ''
  return (
    String(date.getMonth() + 1).padStart(2, '0') + '.' + String(date.getDate()).padStart(2, '0')
  )
}

watch(
  () => route.params.id,
  newId => {
    const rawId = Array.isArray(newId) ? newId[0] : newId
    const tagId = Number(rawId)
    if (!Number.isFinite(tagId) || tagId <= 0) {
      tagName.value = '所有标签'
      tagDescription.value = '浏览所有标签下的文章'
      queryParams.tagId = null
      articleList.value = []
      total.value = 0
      return
    }

    queryParams.tagId = tagId
    queryParams.pageNum = 1
    tagName.value = ''
    tagDescription.value = ''
    tagCreateTime.value = ''
    articleList.value = []
    total.value = 0
    loadTagDetail(tagId)
    loadTagArticles(1)
  },
  { immediate: true }
)
</script>

<style scoped>
.tag-detail-page {
  min-height: 100vh;
  background: var(--mo-n50);
}

.tag-detail-page :deep(.mo-page-header__title) {
  font-family: var(--mo-font-reading);
}

.tag-back-link {
  text-decoration: none;
}

.tag-stat {
  display: inline-flex;
  align-items: center;
  gap: var(--mo-sp-2);
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
}

.tag-detail-main {
  width: min(var(--mo-page-width-standard), 100%);
  margin: 0 auto;
  padding: var(--mo-sp-8) var(--mo-sp-5) var(--mo-sp-10);
}

.tag-article-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--mo-sp-4);
  padding-bottom: var(--mo-sp-4);
  border-bottom: 1px solid var(--mo-n200);
}

.tag-article-head h2 {
  margin: 0;
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-2xl);
  font-weight: 600;
}

.tag-article-head span {
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
}

.tag-article {
  border-bottom: 1px solid var(--mo-n200);
}

.tag-article__link {
  display: grid;
  grid-template-columns: 4.5rem minmax(0, 1fr);
  align-items: start;
  gap: var(--mo-sp-5);
  padding: var(--mo-sp-6) 0;
  color: var(--mo-n800);
  text-decoration: none;
  transition: background-color 0.16s ease;
}

.tag-article__link:hover {
  background: var(--mo-n100);
}

.tag-article__date {
  display: flex;
  flex-direction: column;
  gap: var(--mo-sp-1);
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  text-align: right;
}

.tag-article__year {
  font-size: var(--mo-fs-xs);
  font-variant-numeric: tabular-nums;
}

.tag-article__date strong {
  color: var(--mo-n700);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-xl);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  line-height: 1.2;
}

.tag-article__body {
  display: block;
  min-width: 0;
}

.tag-article__title {
  display: block;
  overflow: hidden;
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-2xl);
  font-weight: 600;
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tag-article__summary {
  display: -webkit-box;
  margin-top: var(--mo-sp-2);
  overflow: hidden;
  color: var(--mo-n600);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
  line-height: 1.65;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.tag-article__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--mo-sp-2);
  margin-top: var(--mo-sp-3);
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-xs);
}

html.dark .tag-detail-page {
  background: var(--mo-n900);
}

html.dark .tag-article-head,
html.dark .tag-article {
  border-color: var(--mo-n700);
}

html.dark .tag-article-head h2,
html.dark .tag-article__title,
html.dark .tag-article__date strong {
  color: var(--mo-n100);
}

html.dark .tag-stat,
html.dark .tag-article-head span,
html.dark .tag-article__date,
html.dark .tag-article__meta {
  color: var(--mo-n400);
}

html.dark .tag-article__summary {
  color: var(--mo-n300);
}

html.dark .tag-article__link:hover {
  background: var(--mo-n800);
}

@media (max-width: 768px) {
  .tag-detail-main {
    padding: var(--mo-sp-6) var(--mo-sp-4) var(--mo-sp-9);
  }

  .tag-article__link {
    grid-template-columns: minmax(0, 1fr);
    gap: var(--mo-sp-3);
    padding: var(--mo-sp-5) 0;
  }

  .tag-article__date {
    display: none;
  }

  .tag-article__title {
    font-size: var(--mo-fs-xl);
    white-space: normal;
  }
}
</style>
