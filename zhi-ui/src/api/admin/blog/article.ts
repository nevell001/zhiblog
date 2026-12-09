import request from '@/utils/request'
import type { Article, ArticleParams, DataResult, QueryResult } from '@/types'

/**
 * 查询文章列表
 */
export function listArticle(query?: ArticleParams): Promise<QueryResult<Article>> {
  return request({
    url: '/system/article/list',
    method: 'get',
    params: query
  })
}

/**
 * 获取当前用户的文章列表（用于个人中心）
 */
export function getMyArticles(query?: ArticleParams): Promise<QueryResult<Article>> {
  return request({
    url: '/system/article/my',
    method: 'get',
    params: query
  })
}

/**
 * 查询文章详细
 */
export function getArticle(id: number): Promise<DataResult<Article>> {
  return request({
    url: '/system/article/' + id,
    method: 'get'
  })
}

/**
 * 新增文章
 */
export function addArticle(data: Partial<Article> | Record<string, any>): Promise<any> {
  return request({
    url: '/system/article',
    method: 'post',
    data: data
  })
}

/**
 * 修改文章
 */
export function updateArticle(data: Partial<Article> | Record<string, any>): Promise<any> {
  return request({
    url: '/system/article',
    method: 'put',
    data: data
  })
}

/**
 * 删除文章
 */
export function delArticle(ids: number | number[]): Promise<any> {
  return request({
    url: '/system/article/' + ids,
    method: 'delete'
  })
}

/**
 * 查询回收站文章列表
 */
export function listRecycleArticle(query?: ArticleParams): Promise<QueryResult<Article>> {
  return request({
    url: '/system/article/recycle/list',
    method: 'get',
    params: query
  })
}

/**
 * 从回收站恢复文章
 */
export function restoreArticle(ids: number | number[]): Promise<any> {
  return request({
    url: '/system/article/recycle/restore/' + ids,
    method: 'put'
  })
}

/**
 * 彻底删除回收站文章（不可恢复）
 */
export function purgeArticle(ids: number | number[]): Promise<any> {
  return request({
    url: '/system/article/recycle/' + ids,
    method: 'delete'
  })
}

export interface ArticleRevision {
  id: number
  articleId: number
  versionNo: number
  title: string
  summary?: string
  coverUrl?: string
  categoryId?: number
  format?: string
  status?: number
  changeType: string
  createBy?: string
  createTime?: string
}

export interface ArticleRevisionDetail extends ArticleRevision {
  content?: string
  contentMd?: string
}

/**
 * 查询文章版本列表
 */
export function listArticleRevisions(articleId: number): Promise<DataResult<ArticleRevision[]>> {
  return request({
    url: `/system/article/${articleId}/revisions`,
    method: 'get'
  })
}

/**
 * 查询文章版本详情
 */
export function getArticleRevision(revisionId: number): Promise<DataResult<ArticleRevisionDetail>> {
  return request({
    url: '/system/article/revision/' + revisionId,
    method: 'get'
  })
}

/**
 * 恢复文章历史版本
 */
export function restoreArticleRevision(revisionId: number): Promise<any> {
  return request({
    url: '/system/article/revision/' + revisionId + '/restore',
    method: 'put'
  })
}

/**
 * 批量更新文章置顶状态
 */
export function updateArticleTopStatus(
  ids: number[] | { ids: number[]; isTop: number },
  isTop = 1
): Promise<any> {
  const data = Array.isArray(ids) ? { ids, isTop } : ids
  return request({
    url: '/system/article/top',
    method: 'put',
    data
  })
}

/**
 * 批量更新文章推荐状态
 */
export function updateArticleRecommendStatus(
  ids: number[] | { ids: number[]; isRecommend: number },
  isRecommend = 1
): Promise<any> {
  const data = Array.isArray(ids) ? { ids, isRecommend } : ids
  return request({
    url: '/system/article/recommend',
    method: 'put',
    data
  })
}
