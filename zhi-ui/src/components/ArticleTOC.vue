<template>
  <div class="article-toc" :class="{ 'toc-fixed': isFixed, 'toc-hidden': isHidden }">
    <div class="toc-header">
      <h4 class="toc-title">
        <el-icon><List /></el-icon>
        目录
      </h4>
      <el-button
        class="toc-toggle"
        :icon="isExpanded ? ArrowUp : ArrowDown"
        circle
        size="small"
        @click="toggleExpand"
      />
    </div>

    <transition name="slide-fade">
      <div v-show="isExpanded" class="toc-content">
        <ul v-if="tocItems.length > 0" class="toc-list">
          <li
            v-for="(item, index) in tocItems"
            :key="index"
            class="toc-item"
            :class="{
              'toc-item-active': activeIndex === index,
              [`toc-level-${item.level}`]: true
            }"
            role="button"
            tabindex="0"
            :aria-current="activeIndex === index ? 'location' : undefined"
            @click="scrollToHeading(item.id)"
            @keydown.enter.prevent="scrollToHeading(item.id)"
            @keydown.space.prevent="scrollToHeading(item.id)"
          >
            <span class="toc-dot" :class="{ 'dot-active': activeIndex === index }"></span>
            <span class="toc-text">{{ item.text }}</span>
          </li>
        </ul>
        <div v-else class="toc-empty">
          <el-icon :size="32">
            <DocumentCopy />
          </el-icon>
          <p>暂无目录</p>
        </div>
      </div>
    </transition>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { List, ArrowUp, ArrowDown, DocumentCopy } from '@element-plus/icons-vue'

const props = defineProps({
  content: {
    type: String,
    default: ''
  }
})

const emit = defineEmits(['toc-ready'])

// 响应式数据
const tocItems = ref([])
const activeIndex = ref(-1)
const isFixed = ref(false)
const isExpanded = ref(true)
const isHidden = ref(false)
const headings = ref([])

// 切换展开/收起
const toggleExpand = () => {
  isExpanded.value = !isExpanded.value
}

// 提取文章标题
const extractHeadings = () => {
  if (!props.content) {
    tocItems.value = []
    return
  }

  // 创建临时DOM元素来解析HTML
  const tempDiv = document.createElement('div')
  tempDiv.innerHTML = props.content

  // 目录只收 H2/H3：H1 通常与文章标题重复，H4 以下过碎。
  const headingElements = tempDiv.querySelectorAll('h2, h3')
  const items = []
  const idSet = new Set()

  headingElements.forEach((heading, index) => {
    const level = parseInt(heading.tagName.charAt(1))
    const text = heading.textContent.trim()

    if (text) {
      // 优先使用正文渲染阶段已写入的 heading id，保证滚动目标一致。
      let id = heading.id || `heading-${index}`
      if (idSet.has(id)) {
        let counter = 1
        while (idSet.has(`${id}-${counter}`)) {
          counter++
        }
        id = `${id}-${counter}`
      }
      idSet.add(id)

      items.push({
        id,
        text,
        level
      })
    }
  })

  tocItems.value = items

  // 通知父组件目录已生成
  nextTick(() => {
    emit('toc-ready', items)
  })
}

// 滚动到指定标题
const scrollToHeading = id => {
  const element = document.getElementById(id)
  if (element) {
    const offset = 100 // 顶部偏移量
    const elementPosition = element.getBoundingClientRect().top
    const offsetPosition = elementPosition + window.pageYOffset - offset

    window.scrollTo({
      top: offsetPosition,
      behavior: 'smooth'
    })
  }
}

// 检查哪个标题在视口中
const checkActiveHeading = () => {
  if (headings.value.length === 0) return

  const scrollPosition = window.pageYOffset + 150
  let activeIdx = -1

  for (let i = 0; i < headings.value.length; i++) {
    const heading = headings.value[i]
    if (heading.offsetTop <= scrollPosition) {
      activeIdx = i
    } else {
      break
    }
  }

  activeIndex.value = activeIdx
}

// 检查是否固定目录
const checkFixedPosition = () => {
  const articleContent = document.querySelector('.content-body')
  if (!articleContent) return

  const articleRect = articleContent.getBoundingClientRect()
  const tocElement = document.querySelector('.article-toc')

  if (!tocElement) return

  const tocRect = tocElement.getBoundingClientRect()

  // 当文章内容顶部进入视口时，固定目录
  if (articleRect.top <= 100 && tocRect.top <= 100) {
    isFixed.value = true
  } else {
    isFixed.value = false
  }

  // 当滚动到底部时隐藏目录
  if (articleRect.bottom <= window.innerHeight) {
    isHidden.value = true
  } else {
    isHidden.value = false
  }
}

const handleScroll = () => {
  checkActiveHeading()
  checkFixedPosition()
}

// 获取实际的标题元素
const getHeadingElements = () => {
  const articleContent = document.querySelector('.content-body')
  if (!articleContent) {
    headings.value = []
    return
  }

  // 与 extractHeadings 保持同一集合：只有非空 H2/H3 才进入目录，
  // 否则 H1/H4 会把 activeIndex 顶偏、高亮对应到错误的目录项。
  headings.value = Array.from(articleContent.querySelectorAll('h2, h3')).filter(heading =>
    heading.textContent?.trim()
  )
}

// 设置 watch 监听器，Vue 3 会自动清理
watch(
  () => props.content,
  () => {
    extractHeadings()
    nextTick(() => {
      getHeadingElements()
    })
  },
  { immediate: true }
)

