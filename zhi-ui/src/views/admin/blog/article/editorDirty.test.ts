import { describe, expect, it } from 'vitest'
import { EDITOR_DIRTY_FIELDS, editorDirtySnapshot } from './editorDirty'

describe('editorDirtySnapshot', () => {
  it('把 Markdown、封面、标签与状态字段纳入脏检查', () => {
    const form = {
      title: '标题',
      summary: '',
      content: '<p>html</p>',
      contentMd: '# markdown',
      coverUrl: '/cover.png',
      categoryId: 1,
      format: 'html',
      status: 0,
      publishTime: '',
      isTop: 0,
      isRecommend: 0,
      tagIds: [1, 2]
    }

    for (const field of ['contentMd', 'coverUrl', 'tagIds', 'format', 'status', 'publishTime']) {
      expect(EDITOR_DIRTY_FIELDS).toContain(field)
    }

    const base = editorDirtySnapshot(form)
    expect(editorDirtySnapshot({ ...form, contentMd: '# changed' })).not.toBe(base)
    expect(editorDirtySnapshot({ ...form, coverUrl: '/other.png' })).not.toBe(base)
    expect(editorDirtySnapshot({ ...form, tagIds: [1, 3] })).not.toBe(base)
    expect(editorDirtySnapshot({ ...form, status: 1 })).not.toBe(base)
  })

  it('空表单返回空串，避免初始化时误判', () => {
    expect(editorDirtySnapshot(null)).toBe('')
    expect(editorDirtySnapshot(undefined)).toBe('')
  })
})
