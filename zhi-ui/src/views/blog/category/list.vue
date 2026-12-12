<template>
  <BlogLayout>
    <div class="category-index-page">
      <BlogPageHeader
        variant="band"
        width="wide"
        title="文章分类"
        :description="`共 ${categories.length} 个分类 · 按主题浏览`"
      >
        <template #icon>
          <el-icon><Menu /></el-icon>
        </template>
        <template #actions>
          <router-link to="/blog/tag" class="category-tag-link">
            <el-button plain>按标签浏览</el-button>
          </router-link>
        </template>
      </BlogPageHeader>

      <main v-loading="loading" class="category-index-main">
        <div v-if="!loading && categories.length === 0" class="category-index-empty">
          <el-empty description="暂无分类">
            <router-link to="/blog">
              <el-button type="primary" plain>返回首页</el-button>
            </router-link>
          </el-empty>
        </div>

        <div v-else class="category-map">
          <section
            v-for="(group, index) in categoryGroups"
            :key="group.id ?? group.name"
            class="category-group"
          >
            <router-link
              :to="group.id ? `/blog/category/${group.id}` : '/blog/category'"
              class="category-root"
              :class="{ 'is-empty': !group.articleCount }"
              :title="`${group.name}：${group.totalCount} 篇文章`"
            >
              <span class="category-index" aria-hidden="true">{{ padIndex(index + 1) }}</span>
              <span class="category-root__body">
                <span class="category-root__head">
                  <span class="category-root__name">{{ group.name }}</span>
                  <span class="category-root__count">{{ group.totalCount }} 篇</span>
                </span>
                <span v-if="group.description" class="category-root__desc">
                  {{ group.description }}
                </span>
              </span>
            </router-link>

            <div v-if="group.children.length > 0" class="category-children">
              <router-link
                v-for="child in group.children"
                :key="child.id ?? child.name"
                :to="child.id ? `/blog/category/${child.id}` : '/blog/category'"
                class="category-child"
                :class="{ 'is-empty': !child.articleCount }"
              >
                <span class="category-child__branch" aria-hidden="true">└</span>
                <span class="category-child__name">{{ child.name }}</span>
                <span class="category-child__count">{{ child.articleCount }} 篇</span>
              </router-link>
            </div>
          </section>
        </div>
      </main>
    </div>
  </BlogLayout>
</template>

<script setup lang="ts" name="BlogCategoryOverview">
import { computed, onMounted, ref } from 'vue'
import { Menu } from '@element-plus/icons-vue'
import BlogLayout from '@/components/BlogLayout.vue'
import BlogPageHeader from '@/components/BlogPageHeader.vue'
import { getCategoryList } from '@/api/blog/category'

interface CategoryItem {
  id?: number
  name: string
  description?: string
  parentId?: number
  articleCount?: number
  sortOrder?: number
}

interface CategoryGroup extends CategoryItem {
  children: CategoryItem[]
  totalCount: number
}

const loading = ref(false)
const categories = ref<CategoryItem[]>([])

const normalizeCount = (value: unknown) => {
  const count = Number(value)
  return Number.isFinite(count) ? count : 0
}

const normalize = (list: unknown): CategoryItem[] =>
  (Array.isArray(list) ? list : [])
    .filter(
      (item): item is Record<string, unknown> =>
        !!item && typeof item === 'object' && typeof (item as CategoryItem).name === 'string'
    )
    .map(item => ({
      id: typeof item.id === 'number' ? item.id : undefined,
      name: String(item.name),
      description: typeof item.description === 'string' ? item.description : undefined,
      parentId: typeof item.parent_id === 'number' ? item.parent_id : Number(item.parentId) || 0,
      articleCount: normalizeCount(item.articleCount ?? item.article_count ?? item.count),
      sortOrder: Number(item.sortOrder ?? item.sort_order) || 0
    }))
    .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0) || a.name.localeCompare(b.name))

const countSubtree = (category: CategoryItem): number => {
  const children = categories.value.filter(item => Number(item.parentId) === Number(category.id))
  return (
    (Number(category.articleCount) || 0) +
    children.reduce((sum, child) => sum + countSubtree(child), 0)
  )
}

