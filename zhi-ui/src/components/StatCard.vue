<template>
  <div class="stat-card" :class="`stat-card--${align}`">
    <div v-if="$slots.icon" class="stat-card__icon">
      <slot name="icon"></slot>
    </div>
    <div class="stat-card__body">
      <div class="stat-card__label">{{ label }}</div>
      <div class="stat-card__value">{{ value }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
withDefaults(defineProps<{ label: string; value: string | number; align?: 'center' | 'left' }>(), {
  align: 'center'
})
</script>

<style lang="scss" scoped>
.stat-card {
  display: flex;
  align-items: flex-start;
  gap: var(--mo-sp-2);
  height: 100%;
  min-height: 84px;
  padding: var(--mo-sp-4) var(--mo-sp-5);
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  box-shadow: none;
}

.stat-card__icon {
  flex: none;
  margin-top: 2px;
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-base);
  line-height: 1;
}

.stat-card__body {
  flex: 1;
  min-width: 0;
}

.stat-card__label {
  margin-bottom: var(--mo-sp-1);
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-small);
  line-height: 1.4;
}

.stat-card__value {
  color: var(--el-text-color-primary);
  font-family: var(--mo-font-reading);
  font-size: var(--admin-font-size-2xl);
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  line-height: 1.15;
}
</style>
