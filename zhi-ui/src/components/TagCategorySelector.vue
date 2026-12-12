<template>
  <div class="tag-category-selector">
    <!-- 分类选择 -->
    <el-form-item v-if="showCategory" label="分类" prop="categoryId">
      <el-select
        v-model="localSelectedCategory"
        placeholder="请选择分类"
        clearable
        filterable
        style="width: 100%"
        @change="handleCategoryChange"
      >
        <el-option
          v-for="category in categoryOptions"
          :key="category.id"
          :label="category.name"
          :value="category.id"
        >
          <div style="display: flex; justify-content: space-between; align-items: center">
            <span>{{ category.name }}</span>
            <el-tag v-if="category.articleCount" size="small" type="info">
              {{ category.articleCount }}篇
            </el-tag>
          </div>
        </el-option>
      </el-select>
    </el-form-item>

    <!-- 标签选择 -->
    <el-form-item v-if="showTags" label="标签" prop="tagIds">
      <div class="tag-selector-container">
        <!-- 标签选择器 -->
        <el-select
          v-model="localSelectedTags"
          multiple
          :placeholder="placeholder"
          clearable
          filterable
          allow-create
          default-first-option
          no-data-text="输入名称后回车自动创建"
          collapse-tags
          collapse-tags-tooltip
          style="width: 100%; margin-bottom: 10px"
          @change="handleTagChange"
        >
          <el-option
            v-for="tag in tagOptions"
            :key="tag.id || tag.tagId"
            :label="tag.name || tag.tagName"
            :value="tag.id || tag.tagId"
          >
            <div style="display: flex; align-items: center">
              <el-tag
                :style="{
                  backgroundColor: tag.color || '#4f46e5',
                  color: 'white',
                  border: 'none'
                }"
                size="small"
              >
                <i v-if="tag.icon" :class="tag.icon" style="margin-right: 4px"></i>
                {{ tag.name || tag.tagName }}
              </el-tag>
            </div>
          </el-option>
        </el-select>

        <!-- 已选标签展示 -->
        <div v-if="selectedTagsDisplay.length > 0" class="selected-tags">
          <div class="selected-tags-label">已选标签：</div>
          <div class="selected-tags-list">
            <el-tag
              v-for="tag in selectedTagsDisplay"
              :key="tag.id || tag.tagId"
              :style="{
                backgroundColor: tag.color || '#4f46e5',
                color: 'white',
                border: 'none',
                margin: '2px 4px 2px 0'
              }"
              closable
              @close="removeTag(tag.id || tag.tagId)"
            >
              <i v-if="tag.icon" :class="tag.icon" style="margin-right: 4px"></i>
              {{ tag.name || tag.tagName }}
            </el-tag>
          </div>
        </div>
      </div>
    </el-form-item>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { listCategory } from '@/api/admin/blog/category'
import { listTag, addTag } from '@/api/admin/blog/tag'
import { ElMessage } from '@/plugins/element-plus-service'

// Props
const props = defineProps({
  selectedTags: {
    type: Array,
    default: () => []
  },
  selectedCategory: {
    type: [Number, String],
    default: null
  },
  showCategory: {
    type: Boolean,
    default: true
  },
  showTags: {
    type: Boolean,
    default: true
  },
  placeholder: {
    type: String,
    default: '请选择标签'
  }
})

// Emits
const emit = defineEmits(['update:selectedTags', 'update:selectedCategory', 'change'])

// 响应式数据
const categoryOptions = ref([])
const tagOptions = ref([])

// 计算属性
const localSelectedCategory = computed({
  get: () => props.selectedCategory,
  set: value => {
    emit('update:selectedCategory', value)
    emit('change', { category: value, tags: props.selectedTags })
  }
})

const localSelectedTags = computed({
  get: () => props.selectedTags,
  set: value => {
    emit('update:selectedTags', value)
    emit('change', { category: props.selectedCategory, tags: value })
  }
})

// 计算属性
const selectedTagsDisplay = computed(() => {
  return tagOptions.value.filter(tag => localSelectedTags.value.includes(tag.id || tag.tagId))
})

// 方法
const handleCategoryChange = value => {
  localSelectedCategory.value = value
}

