import { beforeEach, describe, expect, it, vi } from 'vitest'
import { clearMonitorUrlCache, loadMonitorUrl } from './monitorConfig'

const getConfigByKey = vi.fn()

vi.mock('@/api/admin/blog/setting', () => ({
  getConfigByKey: (key: string) => getConfigByKey(key)
}))

vi.mock('./logger', () => ({
  logger: { warn: vi.fn(), error: vi.fn(), info: vi.fn(), log: vi.fn() }
}))

const settingValues: Record<string, string> = {
  actuator_url: ''
}

describe('Actuator 监控入口配置读取', () => {
  beforeEach(() => {
    getConfigByKey.mockReset()
    clearMonitorUrlCache()
    getConfigByKey.mockImplementation((key: string) =>
      Promise.resolve({ code: 200, data: settingValues[key] ?? '' })
    )
  })

  it('默认使用同源 /manage/actuator', async () => {
    await expect(loadMonitorUrl('actuator')).resolves.toBe('/manage/actuator')
  })

  it('应该优先使用后台配置的地址（可指向其它域名）', async () => {
    settingValues.actuator_url = 'https://ops.example.com/actuator'
    await expect(loadMonitorUrl('actuator')).resolves.toBe('https://ops.example.com/actuator')
  })

  it('设置读取失败时不应抛错，回退同源默认值', async () => {
    getConfigByKey.mockRejectedValue(new Error('403 forbidden'))
    await expect(loadMonitorUrl('actuator')).resolves.toBe('/manage/actuator')
  })

  it('应缓存设置读取结果，避免同一页面重复请求', async () => {
    await loadMonitorUrl('actuator')
    const callsAfterFirst = getConfigByKey.mock.calls.length
    await loadMonitorUrl('actuator')
    expect(getConfigByKey.mock.calls.length).toBe(callsAfterFirst)
  })
})
