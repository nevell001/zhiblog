import { describe, it, expect, beforeEach, vi } from 'vitest'
import {
  APP_THEME_STORAGE_KEY,
  applyAppTheme,
  applyMoBlogPalette,
  buildMoBlogPalette,
  ensureReadablePrimary,
  normalizeHexColor,
  getDarkColor,
  getLightColor,
  handleThemeStyle,
  hexToRgb,
  normalizeAppTheme,
  readableOnPrimary,
  rgbToHex
} from './theme'

// Mock document
const mockStyle: any = {
  setProperty: vi.fn(),
  removeProperty: vi.fn()
}

function createRootStub(): HTMLElement {
  const classes = new Set<string>()
  return {
    classList: {
      add: (className: string) => classes.add(className),
      remove: (className: string) => classes.delete(className),
      contains: (className: string) => classes.has(className)
    }
  } as HTMLElement
}

vi.stubGlobal('document', {
  documentElement: {
    style: mockStyle
  }
})

describe('theme 工具测试', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  describe('hexToRgb', () => {
    it('应该将 hex 颜色转换为 rgb 数组', () => {
      expect(hexToRgb('#ffffff')).toEqual([255, 255, 255])
      expect(hexToRgb('#000000')).toEqual([0, 0, 0])
      expect(hexToRgb('#409eff')).toEqual([64, 158, 255])
    })

    it('应该处理没有 # 前缀的颜色', () => {
      expect(hexToRgb('ffffff')).toEqual([255, 255, 255])
      expect(hexToRgb('409eff')).toEqual([64, 158, 255])
    })

    it('应该处理无效颜色并返回默认值', () => {
      // hexToRgb 函数对无效输入返回 [0, 0, 0]
      expect(hexToRgb('')).toEqual([0, 0, 0])
      expect(hexToRgb('invalid')).toEqual([0, 0, 0]) // 匹配3个字符，转换为有效的hex
      expect(hexToRgb('#')).toEqual([0, 0, 0])
    })
  })

  describe('rgbToHex', () => {
    it('应该将 rgb 颜色转换为 hex 颜色', () => {
      expect(rgbToHex(255, 255, 255)).toBe('#ffffff')
      expect(rgbToHex(0, 0, 0)).toBe('#000000')
      expect(rgbToHex(64, 158, 255)).toBe('#409eff')
    })

    it('应该正确处理单个数字的十六进制值', () => {
      expect(rgbToHex(1, 1, 1)).toBe('#010101')
      expect(rgbToHex(15, 15, 15)).toBe('#0f0f0f')
    })
  })

  describe('getLightColor', () => {
    it('应该生成变浅的颜色', () => {
      const lightColor = getLightColor('#409eff', 0.1)
      expect(lightColor).toMatch(/^#[0-9a-fA-F]{6}$/)
    })

    it('应该根据 level 生成不同深度的浅色', () => {
      const color1 = getLightColor('#409eff', 0.1)
      const color2 = getLightColor('#409eff', 0.5)
      expect(color1).not.toBe(color2)
    })
  })

  describe('getDarkColor', () => {
    it('应该生成变深的颜色', () => {
      const darkColor = getDarkColor('#409eff', 0.1)
      expect(darkColor).toMatch(/^#[0-9a-fA-F]{6}$/)
    })

    it('应该根据 level 生成不同深度的深色', () => {
      const color1 = getDarkColor('#409eff', 0.1)
      const color2 = getDarkColor('#409eff', 0.5)
      expect(color1).not.toBe(color2)
    })
  })

  describe('readableOnPrimary', () => {
    it('亮色主色（EP 默认蓝 / Tech Blue 亮青）应该选深墨色文字', () => {
      // 白字对比度只有 2.78:1 / 1.77:1，不达 AA
      expect(readableOnPrimary('#409eff')).toBe('#06272e')
      expect(readableOnPrimary('#00d4ff')).toBe('#06272e')
    })

    it('深色主色（Mo-Blog 竹青）应该选白色文字', () => {
      expect(readableOnPrimary('#0f766e')).toBe('#ffffff')
    })

    it('竹青 500 这类中间调取对比度更高的深墨文字', () => {
      expect(readableOnPrimary('#0d9488')).toBe('#06272e')
    })

    it('主题实际使用的主色，配对文字对比度都不低于 4.5:1', () => {
      const luminance = (rgb: number[]) => {
        const [r, g, b] = rgb
          .map(value => value / 255)
          .map(channel =>
            channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4)
          )
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
      }
      const contrast = (a: string, b: string) => {
        const [lighter, darker] = [luminance(hexToRgb(a)), luminance(hexToRgb(b))].sort(
          (x, y) => y - x
        )
        return (lighter + 0.05) / (darker + 0.05)
      }
      // EP 默认蓝、Tech Blue 亮青（默认主题深浅两态）、Mo-Blog 竹青（--mo-p600）
      for (const primary of ['#409eff', '#00d4ff', '#0f766e']) {
        expect(contrast(readableOnPrimary(primary), primary)).toBeGreaterThanOrEqual(4.5)
      }
      // 中间调主色（如竹青 500 / 粉色）在白与墨之间取更高对比度那个
      for (const primary of ['#0d9488', '#ec4899']) {
        const picked = readableOnPrimary(primary)
        const other = picked === '#ffffff' ? '#06272e' : '#ffffff'
        expect(contrast(picked, primary)).toBeGreaterThanOrEqual(contrast(other, primary))
      }
    })
  })

  describe('handleThemeStyle', () => {
    it('应该设置主色调', () => {
      handleThemeStyle('#409eff')
      // 过浅的 #409eff 先压暗到可读的 #3179c4（白底 4.50:1）
      expect(mockStyle.setProperty).toHaveBeenCalledWith('--el-color-primary', '#3179c4')
    })

    it('应该设置主色填充控件的前景色', () => {
      handleThemeStyle('#409eff')
      expect(mockStyle.setProperty).toHaveBeenCalledWith('--mo-on-primary', '#ffffff')

      handleThemeStyle('#0f766e')
      expect(mockStyle.setProperty).toHaveBeenCalledWith('--mo-on-primary', '#ffffff')
    })

    it('应该设置浅色变体', () => {
      handleThemeStyle('#409eff')
      expect(mockStyle.setProperty).toHaveBeenCalledWith(
        '--el-color-primary-light-1',
        expect.any(String)
      )
    })

    it('应该设置深色变体', () => {
      handleThemeStyle('#409eff')
      expect(mockStyle.setProperty).toHaveBeenCalledWith(
        '--el-color-primary-dark-1',
        expect.any(String)
      )
    })

    it('应该处理无效的主题并使用默认值', () => {
      handleThemeStyle('')
      expect(mockStyle.setProperty).toHaveBeenCalledWith('--el-color-primary', '#3179c4')
    })

    it('应该处理 undefined 主题并使用默认值', () => {
      handleThemeStyle(undefined as any)
      expect(mockStyle.setProperty).toHaveBeenCalledWith('--el-color-primary', '#3179c4')
    })

    it('应该生成所有9种浅色变体', () => {
      handleThemeStyle('#409eff')
      for (let i = 1; i <= 9; i++) {
        expect(mockStyle.setProperty).toHaveBeenCalledWith(
          `--el-color-primary-light-${i}`,
          expect.any(String)
        )
      }
    })

    it('应该生成所有9种深色变体', () => {
      handleThemeStyle('#409eff')
      for (let i = 1; i <= 9; i++) {
        expect(mockStyle.setProperty).toHaveBeenCalledWith(
          `--el-color-primary-dark-${i}`,
          expect.any(String)
        )
      }
    })
  })

  describe('app theme helpers', () => {
    it('应该把未知主题归一化为 default', () => {
      expect(normalizeAppTheme('mo-blog')).toBe('mo-blog')
      expect(normalizeAppTheme('default')).toBe('default')
      expect(normalizeAppTheme('unknown')).toBe('default')
      expect(normalizeAppTheme(undefined)).toBe('default')
    })

    it('应该在根节点挂载 mo-blog class 并持久化', () => {
      const root = createRootStub()
      const storage = window.localStorage
      storage.clear()

      applyAppTheme('mo-blog', root, storage)

      expect(root.classList.contains('theme-mo-blog')).toBe(true)
      expect(storage.getItem(APP_THEME_STORAGE_KEY)).toBe('mo-blog')
    })

    it('应该切回 default 并移除 mo-blog class', () => {
      const root = createRootStub()
      root.classList.add('theme-mo-blog')
      const storage = window.localStorage

      applyAppTheme('default', root, storage)

      expect(root.classList.contains('theme-mo-blog')).toBe(false)
      expect(storage.getItem(APP_THEME_STORAGE_KEY)).toBe('default')
    })
  })

  describe('ensureReadablePrimary 对比度兜底', () => {
    it('过浅主色压暗到白底 ≥4.5:1，达标色原样返回', () => {
      expect(ensureReadablePrimary('#409eff')).toBe('#3179c4')
      expect(ensureReadablePrimary('#1d4ed8')).toBe('#1d4ed8')
      expect(ensureReadablePrimary('#ffffff')).not.toBe('#ffffff')
    })
  })

  describe('theme_color 生成 --mo-p* 色阶', () => {
    it('规范化 hex：大小写、缺 #、3 位简写、非法值', () => {
      expect(normalizeHexColor('#0F766E')).toBe('#0f766e')
      expect(normalizeHexColor('0f766e')).toBe('#0f766e')
      expect(normalizeHexColor('#abc')).toBe('#aabbcc')
      expect(normalizeHexColor('not-a-color')).toBeNull()
      expect(normalizeHexColor('')).toBeNull()
    })

    it('选中的颜色就是 p600，浅阶混白、深阶混黑，并派生出 3 个深色变量', () => {
      const palette = buildMoBlogPalette('#1d4ed8')!
      expect(palette['--mo-p600']).toBe('#1d4ed8')
      expect(palette['--mo-p50']).toBe(getLightColor('#1d4ed8', 0.92))
      expect(palette['--mo-p500']).toBe(getLightColor('#1d4ed8', 0.16))
      expect(palette['--mo-p900']).toBe(getDarkColor('#1d4ed8', 0.55))
      expect(palette['--mo-p50-dark']).toBe('rgba(29, 78, 216, 0.15)')
      expect(palette['--mo-p300-dark']).toBe(getLightColor('#1d4ed8', 0.65))
    })

    it('默认竹青返回 null：保留 mo-blog.scss 里手调过的 Teal 色阶', () => {
      expect(buildMoBlogPalette('#0f766e')).toBeNull()
      expect(buildMoBlogPalette('#0F766E')).toBeNull()
    })

    it('applyMoBlogPalette 写入自定义色、默认色则清掉内联变量', () => {
      mockStyle.setProperty.mockClear()
      mockStyle.removeProperty.mockClear()
      applyMoBlogPalette('#1d4ed8')
      expect(mockStyle.setProperty).toHaveBeenCalledWith('--mo-p600', '#1d4ed8')
      expect(mockStyle.setProperty).toHaveBeenCalledWith('--mo-p50-dark', 'rgba(29, 78, 216, 0.15)')
      applyMoBlogPalette('#0f766e')
      expect(mockStyle.removeProperty).toHaveBeenCalledWith('--mo-p600')
      expect(mockStyle.removeProperty).toHaveBeenCalledWith('--mo-p50-dark')
    })

    it('handleThemeStyle 会同步 --mo-p600', () => {
      mockStyle.setProperty.mockClear()
      handleThemeStyle('#1d4ed8')
      expect(mockStyle.setProperty).toHaveBeenCalledWith('--mo-p600', '#1d4ed8')
    })
  })
})