// 组件挂载
onMounted(() => {
  extractHeadings()

  nextTick(() => {
    getHeadingElements()
    checkFixedPosition()
  })

  window.addEventListener('scroll', handleScroll)
})

// 组件卸载
onUnmounted(() => {
  window.removeEventListener('scroll', handleScroll)
})
</script>

<style scoped>
.article-toc {
  position: absolute;
  right: -180px;
  top: 20px;
  width: 160px;
  background: #fff;
  border-radius: var(--mo-r-lg);
  box-shadow: 0 4px 18px rgba(28, 25, 23, 0.08);
  border: 1px solid #e7e5e4;
  z-index: 100;
  transition: all 0.3s ease;
}

.article-toc.toc-fixed {
  position: fixed;
  right: 20px;
  top: 100px;
}

.article-toc.toc-hidden {
  opacity: 0;
  pointer-events: none;
}

.toc-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--mo-sp-3) var(--mo-sp-4);
  border-bottom: 1px solid #e7e5e4;
  background: #fafaf9;
  border-radius: var(--mo-r-lg) var(--mo-r-lg) 0 0;
}

.toc-title {
  margin: 0;
  font-size: var(--mo-fs-md);
  font-weight: 600;
  color: #1c1917;
  display: flex;
  align-items: center;
  gap: var(--mo-sp-2);
}

.toc-toggle {
  background: #f5f5f4;
  border: none;
  color: #57534e;
  transition: all 0.3s ease;
}

.toc-toggle:hover {
  background: #f0fdfa;
  color: #0f766e;
  transform: scale(1.1);
}

.toc-content {
  padding: var(--mo-sp-3) var(--mo-sp-4);
  max-height: 400px;
  overflow-y: auto;
}

.toc-content::-webkit-scrollbar {
  width: 4px;
}

.toc-content::-webkit-scrollbar-track {
  background: #f5f5f4;
  border-radius: 2px;
}

.toc-content::-webkit-scrollbar-thumb {
  background: #d6d3d1;
  border-radius: 2px;
}

.toc-content::-webkit-scrollbar-thumb:hover {
  background: #a8a29e;
}

.toc-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.toc-item {
  display: flex;
  align-items: center;
  gap: var(--mo-sp-2);
  padding: var(--mo-sp-2) var(--mo-sp-2);
  margin-bottom: var(--mo-sp-1);
  cursor: pointer;
  border-radius: var(--mo-r-sm);
  transition: all 0.3s ease;
  font-size: var(--mo-fs-sm);
  color: #57534e;
  line-height: 1.4;
}

.toc-item:hover {
  background: #f0fdfa;
  color: #0f766e;
  transform: translateX(-2px);
}

.toc-item.toc-item-active {
  background: #f0fdfa;
  color: #115e59;
  font-weight: 600;
}

.toc-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #d6d3d1;
  flex-shrink: 0;
  transition: all 0.3s ease;
}

.toc-dot.dot-active {
  background: #0f766e;
  box-shadow: 0 0 0 3px #ccfbf1;
}

.toc-text {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.toc-level-1 {
  font-weight: 600;
  padding-left: var(--mo-sp-2);
}

.toc-level-2 {
  padding-left: var(--mo-sp-4);
}

.toc-level-3 {
  padding-left: var(--mo-sp-6);
}

.toc-level-4 {
  padding-left: var(--mo-sp-7);
}

.toc-level-5 {
  padding-left: var(--mo-sp-8);
}

.toc-level-6 {
  padding-left: var(--mo-sp-9);
}

.toc-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: var(--mo-sp-7) var(--mo-sp-5);
  /* #a8a29e 在白底只有 2.52:1；n500 亮色为 #78716c（4.80:1），
     深色下该令牌已被 theme-dark.css 重映射为浅灰，无需再写 html.dark 覆写 */
  color: var(--mo-n500);
  text-align: center;
}

.toc-empty p {
  margin: var(--mo-sp-2) 0 0 0;
  font-size: var(--mo-fs-sm);
}

.slide-fade-enter-active,
.slide-fade-leave-active {
  transition: all 0.3s ease;
  max-height: 400px;
  opacity: 1;
}

.slide-fade-enter-from,
.slide-fade-leave-to {
  max-height: 0;
  opacity: 0;
}

html.dark .article-toc {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.3);
}

html.dark .toc-header {
  background: var(--mo-n900);
  border-bottom-color: var(--mo-n700);
}

html.dark .toc-title {
  color: var(--mo-n100);
}

html.dark .toc-toggle {
  background: var(--mo-n700);
  color: var(--mo-n200);
}

html.dark .toc-toggle:hover {
  background: rgba(15, 118, 110, 0.18);
  color: var(--mo-p300);
}

html.dark .toc-item {
  color: var(--mo-n200);
}

html.dark .toc-item:hover,
html.dark .toc-item.toc-item-active {
  background: rgba(15, 118, 110, 0.18);
  color: var(--mo-p300);
}

/* 这两个色值在深色作用域里没有对应令牌（n400/n500 在 .mo-article-page 的重映射里
   是 #a8a29e，比原来的 #78716c 亮一档，目录圆点会变成文字级对比），保留字面值。 */
html.dark .toc-dot {
  background: #78716c;
}

html.dark .toc-dot.dot-active {
  background: var(--mo-p300);
  box-shadow: 0 0 0 3px rgba(165, 180, 252, 0.18);
}

html.dark .toc-empty {
  color: var(--mo-n400);
}

/* 响应式设计 */
@media (max-width: 1200px) {
  .article-toc {
    display: none;
  }
}
</style>