const creatingTag = ref(false)

const getTagId = tag => tag.id ?? tag.tagId

const findTagByName = name =>
  tagOptions.value.find(
    tag => (tag.name || tag.tagName || '').trim().toLowerCase() === name.trim().toLowerCase()
  )

/** 输入框中回车创建的新标签是字符串；数字才是已有标签 ID。 */
const isExistingTagId = value => typeof value === 'number'

const handleTagChange = async value => {
  if (creatingTag.value) return

  const selected = Array.isArray(value) ? value : []
  const names = selected
    .filter(item => typeof item === 'string')
    .map(name => name.trim())
    .filter(Boolean)
  const tagIds = selected.filter(isExistingTagId).map(Number)

  if (names.length === 0) {
    localSelectedTags.value = [...new Set(tagIds)]
    return
  }

  creatingTag.value = true
  try {
    const nextIds = [...new Set(tagIds)]
    for (const name of [...new Set(names)]) {
      let tag = findTagByName(name)
      if (!tag) {
        try {
          const response = await addTag({
            name,
            color: getTagColor(name),
            description: `自动创建的标签：${name}`
          })

          if (response.code === 200) {
            await getTagList()
            tag = findTagByName(name)
            ElMessage.success(`已创建标签「${name}」`)
          } else if (!String(response.msg || '').includes('已存在')) {
            ElMessage.error(response.msg || `创建标签「${name}」失败`)
          } else {
            // 并发创建或前端列表过期：重新拉取后按名称复用已有标签
            await getTagList()
            tag = findTagByName(name)
          }
        } catch (error) {
          console.error('创建标签失败:', error)
          ElMessage.error(`创建标签「${name}」失败`)
        }
      }

      if (tag) {
        const tagId = getTagId(tag)
        if (typeof tagId !== 'undefined') {
          nextIds.push(Number(tagId))
        }
      }
    }

    localSelectedTags.value = [...new Set(nextIds)]
  } finally {
    creatingTag.value = false
  }
}

const getTagColor = name => {
  const colors = ['#4f46e5', '#0f766e', '#9a3412', '#7c3aed', '#334155', '#b45309']
  let hash = 0
  for (const char of name) hash = (hash * 31 + char.charCodeAt(0)) >>> 0
  return colors[hash % colors.length]
}

const removeTag = tagId => {
  const currentTags = [...localSelectedTags.value]
  const index = currentTags.indexOf(tagId)
  if (index > -1) {
    currentTags.splice(index, 1)
    localSelectedTags.value = currentTags
  }
}

const getCategoryList = async () => {
  try {
    const response = await listCategory()
    categoryOptions.value = response.rows || []
  } catch (error) {
    console.error('获取分类列表失败:', error)
  }
}

const getTagList = async () => {
  try {
    const response = await listTag()
    tagOptions.value = response.rows || []
  } catch (error) {
    console.error('获取标签列表失败:', error)
  }
}

// 生命周期
onMounted(() => {
  if (props.showCategory) {
    getCategoryList()
  }
  if (props.showTags) {
    getTagList()
  }
})

// 暴露方法给父组件
defineExpose({
  refreshCategories: getCategoryList,
  refreshTags: getTagList,
  clearSelection: () => {
    localSelectedCategory.value = null
    localSelectedTags.value = []
  }
})
</script>

<style scoped>
.tag-category-selector {
  width: 100%;
}

.tag-selector-container {
  width: 100%;
}

.selected-tags {
  margin-top: 10px;
  padding: 10px;
  background-color: var(--el-fill-color-light);
  border-radius: 4px;
  border: 1px solid var(--el-border-color-lighter);
}

.selected-tags-label {
  font-size: 12px;
  color: var(--el-text-color-regular);
  margin-bottom: 8px;
  font-weight: 500;
}

.selected-tags-list {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

/* 深色模式：标签选择器浅色背景/边框/文字适配 */
html.dark .selected-tags {
  background-color: var(--el-bg-color-overlay, #292524);
  border-color: var(--el-border-color, #292524);
}

html.dark .selected-tags-label {
  color: var(--el-text-color-regular, #e7e5e4);
}
</style>
