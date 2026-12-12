import { describe, expect, it } from 'vitest'
import {
  ACTUATOR_DEFAULT_PATH,
  MONITOR_DEFAULT_PORTS,
  monitorUrlPort,
  normalizeMonitorUrl,
  resolveActuatorEndpointUrl,
  resolveMonitorUrl
} from './monitorUrl'

describe('Actuator 监控入口地址解析', () => {
  describe('normalizeMonitorUrl', () => {
    it('应该去掉首尾空白与结尾斜杠', () => {
      expect(normalizeMonitorUrl('  https://monitor.example.com:9090/  ')).toBe(
        'https://monitor.example.com:9090'
      )
    })

    it('站内相对路径应保持原样', () => {
      expect(normalizeMonitorUrl('/actuator/')).toBe('/actuator')
    })

    it('缺协议的地址应补成协议相对写法', () => {
      expect(normalizeMonitorUrl('monitor.example.com:9090')).toBe('//monitor.example.com:9090')
    })

    it('空值返回空串', () => {
      expect(normalizeMonitorUrl('')).toBe('')
      expect(normalizeMonitorUrl(null)).toBe('')
      expect(normalizeMonitorUrl(undefined)).toBe('')
    })
  })

  describe('resolveMonitorUrl', () => {
    it('后台配置优先于环境变量', () => {
      expect(
        resolveMonitorUrl('actuator', {
          configured: 'https://ops.example.com/actuator',
          envUrl: 'https://env.example.com/actuator'
        })
      ).toBe('https://ops.example.com/actuator')
    })

    it('未配置时使用构建期环境变量', () => {
      expect(
        resolveMonitorUrl('actuator', {
          configured: '   ',
          envUrl: 'https://env.example.com/actuator'
        })
      ).toBe('https://env.example.com/actuator')
    })

    it('默认使用同源相对路径（跟随当前域名与反代）', () => {
      expect(resolveMonitorUrl('actuator')).toBe(ACTUATOR_DEFAULT_PATH)
      expect(resolveMonitorUrl('actuator', { configured: '', envUrl: '' })).toBe(
        ACTUATOR_DEFAULT_PATH
      )
    })
  })

  describe('monitorUrlPort', () => {
    it('应返回地址中的显式端口', () => {
      expect(monitorUrlPort('https://ops.example.com:8443/actuator', 'actuator')).toBe(8443)
    })

    it('没有端口时返回默认端口 0', () => {
      expect(monitorUrlPort('https://ops.example.com/actuator', 'actuator')).toBe(
        MONITOR_DEFAULT_PORTS.actuator
      )
    })
  })

  describe('resolveActuatorEndpointUrl', () => {
    it('应该把容器内地址转换成当前域名的相对入口地址', () => {
      expect(
        resolveActuatorEndpointUrl(
          '/manage/actuator',
          'http://zhi-admin:8080/manage/actuator/health'
        )
      ).toBe(`${window.location.origin}/manage/actuator/health`)
    })

    it('配置了对外域名时应该接到该域名上（不再出现 localhost/容器名）', () => {
      expect(
        resolveActuatorEndpointUrl(
          'https://ops.example.com/actuator',
          'http://zhi-admin:8080/manage/actuator/metrics/jvm.memory.used'
        )
      ).toBe('https://ops.example.com/actuator/metrics/jvm.memory.used')
    })

    it('href 已是相对路径时也应该正确处理', () => {
      expect(resolveActuatorEndpointUrl('/manage/actuator', '/manage/actuator/info')).toBe(
        `${window.location.origin}/manage/actuator/info`
      )
    })

    it('href 不含入口前缀时应该原样保留其路径', () => {
      expect(resolveActuatorEndpointUrl('/manage/actuator', '/health')).toBe(
        `${window.location.origin}/manage/actuator/health`
      )
    })

    it('入口地址为空时使用默认同源路径', () => {
      expect(resolveActuatorEndpointUrl('', 'http://zhi-admin:8080/manage/actuator/health')).toBe(
        `${window.location.origin}${ACTUATOR_DEFAULT_PATH}/health`
      )
    })
  })
})
