import request from '@/utils/request'
import type { FriendLink } from '@/types'

/**
 * 查询前台友链列表（用于前台展示）
 */
export function getFrontFriendLinkList(): Promise<FriendLink[] & { data?: FriendLink[] }> {
  return request({
    url: '/system/friendLink/front/list',
    method: 'get',
    headers: { isToken: false }
  })
}
