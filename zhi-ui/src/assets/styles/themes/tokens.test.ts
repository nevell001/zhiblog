import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const stylesheet = readFileSync(resolve(__dirname, 'tokens.scss'), 'utf8')

describe('共享设计令牌样式表', () => {
  it('应该在 root 上提供 --mo-* 设计 token', () => {
    expect(stylesheet).toContain(':root {')
    expect(stylesheet).toContain('--mo-p50: #f0fdfa')
    expect(stylesheet).toContain('--mo-n900: #1c1917')
  })

  it('应该保留默认深色模式的 Element Plus 变量', () => {
    expect(stylesheet).toContain('html.dark {')
    expect(stylesheet).toContain('--el-bg-color: #141414')
    expect(stylesheet).toContain('--el-text-color-primary: #e5e8eb')
  })

  it('应该把公共页面的 Element 主色桥接到 theme_color 派生的 --mo-p600', () => {
    expect(stylesheet).toContain('.blog-layout,')
    expect(stylesheet).toContain('--el-color-primary: var(--mo-p600)')
  })

  it('不再包含已移除的 Mo-Blog 应用主题覆盖', () => {
    expect(stylesheet).not.toContain('theme-mo-blog')
  })
})
