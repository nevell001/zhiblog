<template>
  <BlogLayout>
    <div class="category-detail-page">
      <BlogPageHeader
        variant="band"
        width="wide"
        :title="categoryName"
        :description="categoryDescription"
      >
        <template #icon>
          <el-icon><Menu /></el-icon>
        </template>
        <template #meta>
          <span class="category-stat">
            <el-icon><DocumentCopy /></el-icon>
            {{ total }} 篇文章
          </span>
        </template>
        <template #actions>
          <router-link to="/blog/category" class="category-back-link">
            <el-button plain>全部分类</el-button>
          </router-link>
        </template>
      </BlogPageHeader>

      <main class="category-detail-main">
        <div v-if="parentCategory || childCategories.length" class="category-relations">
          <span v-if="parentCategory" class="category-relation">
            所属栏目
            <router-link :to="'/blog/category/' + parentCategory.id">
              {{ parentCategory.name }}
            </router-link>
          </span>
          <span v-if="childCategories.length" class="category-relation">
            子栏目
            <router-link
              v-for="child in childCategories"
              :key="child.id ?? child.name"
              :to="'/blog/category/' + child.id"
            >
              {{ child.name }}
            </router-link>
          </span>
        </div>

        <div class="category-article-head">
          <h2>栏目文章</h2>
          <span>{{ total }} 篇</span>
        </div>

        <ArticleListSkeleton v-if="loading" />

        <ArticleEmptyState
          v-else-if="articleList.length === 0"
          :icon="DocumentCopy"
          description="该分类下还没有文章，敬请期待..."
        />

        <div v-else class="category-article-list">
          <article v-for="article in articleList" :key="article.id" class="category-article">
            <router-link :to="'/blog/article/' + article.id" class="category-article__link">
              <span class="category-article__date" aria-hidden="true">
                <span class="category-article__year">{{ articleYear(article.createTime) }}</span>
                <strong>{{ articleMonthDay(article.createTime) }}</strong>
              </span>

              <span class="category-article__body">
                <span class="category-article__title">{{ article.title }}</span>
                <span v-if="article.summary" class="category-article__summary">
                  {{ article.summary }}
                </span>
                <span class="category-article__meta">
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
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from '@/plugins/element-plus-service'
import { DocumentCopy, Menu } from '@element-plus/icons-vue'
import BlogLayout from '@/components/BlogLayout.vue'
import BlogPageHeader from '@/components/BlogPageHeader.vue'
import ArticleEmptyState from '@/components/ArticleEmptyState.vue'
import ArticleListSkeleton from '@/components/ArticleListSkeleton.vue'
import BlogPager from '@/components/BlogPager.vue'
import { getCategoryDetail, getCategoryList } from '@/api/blog/category'
import { getArticlesByCategory } from '@/api/blog/article'
import { useBlogSettingsStore } from '@/stores/blogSettings'
import { logger } from '@/utils/logger'

interface CategoryItem {
  id?: number
  name: string
  description?: string
  parentId?: number
}

const route = useRoute()
const blogSettingsStore = useBlogSettingsStore()

const category = ref<CategoryItem | null>(null)
const categories = ref<CategoryItem[]>([])
const articleList = ref<any[]>([])
const total = ref(0)
const loading = ref(false)

const queryParams = reactive({
  pageNum: 1,
  pageSize: 10,
  categoryId: null as number | null,
  status: 1
})

const categoryName = computed(() => category.value?.name || '文章分类')
const categoryDescription = computed(() => category.value?.description || '浏览该栏目下的所有文章')

const parentCategory = computed(() => {
  const parentId = Number(category.value?.parentId) || 0
  if (!parentId) return null
  return categories.value.find(item => item.id === parentId) || null
})

const childCategories = computed(() =>
  categories.value.filter(item => Number(item.parentId) === Number(category.value?.id))
)

const viewCountEnabled = computed(() => blogSettingsStore.isFeatureEnabled('view_count_enabled'))

const normalizeCategory = (item: Record<string, unknown>): CategoryItem => ({
  id: typeof item.id === 'number' ? item.id : undefined,
  name: String(item.name || ''),
  description: typeof item.description === 'string' ? item.description : undefined,
  parentId: Number(item.parentId ?? item.parent_id) || 0
})

const loadCategoryTree = async () => {
  try {
    const response = await getCategoryList({ pageSize: 100 })
    const list = Array.isArray(response)
      ? response
      : Array.isArray(response?.data)
        ? response.data
        : response?.rows || []
    categories.value = (Array.isArray(list) ? list : [])
      .filter(item => item && typeof item === 'object')
      .map(item => normalizeCategory(item as Record<string, unknown>))
  } catch (error) {
    logger.error('获取分类目录失败:', error)
    categories.value = []
  }
}