const categoryGroups = computed<CategoryGroup[]>(() => {
  const byParent = new Map<number, CategoryItem[]>()
  const roots: CategoryItem[] = []

  categories.value.forEach(category => {
    const parentId = Number(category.parentId) || 0
    if (parentId === 0) {
      roots.push(category)
    } else {
      const children = byParent.get(parentId) || []
      children.push(category)
      byParent.set(parentId, children)
    }
  })

  // 防御脏数据：父分类不存在时把子分类提升为根，避免整组消失。
  byParent.forEach((children, parentId) => {
    if (!roots.some(root => root.id === parentId)) {
      roots.push(...children)
    }
  })

  return roots.map(root => {
    const children = (byParent.get(root.id ?? -1) || []).sort(
      (a, b) => (a.sortOrder || 0) - (b.sortOrder || 0) || a.name.localeCompare(b.name)
    )
    return {
      ...root,
      children,
      totalCount: countSubtree(root)
    }
  })
})

const padIndex = (index: number) => String(index).padStart(2, '0')

const loadCategories = async () => {
  loading.value = true
  try {
    const response = await getCategoryList({ pageSize: 100 })
    // /blog/category/list 不分页，分类数组位于 data；同时兼容 rows 与裸数组。
    const list = Array.isArray(response)
      ? response
      : Array.isArray(response?.data)
        ? response.data
        : response?.rows || []
    categories.value = normalize(list)
  } catch {
    categories.value = []
  } finally {
    loading.value = false
  }
}

onMounted(loadCategories)
</script>

<style scoped>
.category-index-page {
  min-height: 100vh;
  background: var(--mo-n50);
}

.category-index-main {
  width: min(var(--mo-page-width-wide), 100%);
  margin: 0 auto;
  padding: var(--mo-sp-8) var(--mo-sp-5) var(--mo-sp-10);
}

.category-map {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: var(--mo-sp-8);
  border-top: 1px solid var(--mo-n200);
}

.category-group {
  min-width: 0;
  border-bottom: 1px solid var(--mo-n200);
}

.category-root {
  display: grid;
  grid-template-columns: 2.5rem minmax(0, 1fr);
  align-items: start;
  gap: var(--mo-sp-4);
  padding: var(--mo-sp-5) 0 var(--mo-sp-4);
  color: var(--mo-n800);
  text-decoration: none;
  transition: background-color 0.16s ease;
}

.category-root:hover {
  background: var(--mo-n100);
}

.category-index {
  padding-top: var(--mo-sp-1);
  color: var(--mo-p600);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-xs);
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  letter-spacing: 0.06em;
}

.category-root__body {
  min-width: 0;
}

.category-root__head {
  display: flex;
  align-items: baseline;
  gap: var(--mo-sp-3);
}

.category-root__name {
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-xl);
  font-weight: 600;
  line-height: 1.35;
}

.category-root__count {
  flex: none;
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-xs);
  font-variant-numeric: tabular-nums;
}

.category-root__desc {
  display: block;
  margin-top: var(--mo-sp-1);
  overflow: hidden;
  color: var(--mo-n600);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
  line-height: 1.45;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.category-root.is-empty,
.category-child.is-empty {
  color: var(--mo-n500);
}

.category-children {
  padding: 0 0 var(--mo-sp-3) calc(var(--mo-sp-8) + var(--mo-sp-5));
}

.category-child {
  display: flex;
  align-items: baseline;
  gap: var(--mo-sp-2);
  padding: var(--mo-sp-2) 0;
  color: var(--mo-n600);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
  text-decoration: none;
}

.category-child:hover {
  color: var(--mo-p700);
}

.category-child__branch {
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
}

.category-child__name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.category-child__count {
  flex: none;
  color: var(--mo-n500);
  font-size: var(--mo-fs-xs);
  font-variant-numeric: tabular-nums;
}

.category-index-empty {
  padding: var(--mo-sp-10) 0;
}

html.dark .category-index-page {
  background: var(--mo-n900);
}

html.dark .category-map,
html.dark .category-group {
  border-color: var(--mo-n700);
}

html.dark .category-root {
  color: var(--mo-n200);
}

html.dark .category-root:hover {
  background: var(--mo-n800);
}

html.dark .category-root__name {
  color: var(--mo-n100);
}

html.dark .category-root__count,
html.dark .category-root__desc,
html.dark .category-child,
html.dark .category-child__count {
  color: var(--mo-n400);
}

html.dark .category-child__branch {
  color: var(--mo-n400);
}

@media (max-width: 900px) {
  .category-map {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 768px) {
  .category-index-main {
    padding: var(--mo-sp-6) var(--mo-sp-4) var(--mo-sp-9);
  }

  .category-root {
    grid-template-columns: 2rem minmax(0, 1fr);
    gap: var(--mo-sp-3);
  }

  .category-root__name {
    font-size: var(--mo-fs-lg);
  }

  .category-children {
    padding-left: calc(var(--mo-sp-8) + var(--mo-sp-3));
  }
}
</style>
