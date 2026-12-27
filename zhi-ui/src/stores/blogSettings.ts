import { defineStore } from 'pinia'
import { isSwitchOn } from '@/utils/featureSwitch'
import { handleThemeStyle, normalizeHexColor } from '@/utils/theme'
import { processAvatarUrl } from '@/api/blog/avatar'

interface BlogSettingsState {
  /** 主题色（blog_setting.theme_color）：公开设置接口带出，驱动 --mo-p* 色阶 */
  theme_color: string
  blog_name: string
  blog_desc: string
  blog_author: string
  blog_email: string
  blog_avatar: string | null
  blog_copyright: string
  blog_beian: string
  comment_enabled: boolean
  comment_review: boolean
  view_count_enabled: boolean
  share_enabled: boolean
  search_enabled: boolean
  sidebar_enabled: boolean
  page_size: number
  footer_enabled: boolean
  copyright_enabled: boolean
  beian_enabled: boolean
  user_agreement_content: string
  privacy_policy_content: string
  author_title: string
  author_bio: string
  github_url: string
  weibo_url: string
  wechat_qr: string
  author_location: string
  personal_website: string
  skills?: string[]
}

interface BlogSettingsStoreState {
  blogSettings: BlogSettingsState
  lastUpdate: number
  /** 头像 lastUpdate：仅 avatar 变化时更新，避免每次设置刷新都重新下载头像 */
  avatarStamp: number
}

export const useBlogSettingsStore = defineStore('blogSettings', {
  state: (): BlogSettingsStoreState => ({
    blogSettings: {
      // 基本设置
      theme_color: '',
      blog_name: '我的博客',
      blog_desc: '欢迎来到我的博客',
      blog_author: 'nevell',
      blog_email: '',
      blog_avatar: null,
      blog_copyright: '',
      blog_beian: '',

      // 功能设置
      comment_enabled: true,
      comment_review: true,
      view_count_enabled: true,
      share_enabled: true,
      search_enabled: true,
      sidebar_enabled: true,
      page_size: 5,
      footer_enabled: true,
      copyright_enabled: true,
      beian_enabled: false,

      // 其他设置
      user_agreement_content: '',
      privacy_policy_content: '',

      // 博主信息
      author_title: '全栈开发工程师',
      author_bio: '',
      github_url: '',
      weibo_url: '',
      wechat_qr: '',
      author_location: '',
      personal_website: ''
    },
    lastUpdate: 0,
    avatarStamp: 0
  }),

  getters: {
    getBlogAvatar: (state: BlogSettingsStoreState) => {
      const avatar = state.blogSettings.blog_avatar

      if (!avatar || !avatar.trim()) {
        return "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='80' height='80' viewBox='0 0 80 80'%3E%3Crect width='80' height='80' fill='%23409EFF' rx='40'/%3E%3Ccircle cx='40' cy='30' r='14' fill='white'/%3E%3Cellipse cx='40' cy='58' rx='20' ry='16' fill='white'/%3E%3C/svg%3E"
      }

      try {
        const timestamp = state.avatarStamp || state.lastUpdate || Date.now()
        let finalUrl = processAvatarUrl(avatar)

        const separator = finalUrl.includes('?') ? '&' : '?'
        finalUrl = `${finalUrl}${separator}t=${timestamp}`

        return finalUrl
      } catch (error) {
        console.error('处理头像URL失败:', error)
        return "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='80' height='80' viewBox='0 0 80 80'%3E%3Crect width='80' height='80' fill='%23409EFF' rx='40'/%3E%3Ccircle cx='40' cy='30' r='14' fill='white'/%3E%3Cellipse cx='40' cy='58' rx='20' ry='16' fill='white'/%3E%3C/svg%3E"
      }
    },

    getBlogAuthor: (state: BlogSettingsStoreState) => state.blogSettings.blog_author || 'nevell',
    getBlogName: (state: BlogSettingsStoreState) => state.blogSettings.blog_name || '我的博客',

    // 功能开关辅助方法（全站唯一判定口径）：
    // 只有 false / 'false' / '0' / 0 视为关闭，未设置或 true / 'true' / '1' / 1 视为开启
    isFeatureEnabled: (state: BlogSettingsStoreState) => (feature: string) => {
      // 口径统一在 utils/featureSwitch.ts（与后端 BlogSwitchUtils.isOn 一致）
      return isSwitchOn(state.blogSettings[feature])
    }
  },

  actions: {
    updateBlogSettings(newSettings: Partial<BlogSettingsState>): void {
      const avatarChanged =
        newSettings.blog_avatar !== undefined &&
        newSettings.blog_avatar !== this.blogSettings.blog_avatar
      this.blogSettings = { ...this.blogSettings, ...newSettings }
      this.lastUpdate = Date.now()
      if (avatarChanged) this.avatarStamp = Date.now()
      this.applyThemeColor(newSettings.theme_color)
    },

    setBlogSettings(settings: BlogSettingsState): void {
      const avatarChanged = settings.blog_avatar !== this.blogSettings.blog_avatar
      this.blogSettings = settings
      this.lastUpdate = Date.now()
      if (avatarChanged) this.avatarStamp = Date.now()
      this.applyThemeColor(settings.theme_color)
    },

    applyThemeColor(value: unknown): void {
      const color = normalizeHexColor(value)
      if (color) handleThemeStyle(color)
    },

    async refreshFromAdmin(): Promise<boolean> {
      try {
        const { listSetting } = await import('@/api/admin/blog/setting')
        const response = await listSetting({ pageSize: 100 })

        if (response && response.code === 200) {
          const settings = response.rows || []
          const newSettings: Record<string, any> = {}

          settings.forEach((setting: any) => {
            const key = setting.settingKey || setting.configKey
            const value = setting.settingValue || setting.configValue
            if (key) {
              newSettings[key] = value
            }
          })

          this.updateBlogSettings(newSettings as Partial<BlogSettingsState>)
          return true
        }
      } catch (error) {
        console.error('从后台刷新博客设置失败:', error)
      }
      return false
    }
  }
})
