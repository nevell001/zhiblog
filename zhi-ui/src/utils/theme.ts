export type AppTheme = 'default' | 'mo-blog'

export const APP_THEME_STORAGE_KEY = 'app-theme'

const APP_THEMES: AppTheme[] = ['default', 'mo-blog']
const MO_BLOG_CLASS = 'theme-mo-blog'

export function normalizeAppTheme(value: unknown): AppTheme {
  return APP_THEMES.includes(value as AppTheme) ? (value as AppTheme) : 'default'
}

export function getStoredAppTheme(storage: Storage | undefined = localStorage): AppTheme {
  try {
    return normalizeAppTheme(storage?.getItem(APP_THEME_STORAGE_KEY))
  } catch {
    return 'default'
  }
}

export function applyAppTheme(
  theme: AppTheme,
  root: HTMLElement = document.documentElement,
  storage: Storage | undefined = localStorage
): void {
  const nextTheme = normalizeAppTheme(theme)
  root.classList.remove(MO_BLOG_CLASS)

  if (nextTheme === 'mo-blog') {
    root.classList.add(MO_BLOG_CLASS)
  }

  try {
    storage?.setItem(APP_THEME_STORAGE_KEY, nextTheme)
  } catch {
    // Storage can be unavailable in private mode or tests; class application still matters.
  }
}

/** Mo-Blog 默认主色：与 mo-blog.scss 里的 --mo-p600 一致（手调过的 Teal 色阶） */
export const MO_BLOG_DEFAULT_PRIMARY = '#0f766e'

/** 由 theme_color 派生的 Mo-Blog 色阶变量（浅色 10 阶 + 深色 3 个覆写） */
const MO_BLOG_PALETTE_VARS = [
  '--mo-p50',
  '--mo-p100',
  '--mo-p200',
  '--mo-p300',
  '--mo-p400',
  '--mo-p500',
  '--mo-p600',
  '--mo-p700',
  '--mo-p800',
  '--mo-p900',
  '--mo-p50-dark',
  '--mo-p100-dark',
  '--mo-p300-dark',
  '--mo-p500-dark'
]

