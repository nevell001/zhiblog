import request from '@/utils/request'
import type { DataResult } from '@/types'

/** 同一时刻多个组件（bootstrap / BlogLayout / 首页）都要这份设置：合并成一次请求。 */
let inFlightSettings: Promise<DataResult<Record<string, unknown>>> | null = null

function loadBlogSettingsShared(): Promise<DataResult<Record<string, unknown>>> {
  if (!inFlightSettings) {
    inFlightSettings = request({
      url: '/common/blog/setting',
      method: 'get',
      headers: { isToken: false },
      params: { _t: Date.now() }
    }).finally(() => {
      inFlightSettings = null
    })
  }
  return inFlightSettings
}

/**
 * 获取博客设置（前台用）
 */
export function getBlogSettings(): Promise<DataResult<Record<string, unknown>>> {
  return loadBlogSettingsShared()
}

/**
 * 匿名访问博客设置
 */
export function getBlogSettingsAnonymous(): Promise<DataResult<Record<string, unknown>>> {
  return loadBlogSettingsShared()
}

/**
 * 清除博客设置缓存
 */
export function clearBlogCache(): Promise<{ code: number; msg: string }> {
  return request({
    url: '/common/blog/setting/clear-blog-cache',
    method: 'get'
  })
}
