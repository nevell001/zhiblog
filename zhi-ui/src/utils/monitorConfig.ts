import { getConfigByKey } from '@/api/admin/blog/setting'
import { logger } from './logger'
import { resolveMonitorUrl, type MonitorTarget } from './monitorUrl'

/**
 * Actuator 监控入口配置读取。
 *
 * 后台「博客设置 → 站点信息 → 监控入口」保存的是 `actuator_url`（留空表示同源默认路径）。
 * 这里统一读取并交给 `resolveMonitorUrl` 按「设置 → 构建期环境变量 → 同源默认值」解析。
 *
 * 读取失败（例如当前账号没有 blog:setting:query 权限）不会报错打断页面，
 * 只记一条日志并继续走环境变量/默认值。
 */

/** 构建期兜底地址（生产镜像里 SPA 读不到容器运行时变量，换域名请用后台设置或同源反代） */
const ENV_URLS: Record<MonitorTarget, string | undefined> = {
  actuator: import.meta.env?.VITE_ACTUATOR_URL
}

/** 配置缓存（毫秒），避免一个页面里重复请求 */
const CACHE_TTL = 30_000
let cache: { at: number; value: Record<string, string> } | null = null

async function readSetting(key: string): Promise<string> {
  try {
    const response: any = await getConfigByKey(key)
    const value = response?.data ?? response?.configValue ?? response?.msg
    return typeof value === 'string' ? value : ''
  } catch (error) {
    logger.warn(`读取博客设置 ${key} 失败，将改用环境变量或默认值:`, error)
    return ''
  }
}

async function readMonitorSettings(): Promise<Record<string, string>> {
  if (cache && Date.now() - cache.at < CACHE_TTL) {
    return cache.value
  }
  const actuatorUrl = await readSetting('actuator_url')
  cache = { at: Date.now(), value: { actuator_url: actuatorUrl } }
  return cache.value
}

/** 解析 Actuator 监控入口的最终地址 */
export async function loadMonitorUrl(target: MonitorTarget): Promise<string> {
  const settings = await readMonitorSettings()
  return resolveMonitorUrl(target, {
    configured: settings.actuator_url,
    envUrl: ENV_URLS[target]
  })
}

/** 清空缓存（后台保存设置后调用，或测试使用） */
export function clearMonitorUrlCache(): void {
  cache = null
}
