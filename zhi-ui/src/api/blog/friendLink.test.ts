import { describe, it, expect, vi, beforeEach } from 'vitest'
import { getFrontFriendLinkList } from './friendLink'
import type { FriendLink } from '@/types'
import request from '@/utils/request'

// Mock request module
vi.mock('@/utils/request')
const mockRequest = vi.mocked(request)

describe('Friend Link API 测试', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  describe('getFrontFriendLinkList', () => {
    it('应该导出 getFrontFriendLinkList 函数', () => {
      expect(getFrontFriendLinkList).toBeDefined()
      expect(typeof getFrontFriendLinkList).toBe('function')
    })

    it('应该调用 GET /system/friendLink/front/list', async () => {
      const friendLinks: FriendLink[] = [
        {
          id: 1,
          name: '友链1',
          url: 'https://link1.com',
          logo: '',
          orderNum: 0,
          createTime: '',
          updateTime: ''
        }
      ]
      mockRequest.mockResolvedValue(friendLinks)

      const result = await getFrontFriendLinkList()

      expect(mockRequest).toHaveBeenCalledWith({
        url: '/system/friendLink/front/list',
        method: 'get',
        headers: { isToken: false }
      })
      expect(result).toEqual(friendLinks)
    })
  })
})
