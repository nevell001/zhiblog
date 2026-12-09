<template>
  <div class="mo-page-shell" :class="`mo-page-shell--${width}`">
    <div class="mo-page-shell__inner">
      <slot></slot>
    </div>
  </div>
</template>

<script setup lang="ts">
withDefaults(defineProps<{ width?: 'narrow' | 'standard' | 'wide' }>(), {
  width: 'narrow'
})
</script>

<style scoped>
.mo-page-shell {
  min-height: 100vh;
  padding: var(--mo-page-pad-top) var(--mo-page-pad-x) var(--mo-page-pad-bottom);
  font-family: var(--mo-font-sans);
}

/* 零特异性：让各页面自己的 html.dark .mo-xxx-page 背景/文字覆盖稳定生效 */
:where(.mo-page-shell) {
  background: var(--mo-n50);
  color: var(--mo-n800);
}

.mo-page-shell__inner {
  width: min(var(--mo-page-width-narrow), 100%);
  margin: 0 auto;
}

.mo-page-shell--standard .mo-page-shell__inner {
  width: min(var(--mo-page-width-standard), 100%);
}

.mo-page-shell--wide .mo-page-shell__inner {
  width: min(var(--mo-page-width-wide), 100%);
}

@media (max-width: 768px) {
  .mo-page-shell {
    padding: var(--mo-sp-10) var(--mo-sp-4) var(--mo-sp-9);
  }
}
</style>
