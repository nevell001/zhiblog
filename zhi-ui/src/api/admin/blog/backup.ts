import request from '@/utils/request'
import type { DataResult } from '@/types'

export interface BackupFile {
  name: string
  size: number
  lastModified: number
}

export interface BackupTask {
  id: string
  status: 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED'
  progress: number
  message: string
  fileName?: string
  createTime?: string
  finishTime?: string
}

export function listBackups(): Promise<DataResult<BackupFile[]>> {
  return request({
    url: '/system/backup/list',
    method: 'get'
  })
}

export function createBackup(): Promise<DataResult<BackupTask>> {
  return request({
    url: '/system/backup/create',
    method: 'post'
  })
}

export function getBackupTask(taskId: string): Promise<DataResult<BackupTask>> {
  return request({
    url: '/system/backup/tasks/' + encodeURIComponent(taskId),
    method: 'get'
  })
}

export function downloadBackup(fileName: string): Promise<Blob> {
  return request({
    url: '/system/backup/download/' + encodeURIComponent(fileName),
    method: 'get',
    responseType: 'blob',
    timeout: 10 * 60 * 1000
  })
}

export function deleteBackup(fileName: string): Promise<any> {
  return request({
    url: '/system/backup/' + encodeURIComponent(fileName),
    method: 'delete'
  })
}

export function restoreBackup(fileName: string, confirm: string): Promise<DataResult<BackupTask>> {
  return request({
    url: '/system/backup/restore',
    method: 'post',
    data: { fileName, confirm },
    timeout: 10 * 60 * 1000
  })
}
