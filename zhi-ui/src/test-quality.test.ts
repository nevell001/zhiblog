import { describe, expect, it } from 'vitest'
import { readFileSync, readdirSync } from 'node:fs'
import { join } from 'node:path'

/**
 * 测试质量守卫（源码级契约：断言的是「整棵测试树里有没有某类测试」，
 * 这件事只能扫描文件，无法靠挂载单个组件覆盖）。
 *
 * 背景：历史上出现过两波劣质测试——readFileSync + toContain 的源码快照测试，
 * 以及 it.skip / expect(true) 占位。它们能一直绿，却抓不到真实回归。
 * 这里把「禁用占位」变成可执行约束；源码快照测试另有一份显式白名单，
 * 新加的必须先在 AGENTS.md 的例外清单里登记理由。
 */

const ROOT = join(__dirname, '..')

/** 允许保留源码级断言的跨产物契约测试（理由见 AGENTS.md「Tests must assert behaviour」一节）。 */
const SOURCE_LEVEL_ALLOWLIST = new Set([
  'src/assets/icons/svg-icons.test.ts',
  'src/assets/styles/themes/mo-blog.test.ts',
  'src/components/ArticleCard.test.ts',
  'src/components/SvgIcon/index.test.ts',
  'src/index-html-loading.test.ts',
  'src/layout/components/Settings/index.test.ts',
  'src/layout/components/TagsView/index.test.ts',
  'src/main.test.ts',
  'src/permission.test.ts',
  'src/utils/logger-usage.test.ts',
  'src/utils/request.test.ts',
  'src/views/UnifiedLogin.test.ts',
  'src/views/admin/add-button-theme.test.ts',
  'src/views/admin/admin-structural-guards.test.ts',
  'src/views/admin/blog/page/index.test.ts',
  'src/views/admin/blog/setting/settings-seeds.test.ts',
  'src/views/admin/system/dict/dict/data.test.ts',
  'src/views/admin/system/role/role/authUser.test.ts',
  'src/views/admin/system/user/user/authRole.test.ts',
  'src/views/admin/system/user/user/profile/index.test.ts',
  'src/views/admin/system/user/user/profile/userAvatar.test.ts',
  'src/views/blog/About/index.test.ts',
  'src/views/blog/dark-mode-tokens.test.ts',
  'src/components/BlogLayout.test.ts',
  'src/design-source-contract.test.ts',
  'src/views/admin/blog/article/sample-articles-seeds.test.ts',
  'src/views/blog/design-layout.test.ts'
])

const SELF = 'src/test-quality.test.ts'

const listTests = (dir: string): string[] => {
  const out: string[] = []
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const full = join(dir, entry.name)
    if (entry.isDirectory()) {
      if (entry.name !== 'node_modules') out.push(...listTests(full))
    } else if (/\.(test|spec)\.ts$/.test(entry.name)) {
      out.push(full)
    }
  }
  return out
}

const relFromSrc = (abs: string) => 'src/' + abs.slice(__dirname.length + 1)
const read = (abs: string) => readFileSync(abs, 'utf8')

describe('测试质量守卫', () => {
  it('不得出现 it.skip / describe.skip / test.skip 占位', () => {
    // 用字符串拼接写出禁用正则，避免守卫把自己也算成违规
    const banned = new RegExp('\\b(it|describe|test)\\.' + 'skip\\(')
    const offenders = listTests(__dirname)
      .filter(file => banned.test(read(file)))
      .map(relFromSrc)
      .filter(rel => rel !== SELF)

    expect(offenders).toEqual([])
  })

  it('不得用 expect(true).toBe(true) 这类自证断言', () => {
    const banned = new RegExp('expect\\(' + 'true\\)\\.toBe\\(true\\)')
    const offenders = listTests(__dirname)
      .filter(file => banned.test(read(file)))
      .map(relFromSrc)
      .filter(rel => rel !== SELF)

    expect(offenders).toEqual([])
  })

  it('源码快照测试必须在显式白名单内，新增的需先在 AGENTS.md 登记理由', () => {
    const offenders = listTests(__dirname)
      .filter(file => read(file).includes('readFileSync('))
      .map(relFromSrc)
      .filter(rel => rel !== SELF && !SOURCE_LEVEL_ALLOWLIST.has(rel))

    expect(offenders).toEqual([])
  })
})
