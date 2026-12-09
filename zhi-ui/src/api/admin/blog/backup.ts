import request from '@/utils/request'
import type { DataResult } from '@/types'

export interface BackupFile {
  name: string
  size: number
  lastModified: number
}

export function listBackups(): Promise<DataResult<BackupFile[]>> {
  return request({
    url: '/system/backup/list',
    method: 'get'
  })
}

export function createBackup(): Promise<DataResult<BackupFile>> {
  return request({
    url: '/system/backup/create',
    method: 'post'
  })
}

export function deleteBackup(fileName: string): Promise<any> {
  return request({
    url: '/system/backup/' + encodeURIComponent(fileName),
    method: 'delete'
  })
}

export function restoreBackup(fileName: string, confirm: string): Promise<any> {
  return request({
    url: '/system/backup/restore',
    method: 'post',
    data: { fileName, confirm }
  })
}
