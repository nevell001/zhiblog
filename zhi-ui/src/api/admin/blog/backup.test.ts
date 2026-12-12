import { describe, it, expect, beforeEach, vi } from 'vitest'
import request from '@/utils/request'
import * as backupApi from './backup'

vi.mock('@/utils/request', () => ({
  default: vi.fn(() => Promise.resolve({ data: {} }))
}))

describe('Backup API 测试', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('查询备份列表', () => {
    backupApi.listBackups()
    expect(request).toHaveBeenCalledWith({
      url: '/system/backup/list',
      method: 'get'
    })
  })

  it('创建备份', () => {
    backupApi.createBackup()
    expect(request).toHaveBeenCalledWith({
      url: '/system/backup/create',
      method: 'post'
    })
  })

  it('查询备份任务进度', () => {
    backupApi.getBackupTask('task-1')
    expect(request).toHaveBeenCalledWith({
      url: '/system/backup/tasks/task-1',
      method: 'get'
    })
  })

  it('下载备份使用 GET blob', () => {
    backupApi.downloadBackup('a b.zip')
    expect(request).toHaveBeenCalledWith({
      url: '/system/backup/download/a%20b.zip',
      method: 'get',
      responseType: 'blob',
      timeout: 600000
    })
  })

  it('删除备份时编码文件名', () => {
    backupApi.deleteBackup('a b.zip')
    expect(request).toHaveBeenCalledWith({
      url: '/system/backup/a%20b.zip',
      method: 'delete'
    })
  })

  it('恢复备份时传递确认词', () => {
    backupApi.restoreBackup('a.zip', 'RESTORE')
    expect(request).toHaveBeenCalledWith({
      url: '/system/backup/restore',
      method: 'post',
      data: { fileName: 'a.zip', confirm: 'RESTORE' },
      timeout: 600000
    })
  })
})
