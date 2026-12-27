import { getConfigKey } from '@/api/system/config'
import { getBlogSettingsAnonymous } from '@/api/blog/setting'
import { useSettingsStore } from '@/stores/settings'
import { handleThemeStyle } from '@/utils/theme'
import { getToken } from '@/utils/auth'
import type { Config } from '@/api/system/config'

/**
 * 初始化博客个性化设置
 */
export async function initBlogSettings(): Promise<void> {
  try {
    // 主题色是 blog_setting 的公开设置（匿名也可见），不再读 sys_config 的 theme_color。
    // 放在 getToken 之前：匿名访客也要能拿到主题色。
    const publicSettings = await getBlogSettingsAnonymous().catch(() => null)
    const themeColor = String(
      (publicSettings?.data as Record<string, unknown> | undefined)?.theme_color ?? ''
    )
    if (themeColor) {
      useSettingsStore().changeSetting({ key: 'theme', value: themeColor })
      handleThemeStyle(themeColor)
    }

    // 检查是否有token，只有有token时才发起API请求
    if (!getToken()) {
      // 未登录状态：主题色已按公开设置应用，其余个性化项用默认配置
      return
    }

    // 后台管理壳的 Logo 读 sys_config 的 blog_avatar（与 blog_setting 镜像一致）。
    // 旧的 sidebar_style / custom_css 两键在 sys_config 不存在、也没了后台入口，已删。
    const logoUrl = await getConfigKey('blog_avatar', { silent: true }).catch((): Config => ({
      configKey: '',
      configValue: '',
      configName: ''
    }))

    if (logoUrl.configValue && logoUrl.configValue !== '') {
      applyLogo(logoUrl.configValue)
    }
  } catch {
    // 静默处理错误，避免影响页面功能
  }
}

/**
 * 应用Logo
 * @param logoUrl Logo URL
 */
function applyLogo(logoUrl: string): void {
  const logoElements = document.querySelectorAll('.sidebar-logo-container img, .navbar-brand img')
  logoElements.forEach((element: Element) => {
    const imgElement = element as HTMLImageElement
    imgElement.src = logoUrl
    imgElement.style.height = '32px' // 设置合适的高度
    imgElement.style.width = 'auto' // 自动宽度
  })
}
