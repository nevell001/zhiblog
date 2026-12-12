<template>
  <component :is="tag" class="mo-content-card" :class="{ 'mo-content-card--clickable': clickable }">
    <slot></slot>
  </component>
</template>

<script setup lang="ts">
withDefaults(defineProps<{ tag?: string; clickable?: boolean }>(), {
  tag: 'div',
  clickable: false
})
</script>

<style scoped>
/* 公共内容卡片：列表、搜索结果、作者文章、分类总览共用一套表面语言。 */
.mo-content-card {
  background: var(--mo-n0);
  border: 1px solid var(--mo-n100);
  border-radius: var(--mo-r-md);
}

.mo-content-card--clickable {
  cursor: pointer;
  transition: border-color 0.2s ease;
}

.mo-content-card--clickable:hover {
  border-color: var(--mo-p300);
}

html.dark .mo-content-card {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
}

html.dark .mo-content-card--clickable:hover {
  border-color: var(--mo-p400);
}
</style>
