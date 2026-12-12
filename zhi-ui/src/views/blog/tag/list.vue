<template>
  <BlogLayout>
    <div class="tag-index-page">
      <BlogPageHeader
        variant="band"
        width="wide"
        title="文章标签"
        :description="`共 ${activeTags.length} 个标签 · 按文章数排序`"
      >
        <template #icon>
          <el-icon><PriceTag /></el-icon>
        </template>
      </BlogPageHeader>

      <main v-loading="loading" class="tag-index-main">
        <div v-if="!loading && activeTags.length === 0" class="tag-index-empty">
          <el-empty description="暂无标签">
            <router-link to="/blog">
              <el-button type="primary" plain>返回首页</el-button>
            </router-link>
          </el-empty>
        </div>

        <div v-else class="tag-index-grid">
          <router-link
            v-for="tag in activeTags"
            :key="tag.id ?? tag.name"
            :to="tag.id ? `/blog/tag/${tag.id}` : '/blog/tag'"
            class="tag-row"
            :style="tagAccentStyle(tag)"
            :title="`${tag.name}：${tag.articleCount} 篇文章`"
          >
            <span class="tag-row__marker" aria-hidden="true"></span>
            <span class="tag-row__body">
              <span class="tag-row__head">
                <span class="tag-row__name">{{ tag.name }}</span>
                <span class="tag-row__count">{{ tag.articleCount }} 篇</span>
              </span>
              <span v-if="tag.latestTitle" class="tag-row__latest">
                最近：{{ tag.latestTitle }}
              </span>
            </span>
          </router-link>
        </div>
      </main>
    </div>
  </BlogLayout>
</template>

<script setup lang="ts" name="BlogTagOverview">
import { computed, onMounted, ref } from 'vue'
import { PriceTag } from '@element-plus/icons-vue'
import BlogLayout from '@/components/BlogLayout.vue'
import BlogPageHeader from '@/components/BlogPageHeader.vue'
import { getTagCloud } from '@/api/blog/tag'

interface TagCloudItem {
  id?: number
  name: string
  description?: string
  color?: string
  articleCount: number
  latestTitle?: string
  latestId?: number
}

const loading = ref(false)
const tags = ref<TagCloudItem[]>([])

const normalize = (list: unknown): TagCloudItem[] =>
  (Array.isArray(list) ? list : [])
    .filter(
      (item): item is Record<string, unknown> =>
        !!item && typeof item === 'object' && typeof (item as TagCloudItem).name === 'string'
    )
    .map(item => ({
      id: typeof item.id === 'number' ? item.id : undefined,
      name: String(item.name),
      description: typeof item.description === 'string' ? item.description : undefined,
      color: typeof item.color === 'string' && item.color ? item.color : undefined,
      articleCount: Number(item.article_count) || 0,
      latestTitle:
        typeof item.latest_article_title === 'string' ? item.latest_article_title : undefined,
      latestId: typeof item.latest_article_id === 'number' ? item.latest_article_id : undefined
    }))
    .sort((a, b) => b.articleCount - a.articleCount || a.name.localeCompare(b.name))

// 空标签不进入读者目录；保留后台标签，等有文章后再出现。
const activeTags = computed(() => tags.value.filter(tag => tag.articleCount > 0))

const tagAccentStyle = (tag: TagCloudItem) =>
  tag.color ? { '--tag-accent': tag.color } : undefined

const loadTags = async () => {
  loading.value = true
  try {
    const response = (await getTagCloud()) as any
    const list = Array.isArray(response)
      ? response
      : Array.isArray(response?.data)
        ? response.data
        : response?.rows || []
    tags.value = normalize(list)
  } catch {
    tags.value = []
  } finally {
    loading.value = false
  }
}

onMounted(loadTags)
</script>

<style scoped>
.tag-index-page {
  min-height: 100vh;
  background: var(--mo-n50);
}

.tag-index-main {
  width: min(var(--mo-page-width-wide), 100%);
  margin: 0 auto;
  padding: var(--mo-sp-8) var(--mo-sp-5) var(--mo-sp-10);
}

.tag-index-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: var(--mo-sp-8);
  border-top: 1px solid var(--mo-n200);
}

.tag-row {
  display: grid;
  grid-template-columns: 3px minmax(0, 1fr);
  align-items: center;
  gap: var(--mo-sp-4);
  min-height: 84px;
  padding: var(--mo-sp-4) 0 var(--mo-sp-4) var(--mo-sp-4);
  border-bottom: 1px solid var(--mo-n200);
  color: var(--mo-n800);
  text-decoration: none;
  transition: background-color 0.16s ease;
}

.tag-row:hover {
  background: var(--mo-n100);
}

.tag-row__marker {
  width: 3px;
  height: 30px;
  border-radius: var(--mo-r-full);
  background: var(--tag-accent, var(--mo-p600));
}

.tag-row__body {
  min-width: 0;
}

.tag-row__head {
  display: flex;
  align-items: baseline;
  gap: var(--mo-sp-3);
}

.tag-row__name {
  min-width: 0;
  overflow: hidden;
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-xl);
  font-weight: 600;
  line-height: 1.35;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tag-row__count {
  flex: none;
  color: var(--mo-n500);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-xs);
  font-variant-numeric: tabular-nums;
}

.tag-row__latest {
  display: block;
  margin-top: var(--mo-sp-1);
  overflow: hidden;
  color: var(--mo-n600);
  font-family: var(--mo-font-ui);
  font-size: var(--mo-fs-sm);
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tag-index-empty {
  padding: var(--mo-sp-10) 0;
}

html.dark .tag-index-page {
  background: var(--mo-n900);
}

html.dark .tag-index-grid {
  border-color: var(--mo-n700);
}

html.dark .tag-row {
  border-color: var(--mo-n700);
  color: var(--mo-n200);
}

html.dark .tag-row:hover {
  background: var(--mo-n800);
}

html.dark .tag-row__name {
  color: var(--mo-n100);
}

html.dark .tag-row__count,
html.dark .tag-row__latest {
  color: var(--mo-n400);
}

@media (max-width: 900px) {
  .tag-index-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 768px) {
  .tag-index-main {
    padding: var(--mo-sp-6) var(--mo-sp-4) var(--mo-sp-9);
  }

  .tag-row {
    min-height: 76px;
  }

  .tag-row__name {
    font-size: var(--mo-fs-lg);
  }
}
</style>
