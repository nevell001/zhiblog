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

    // 获取博客个性化设置（silent: 无权限时不弹通知，博客前台有自己的公开设置接口）
    const silentCfg = { silent: true }
    const [logoUrl, sidebarStyle, customCss] = await Promise.all([
      getConfigKey('blog_avatar', silentCfg).catch((): Config => ({
        configKey: '',
        configValue: '',
        configName: ''
      })),
      getConfigKey('sidebar_style', silentCfg).catch((): Config => ({
        configKey: '',
        configValue: '',
        configName: ''
      })),
      getConfigKey('custom_css', silentCfg).catch((): Config => ({
        configKey: '',
        configValue: '',
        configName: ''
      }))
    ])

    const settingsStore = useSettingsStore()

    // 应用Logo
    if (logoUrl.configValue && logoUrl.configValue !== '') {
      applyLogo(logoUrl.configValue)
    }

    // 应用侧边栏样式
    if (sidebarStyle.configValue && sidebarStyle.configValue !== '') {
      applySidebarStyle(sidebarStyle.configValue)
    }

    // 应用自定义CSS
    if (customCss.configValue && customCss.configValue !== '') {
      applyCustomCss(customCss.configValue)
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

/**
 * 应用侧边栏样式
 * @param style 侧边栏样式 (dark/light)
 */
function applySidebarStyle(style: string): void {
  const sidebarElement = document.querySelector('.sidebar-container')
  if (sidebarElement) {
    if (style === 'dark') {
      sidebarElement.classList.add('theme-dark')
      sidebarElement.classList.remove('theme-light')
    } else {
      sidebarElement.classList.add('theme-light')
      sidebarElement.classList.remove('theme-dark')
    }

    const settingsStore = useSettingsStore()
    settingsStore.changeSetting({ key: 'sideTheme', value: `theme-${style}` })
  }
}

/**
 * 应用自定义CSS
 * @param css 自定义CSS内容
 */
function applyCustomCss(css: string): void {
  let styleElement = document.getElementById('blog-custom-css')
  if (!styleElement) {
    styleElement = document.createElement('style')
    styleElement.id = 'blog-custom-css'
    document.head.appendChild(styleElement)
  }
  styleElement.textContent = css
}
