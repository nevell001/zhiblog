<template>
  <div class="backup-panel">
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      title="备份包含数据库与上传文件"
      description="恢复会覆盖当前数据库和 uploadPath 中的同名文件，请确认已停止写入并做好额外备份。"
    />

    <div class="backup-toolbar">
      <el-button
        v-hasPermi="['blog:setting:edit']"
        type="primary"
        icon="Plus"
        :loading="creating"
        @click="handleCreate"
      >
        创建备份
      </el-button>
      <el-button icon="Refresh" :loading="loading" @click="loadBackups">刷新</el-button>
      <span class="backup-hint">备份文件保存在服务器 backup 目录</span>
    </div>

    <div v-loading="loading" class="backup-list">
      <el-empty v-if="!loading && files.length === 0" description="还没有备份文件" />
      <div v-for="file in files" :key="file.name" class="backup-item">
        <div class="backup-item-main">
          <div class="backup-name" :title="file.name">{{ file.name }}</div>
          <div class="backup-meta">
            {{ formatSize(file.size) }} · {{ formatTime(file.lastModified) }}
          </div>
        </div>
        <div class="backup-item-actions">
          <el-button link type="primary" size="small" @click="handleDownload(file)">下载</el-button>
          <el-button link type="warning" size="small" @click="handleRestore(file)">恢复</el-button>
          <el-button link type="danger" size="small" @click="handleDelete(file)">删除</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from '@/plugins/element-plus-service'
import {
  listBackups,
  createBackup,
  deleteBackup,
  restoreBackup,
  type BackupFile
} from '@/api/admin/blog/backup'

const { proxy } = getCurrentInstance() as any
const loading = ref(false)
const creating = ref(false)
const files = ref<BackupFile[]>([])

async function loadBackups() {
  loading.value = true
  try {
    const response = await listBackups()
    files.value = response.data || []
  } catch (error: any) {
    ElMessage.error('读取备份列表失败: ' + (error.message || '未知错误'))
  } finally {
    loading.value = false
  }
}

async function handleCreate() {
  creating.value = true
  try {
    await createBackup()
    ElMessage.success('备份创建完成')
    await loadBackups()
  } catch (error: any) {
    ElMessage.error('创建备份失败: ' + (error.message || '未知错误'))
  } finally {
    creating.value = false
  }
}

function handleDownload(row: BackupFile) {
  proxy.download('/system/backup/download/' + encodeURIComponent(row.name), {}, row.name)
}

async function handleRestore(row: BackupFile) {
  try {
    const { value } = await ElMessageBox.prompt(
      `恢复「${row.name}」会覆盖当前数据库和上传文件。请输入 RESTORE 确认：`,
      '恢复全站备份',
      {
        type: 'warning',
        confirmButtonText: '恢复',
        cancelButtonText: '取消',
        inputPlaceholder: 'RESTORE',
        inputValidator: (input: string) => input === 'RESTORE' || '请输入 RESTORE'
      }
    )
    await restoreBackup(row.name, value)
    ElMessage.success('恢复完成，建议重启后端服务，然后刷新页面或重新登录')
  } catch (error: any) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error('恢复备份失败: ' + (error.message || '未知错误'))
    }
  }
}

async function handleDelete(row: BackupFile) {
  try {
    await ElMessageBox.confirm(`确认删除备份「${row.name}」？`, '删除备份', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
    await deleteBackup(row.name)
    ElMessage.success('备份已删除')
    await loadBackups()
  } catch (error: any) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error('删除备份失败: ' + (error.message || '未知错误'))
    }
  }
}

function formatSize(size: number) {
  if (!size) return '0 B'
  if (size < 1024) return size + ' B'
  if (size < 1024 * 1024) return (size / 1024).toFixed(1) + ' KB'
  if (size < 1024 * 1024 * 1024) return (size / 1024 / 1024).toFixed(1) + ' MB'
  return (size / 1024 / 1024 / 1024).toFixed(2) + ' GB'
}

function formatTime(timestamp: number) {
  if (!timestamp) return '-'
  return new Date(timestamp).toLocaleString('zh-CN', { hour12: false })
}

onMounted(loadBackups)
</script>

<style scoped>
.backup-panel {
  display: flex;
  flex-direction: column;
  gap: var(--mo-sp-4);
}
.backup-toolbar {
  display: flex;
  align-items: center;
  gap: var(--mo-sp-3);
  flex-wrap: wrap;
}
.backup-hint {
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-small);
}
.backup-list {
  min-height: 120px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: var(--el-border-radius-base);
}
.backup-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--mo-sp-4);
  padding: var(--mo-sp-3) var(--mo-sp-4);
}
.backup-item + .backup-item {
  border-top: 1px solid var(--el-border-color-lighter);
}
.backup-item-main {
  min-width: 0;
}
.backup-name {
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.backup-meta {
  margin-top: var(--mo-sp-1);
  color: var(--el-text-color-secondary);
  font-size: var(--el-font-size-small);
}
.backup-item-actions {
  display: flex;
  flex-shrink: 0;
  gap: var(--mo-sp-2);
}
</style>
