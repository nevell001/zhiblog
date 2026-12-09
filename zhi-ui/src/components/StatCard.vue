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
  height: 100%;
  padding: 20px;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.stat-card--center {
  flex-direction: column;
  justify-content: space-between;
  text-align: center;
}

.stat-card--left {
  flex-direction: row;
  align-items: center;
  gap: 20px;
  text-align: left;
}

.stat-card__icon {
  flex: none;
  font-size: 40px;
  line-height: 1;
  color: var(--el-color-primary);
}

.stat-card__body {
  flex: 1;
  min-width: 0;
}

.stat-card__label {
  margin-bottom: 10px;
  color: var(--el-text-color-secondary);
  font-size: 14px;
}

.stat-card--left .stat-card__label {
  margin-bottom: 5px;
}

.stat-card__value {
  color: var(--el-text-color-primary);
  font-size: 24px;
  font-weight: bold;
}
</style>
