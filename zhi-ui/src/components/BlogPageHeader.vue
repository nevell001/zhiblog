<template>
  <header
    class="mo-page-header"
    :class="[`mo-page-header--${variant}`, `mo-page-header--width-${width}`]"
  >
    <div class="mo-page-header__inner">
      <div class="mo-page-header__main">
        <div v-if="$slots.icon" class="mo-page-header__icon">
          <slot name="icon"></slot>
        </div>
        <h1 class="mo-page-header__title">{{ title }}</h1>
        <p v-if="description" class="mo-page-header__description">{{ description }}</p>
        <div v-if="$slots.meta" class="mo-page-header__meta">
          <slot name="meta"></slot>
        </div>
        <slot></slot>
      </div>
      <div v-if="$slots.actions" class="mo-page-header__actions">
        <slot name="actions"></slot>
      </div>
    </div>
  </header>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    title: string
    description?: string
    variant?: 'band' | 'inline' | 'panel'
    width?: 'narrow' | 'standard' | 'wide'
  }>(),
  {
    variant: 'band',
    width: 'wide'
  }
)
</script>

<style scoped>
.mo-page-header {
  color: var(--mo-n900);
}

.mo-page-header__inner {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--mo-sp-8);
  max-width: var(--mo-page-width-wide);
  margin: 0 auto;
  padding: 0 var(--mo-sp-5);
}

.mo-page-header--width-narrow .mo-page-header__inner {
  max-width: var(--mo-page-width-narrow);
}

.mo-page-header--width-standard .mo-page-header__inner {
  max-width: var(--mo-page-width-standard);
}

/* band：全宽列表页头，分类/标签/归档使用 */
.mo-page-header--band {
  padding: var(--mo-sp-10) 0;
  background: var(--mo-n50);
  border-bottom: 1px solid var(--mo-n200);
}

/* inline：Shell 内部标题，工具页/总览页使用 */
.mo-page-header--inline {
  padding: var(--mo-sp-8) 0 var(--mo-sp-6);
}

.mo-page-header--inline .mo-page-header__inner {
  max-width: none;
  padding: 0;
}

/* panel：静态内容页的面板头，关于/作者/自定义页使用 */
.mo-page-header--panel {
  margin-bottom: var(--mo-sp-6);
  padding: var(--mo-sp-7);
  background: var(--mo-n0);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
}

.mo-page-header--panel .mo-page-header__inner {
  max-width: none;
  padding: 0;
}

.mo-page-header__main {
  flex: 1;
  min-width: 0;
  text-align: left;
}

.mo-page-header__icon {
  margin-bottom: var(--mo-sp-4);
  color: var(--mo-p600);
  font-size: var(--mo-fs-5xl);
  line-height: 1;
}

.mo-page-header__title {
  margin: 0 0 var(--mo-sp-5);
  color: var(--mo-n900);
  font-size: var(--mo-page-title-size);
  font-weight: 700;
  line-height: 1.15;
}

.mo-page-header__description {
  max-width: 600px;
  margin: 0 0 var(--mo-sp-5);
  color: var(--mo-n600);
  font-size: var(--mo-fs-xl);
  line-height: 1.6;
}

.mo-page-header__meta {
  display: flex;
  gap: var(--mo-sp-5);
}

.mo-page-header__actions {
  flex-shrink: 0;
}

html.dark .mo-page-header {
  background: transparent;
  border-bottom-color: transparent;
}

html.dark .mo-page-header--band {
  background: var(--mo-n900);
  border-bottom-color: var(--mo-n800);
}

html.dark .mo-page-header--panel {
  background: var(--mo-n800);
  border-color: var(--mo-n700);
}

html.dark .mo-page-header__title {
  color: var(--mo-n100);
}

html.dark .mo-page-header__description {
  color: var(--mo-n400);
}

html.dark .mo-page-header__icon {
  color: var(--mo-p300);
}

@media (max-width: 768px) {
  .mo-page-header__inner {
    flex-direction: column;
    align-items: flex-start;
    gap: var(--mo-sp-5);
  }

  .mo-page-header__description {
    font-size: var(--mo-fs-lg);
  }

  .mo-page-header__meta {
    flex-direction: column;
    align-items: flex-start;
    gap: var(--mo-sp-3);
  }
}

@media (max-width: 480px) {
  .mo-page-header__description {
    font-size: var(--mo-fs-md);
  }
}
</style>