/** 规范化 #rgb / #rrggbb 为小写 #rrggbb；非法值返回 null */
export function normalizeHexColor(value: unknown): string | null {
  if (typeof value !== 'string') return null
  let color = value.trim().toLowerCase()
  if (!color.startsWith('#')) color = `#${color}`
  if (/^#[0-9a-f]{3}$/.test(color)) {
    color = color.replace(/^#(.)(.)(.)$/, '#$1$1$2$2$3$3')
  }
  return /^#[0-9a-f]{6}$/.test(color) ? color : null
}

/**
 * 由主题色生成 Mo-Blog 的 10 阶色板。
 *
 * 约定：选中的颜色就是 --mo-p600（主色），浅阶混白、深阶混黑；
 * 深色模式的 3 个重映射变量另出。默认竹青返回 null——
 * 它用 mo-blog.scss 里手调过的 Teal 色阶，不应被混色公式覆盖。
 */
export function buildMoBlogPalette(theme: string): Record<string, string> | null {
  const normalized = normalizeHexColor(theme)
  if (!normalized || normalized === MO_BLOG_DEFAULT_PRIMARY) return null
  // 过浅的颜色统一压暗到白底 ≥4.5:1；暗色原样返回
  const color = ensureReadablePrimary(normalized)
  const [r, g, b] = hexToRgb(color)
  return {
    '--mo-p50': getLightColor(color, 0.92),
    '--mo-p100': getLightColor(color, 0.82),
    '--mo-p200': getLightColor(color, 0.68),
    '--mo-p300': getLightColor(color, 0.5),
    '--mo-p400': getLightColor(color, 0.32),
    '--mo-p500': getLightColor(color, 0.16),
    '--mo-p600': color,
    '--mo-p700': getDarkColor(color, 0.15),
    '--mo-p800': getDarkColor(color, 0.3),
    '--mo-p900': getDarkColor(color, 0.55),
    // 深色模式：文字强调色要亮、背景色要淡（与手调 Teal 的 5eead4 / 0d9488 / rgba(13,148,136,.12) 同角色）
    '--mo-p50-dark': `rgba(${r}, ${g}, ${b}, 0.15)`,
    '--mo-p100-dark': `rgba(${r}, ${g}, ${b}, 0.2)`,
    '--mo-p300-dark': getLightColor(color, 0.65),
    '--mo-p500-dark': getLightColor(color, 0.3)
  }
}

/** 把 theme_color 写入/清除 documentElement 上的 --mo-p* 内联变量 */
export function applyMoBlogPalette(theme: string): void {
  const style = document.documentElement.style
  const palette = buildMoBlogPalette(theme)
  if (!palette) {
    for (const name of MO_BLOG_PALETTE_VARS) {
      style.removeProperty(name)
    }
    return
  }
  for (const [name, value] of Object.entries(palette)) {
    style.setProperty(name, value)
  }
}

// 处理主题样式
export function handleThemeStyle(theme: string): void {
  // 添加主题参数有效性检查，避免undefined导致的错误
  if (!theme || typeof theme !== 'string' || !normalizeHexColor(theme)) {
    theme = '#409EFF' // 使用Element UI默认主色调作为备用
  }
  // 过浅的主色自动压暗到白底文字 ≥4.5:1，再派生整条色阶与 Element 变体
  theme = ensureReadablePrimary(theme)
  applyMoBlogPalette(theme)
  document.documentElement.style.setProperty('--el-color-primary', theme)
  for (let i = 1; i <= 9; i++) {
    document.documentElement.style.setProperty(
      `--el-color-primary-light-${i}`,
      `${getLightColor(theme, i / 10)}`
    )
  }
  for (let i = 1; i <= 9; i++) {
    document.documentElement.style.setProperty(
      `--el-color-primary-dark-${i}`,
      `${getDarkColor(theme, i / 10)}`
    )
  }
  // 主色填充控件（主按钮/分页激活态等）的前景色，按对比度自动在白与深墨之间二选一
  document.documentElement.style.setProperty('--mo-on-primary', readableOnPrimary(theme))
}

/** 主色填充控件可用的前景色候选 */
const ON_PRIMARY_WHITE = '#ffffff'
const ON_PRIMARY_INK = '#06272e'

// 相对亮度（WCAG）
function relativeLuminance(rgb: number[]): number {
  const [r, g, b] = rgb.map(value => {
    const channel = value / 255
    return channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4)
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

// 对比度（WCAG）
function contrastRatio(foreground: number[], background: number[]): number {
  const [lighter, darker] = [relativeLuminance(foreground), relativeLuminance(background)].sort(
    (a, b) => b - a
  )
  return (lighter + 0.05) / (darker + 0.05)
}

/**
 * 主色上的可读前景色。
 *
 * 默认主题的主色偏亮（Element Plus 默认 #409eff、Tech Blue 深色 #00d4ff），
 * 白字对比度只有 2.78:1 / 1.77:1；Mo-Blog 主题的竹青（#0f766e / #0d9488）
 * 则相反，白字更清楚。这里取两者中对比度更高的一个，避免任何一侧被改坏。
 */
export function readableOnPrimary(theme: string): string {
  const background = hexToRgb(theme)
  const white = contrastRatio(hexToRgb(ON_PRIMARY_WHITE), background)
  const ink = contrastRatio(hexToRgb(ON_PRIMARY_INK), background)
  return white >= ink ? ON_PRIMARY_WHITE : ON_PRIMARY_INK
}

/** 主色作为白底文字的最低对比度（WCAG AA 正文） */
const MIN_PRIMARY_TEXT_CONTRAST = 4.5

/**
 * 把过浅的主色按比例压暗，直到它作为白底文字达到 4.5:1；已达标则原样返回。
 * 只调明度（混黑），保留色相，避免用户选了 #409eff 这类亮色后链接文字看不清。
 */
export function ensureReadablePrimary(theme: string): string {
  const color = normalizeHexColor(theme)
  if (!color) return theme
  const white = [255, 255, 255]
  if (contrastRatio(hexToRgb(color), white) >= MIN_PRIMARY_TEXT_CONTRAST) return color
  for (let i = 1; i <= 90; i++) {
    const candidate = getDarkColor(color, i / 100)
    if (contrastRatio(hexToRgb(candidate), white) >= MIN_PRIMARY_TEXT_CONTRAST) return candidate
  }
  return getDarkColor(color, 0.9)
}

// hex颜色转rgb颜色
export function hexToRgb(str: string): number[] {
  str = str.replace('#', '')
  const hexs = str.match(/../g)
  if (!hexs) return [0, 0, 0]

  const rgb: number[] = []
  for (let i = 0; i < 3; i++) {
    const value = parseInt(hexs[i], 16)
    if (Number.isNaN(value)) {
      return [0, 0, 0]
    }
    rgb[i] = value
  }
  return rgb
}

// rgb颜色转Hex颜色
export function rgbToHex(r: number, g: number, b: number): string {
  const hexs = [r.toString(16), g.toString(16), b.toString(16)]
  for (let i = 0; i < 3; i++) {
    if (hexs[i].length === 1) {
      hexs[i] = `0${hexs[i]}`
    }
  }
  return `#${hexs.join('')}`
}

// 变浅颜色值
export function getLightColor(color: string, level: number): string {
  const rgb = hexToRgb(color)
  for (let i = 0; i < 3; i++) {
    rgb[i] = Math.floor((255 - rgb[i]) * level + rgb[i])
  }
  return rgbToHex(rgb[0], rgb[1], rgb[2])
}

// 变深颜色值
export function getDarkColor(color: string, level: number): string {
  const rgb = hexToRgb(color)
  for (let i = 0; i < 3; i++) {
    rgb[i] = Math.floor(rgb[i] * (1 - level))
  }
  return rgbToHex(rgb[0], rgb[1], rgb[2])
}