const loadCategoryDetail = async (categoryId: number) => {
  try {
    const response = await getCategoryDetail(categoryId)
    const data = response.data || response
    category.value = normalizeCategory(data as unknown as Record<string, unknown>)
  } catch (error) {
    logger.error('获取分类详情失败:', error)
    ElMessage.error('获取分类详情失败')
  }
}

const loadCategoryArticles = async (page = queryParams.pageNum) => {
  if (!queryParams.categoryId) {
    articleList.value = []
    return
  }

  loading.value = true
  try {
    const response = await getArticlesByCategory(queryParams.categoryId, {
      ...queryParams,
      pageNum: page,
      includeChildren: true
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
    logger.error('获取分类文章失败:', error)
    ElMessage.error('获取文章列表失败')
  } finally {
    loading.value = false
  }
}

const handlePageChange = (page: number) => {
  loadCategoryArticles(page)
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

onMounted(loadCategoryTree)

watch(
  () => route.params.id,
  newId => {
    const rawId = Array.isArray(newId) ? newId[0] : newId
    const categoryId = Number(rawId)
    if (!Number.isFinite(categoryId) || categoryId <= 0) {
      category.value = null
      queryParams.categoryId = null
      articleList.value = []
      total.value = 0
      return
    }

    queryParams.categoryId = categoryId
    queryParams.pageNum = 1
    category.value = null
    articleList.value = []
    total.value = 0
    loadCategoryDetail(categoryId)
    loadCategoryArticles(1)
  },
  { immediate: true }
)
</script>

<style scoped>
.category-detail-page {
  min-height: 100vh;
  background: var(--mo-n50);
}

.category-detail-page :deep(.mo-page-header__title) {
  font-family: var(--mo-font-reading);
}

.category-back-link {
  text-decoration: none;
}

.category-stat {
  display: inline-flex;
  align-items: center;
  gap: var(--mo-sp-2);
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
}

.category-detail-main {
  width: min(var(--mo-page-width-standard), 100%);
  margin: 0 auto;
  padding: var(--mo-sp-6) var(--mo-sp-5) var(--mo-sp-10);
}

.category-relations {
  display: flex;
  flex-wrap: wrap;
  gap: var(--mo-sp-5);
  padding: var(--mo-sp-3) 0 var(--mo-sp-4);
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
}

.category-relation {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: var(--mo-sp-2);
}

.category-relation a {
  color: var(--mo-p700);
  text-decoration: none;
}

.category-relation a:hover {
  text-decoration: underline;
}

.category-article-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--mo-sp-4);
  padding-bottom: var(--mo-sp-4);
  border-bottom: 1px solid var(--mo-n200);
}

.category-article-head h2 {
  margin: 0;
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-2xl);
  font-weight: 600;
}

.category-article-head span {
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
}

.category-article {
  border-bottom: 1px solid var(--mo-n200);
}

.category-article__link {
  display: grid;
  grid-template-columns: 4.5rem minmax(0, 1fr);
  align-items: start;
  gap: var(--mo-sp-5);
  padding: var(--mo-sp-6) 0;
  color: var(--mo-n800);
  text-decoration: none;
  transition: background-color 0.16s ease;
}

.category-article__link:hover {
  background: var(--mo-n100);
}

.category-article__date {
  display: flex;
  flex-direction: column;
  gap: var(--mo-sp-1);
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  text-align: right;
}

.category-article__year {
  font-size: var(--mo-fs-xs);
  font-variant-numeric: tabular-nums;
}

.category-article__date strong {
  color: var(--mo-n700);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-xl);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  line-height: 1.2;
}

.category-article__body {
  display: block;
  min-width: 0;
}

.category-article__title {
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

.category-article__summary {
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

.category-article__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--mo-sp-2);
  margin-top: var(--mo-sp-3);
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-xs);
}

html.dark .category-detail-page {
  background: var(--mo-n900);
}

html.dark .category-relations {
  color: var(--mo-n400);
}

html.dark .category-relation a {
  color: var(--mo-p300);
}

html.dark .category-article-head,
html.dark .category-article {
  border-color: var(--mo-n700);
}

html.dark .category-article-head h2,
html.dark .category-article__title,
html.dark .category-article__date strong {
  color: var(--mo-n100);
}

html.dark .category-stat,
html.dark .category-article-head span,
html.dark .category-article__date,
html.dark .category-article__meta {
  color: var(--mo-n400);
}

html.dark .category-article__summary {
  color: var(--mo-n300);
}

html.dark .category-article__link:hover {
  background: var(--mo-n800);
}

@media (max-width: 768px) {
  .category-detail-main {
    padding: var(--mo-sp-6) var(--mo-sp-4) var(--mo-sp-9);
  }

  .category-article__link {
    grid-template-columns: minmax(0, 1fr);
    gap: var(--mo-sp-3);
    padding: var(--mo-sp-5) 0;
  }

  .category-article__date {
    display: none;
  }

  .category-article__title {
    font-size: var(--mo-fs-xl);
    white-space: normal;
  }
}
</style>
