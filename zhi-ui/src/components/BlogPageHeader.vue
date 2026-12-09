<template>
  <header class="mo-page-header">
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
      </div>
      <div v-if="$slots.actions" class="mo-page-header__actions">
        <slot name="actions"></slot>
      </div>
    </div>
  </header>
</template>

<script setup lang="ts">
defineProps<{ title: string; description?: string }>()
</script>

<style scoped>
.mo-page-header {
  padding: var(--mo-sp-10) 0;
  background: var(--mo-n50);
  color: var(--mo-n900);
  border-bottom: 1px solid var(--mo-n200);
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

.mo-page-header__main {
  flex: 1;
  min-width: 0;
  text-align: left;
}

.mo-page-header__icon {
  margin-bottom: var(--mo-sp-5);
  font-size: var(--mo-fs-7xl);
  line-height: 1;
  opacity: 0.9;
}

.mo-page-header__title {
  margin: 0 0 var(--mo-sp-5);
  color: var(--mo-n900);
  font-size: var(--mo-fs-6xl);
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
  background: var(--mo-n900);
  border-bottom-color: var(--mo-n800);
}

html.dark .mo-page-header__title {
  color: var(--mo-n100);
}

html.dark .mo-page-header__description {
  color: var(--mo-n400);
}

@media (max-width: 768px) {
  .mo-page-header__inner {
    flex-direction: column;
    align-items: flex-start;
    gap: var(--mo-sp-5);
  }

  .mo-page-header__title {
    font-size: var(--mo-fs-4xl);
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
  .mo-page-header__title {
    font-size: var(--mo-fs-3xl);
  }

  .mo-page-header__description {
    font-size: var(--mo-fs-md);
  }
}
</style>
