import request from '@/utils/request'
import type { Article } from '@/types'
import type {
  ArticleParams,
  QueryResult,
  DataResult,
  ArticleDetailResponse,
  ArticleArchive,
  ArticleCalendarRow
} from '@/types/api'

/**
 * 获取文章列表（前台用，包含分类和标签信息，支持分页）
 */
export function getArticleList(query?: ArticleParams): Promise<QueryResult<Article>> {
  return request({
    url: '/blog/api/article/list',
    method: 'get',
    params: query,
    headers: { isToken: false }
  })
}

/**
 * 获取分类文章（父栏目可聚合全部子栏目）
 */
export function getArticlesByCategory(
  categoryId: number,
  query?: ArticleParams & { includeChildren?: boolean }
): Promise<QueryResult<Article>> {
  return request({
    url: '/blog/api/article/category/' + categoryId,
    method: 'get',
    params: query,
    headers: { isToken: false }
  })
}

/**
 * 获取热门文章（支持分页）
 */
export function getHotArticles(query?: ArticleParams): Promise<QueryResult<Article>> {
  return request({
    url: '/blog/api/article/hot',
    method: 'get',
    params: { ...query, pageSize: query?.pageSize || 5 },
    headers: { isToken: false }
  })
}

/**
 * 获取文章详情（前台用，包含完整内容和上下篇文章信息）
 */
export function getArticleDetail(id: number): Promise<DataResult<ArticleDetailResponse>> {
  return request({
    url: '/blog/api/article/' + id,
    method: 'get',
    headers: { isToken: false }
  })
}

/**
 * 获取文章归档
 */
export function getArticleArchive(): Promise<DataResult<ArticleArchive[]>> {
  return request({
    url: '/blog/api/article-archive',
    method: 'get',
    headers: { isToken: false }
  })
}

/**
 * 获取指定年份的文章日历（按天聚合）
 */
export function getArticleCalendar(year: number): Promise<DataResult<ArticleCalendarRow[]>> {
  return request({
    url: '/blog/api/article/archive-calendar',
    method: 'get',
    params: { year },
    headers: { isToken: false }
  })
}

/**
 * 根据归档月份/日期获取文章列表
 */
export function getArticlesByArchive(
  year: number,
  month: number,
  query?: ArticleParams & { day?: number }
): Promise<QueryResult<Article>> {
  return request({
    url: `/blog/api/article/archive-month/${year}/${month}`,
    method: 'get',
    params: query,
    headers: { isToken: false }
  })
}

/**
 * 搜索文章（支持分页）
 */
export function searchArticles(
  keyword: string,
  query?: ArticleParams
): Promise<QueryResult<Article>> {
  return request({
    url: '/blog/api/article/search',
    method: 'get',
    params: { ...query, keyword: keyword },
    headers: { isToken: false }
  })
}

/**
 * 获取相关文章
 */
export function getRelatedArticles(id: number): Promise<DataResult<Article[]>> {
  return request({
    url: '/blog/api/article/related/' + id,
    method: 'get',
    headers: { isToken: false }
  })
}
