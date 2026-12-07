/**
 * 编辑器脏状态需要跟踪的字段。
 *
 * 草稿自动保存覆盖这些字段，未保存提醒/flush 也依赖同一份清单；
 * 只监听 title/content 等少数字段会让 Markdown、封面、标签的修改被漏掉。
 */
export const EDITOR_DIRTY_FIELDS = [
  'title',
  'summary',
  'content',
  'contentMd',
  'coverUrl',
  'categoryId',
  'format',
  'status',
  'publishTime',
  'isTop',
  'isRecommend',
  'tagIds'
] as const

/** 生成可比较的表单快照（数组顺序固定，tagIds 等数组变更也能被感知） */
export function editorDirtySnapshot(form: Record<string, any> | null | undefined): string {
  if (!form) return ''
  return JSON.stringify(EDITOR_DIRTY_FIELDS.map(key => form[key]))
}
