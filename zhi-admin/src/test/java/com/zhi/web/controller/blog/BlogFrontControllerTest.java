package com.zhi.web.controller.blog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhi.common.core.domain.entity.SysUser;
import com.zhi.common.core.domain.model.LoginUser;
import com.zhi.system.domain.BlogArticle;
import com.zhi.system.domain.BlogCategory;
import com.zhi.system.domain.BlogComment;
import com.zhi.system.domain.BlogTag;
import com.zhi.system.service.IBlogArticleService;
import com.zhi.system.service.IBlogCategoryService;
import com.zhi.system.service.IBlogCommentService;
import com.zhi.system.service.IBlogSettingService;
import com.zhi.system.service.IBlogTagService;
import com.zhi.system.service.IBlogVisitLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 博客前台接口单元测试
 * 覆盖 /blog/comment 的服务端校验与提交链路，以及 /blog/stats/overview 公开统计
 */
class BlogFrontControllerTest
{
    private IBlogArticleService blogArticleService;
    private IBlogCategoryService blogCategoryService;
    private IBlogCommentService blogCommentService;
    private IBlogSettingService blogSettingService;
    private IBlogTagService blogTagService;
    private IBlogVisitLogService blogVisitLogService;
    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp()
    {
        blogArticleService = mock(IBlogArticleService.class);
        blogCategoryService = mock(IBlogCategoryService.class);
        blogCommentService = mock(IBlogCommentService.class);
        blogSettingService = mock(IBlogSettingService.class);
        blogTagService = mock(IBlogTagService.class);
        blogVisitLogService = mock(IBlogVisitLogService.class);

        BlogFrontController controller = new BlogFrontController();
        ReflectionTestUtils.setField(controller, "blogArticleService", blogArticleService);
        ReflectionTestUtils.setField(controller, "blogCategoryService", blogCategoryService);
        ReflectionTestUtils.setField(controller, "blogCommentService", blogCommentService);
        ReflectionTestUtils.setField(controller, "blogSettingService", blogSettingService);
        ReflectionTestUtils.setField(controller, "blogTagService", blogTagService);
        ReflectionTestUtils.setField(controller, "blogVisitLogService", blogVisitLogService);

        BlogArticle published = new BlogArticle();
        published.setId(1L);
        published.setStatus(1L);
        published.setDelFlag(0L);
        when(blogArticleService.selectBlogArticleById(1L)).thenReturn(published);

        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        objectMapper = new ObjectMapper();
    }

    @Test
    void addCommentShouldBeRejectedWhenCommentDisabled() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey("comment_enabled")).thenReturn("false");

        perform(validComment())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("评论功能已关闭"));

        verify(blogCommentService, never()).insertBlogComment(any(BlogComment.class));
    }

    @Test
    void searchShouldBeRejectedWhenSearchDisabled() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey("search_enabled")).thenReturn("0");

        mockMvc.perform(get("/blog/article/search").param("keyword", "test"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("搜索功能已关闭"))
            .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void statsOverviewShouldExposePublicCountersOnly() throws Exception
    {
        when(blogArticleService.selectBlogArticleCount(any(BlogArticle.class))).thenReturn(12L);
        when(blogCommentService.selectBlogCommentCount(any(BlogComment.class))).thenReturn(34L);
        when(blogCategoryService.selectBlogCategoryCount(any(BlogCategory.class))).thenReturn(2L);
        when(blogTagService.selectBlogTagCount(any(BlogTag.class))).thenReturn(1L);
        when(blogArticleService.selectTotalViewCount()).thenReturn(567L);

        mockMvc.perform(get("/blog/stats/overview"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data.articleCount").value(12))
            .andExpect(jsonPath("$.data.categoryCount").value(2))
            .andExpect(jsonPath("$.data.tagCount").value(1))
            .andExpect(jsonPath("$.data.commentCount").value(34))
            .andExpect(jsonPath("$.data.totalViews").value(567))
            .andExpect(jsonPath("$.data.viewCount").value(567))
            // 公开接口不得泄露注册用户数等后台信息
            .andExpect(jsonPath("$.data.userCount").doesNotExist());

        ArgumentCaptor<BlogComment> commentCaptor = ArgumentCaptor.forClass(BlogComment.class);
        verify(blogCommentService).selectBlogCommentCount(commentCaptor.capture());
        assertEquals(Boolean.TRUE, commentCaptor.getValue().getParams().get("visibleArticleOnly"),
                "公开评论统计只应包含可见文章");
    }

    @Test
    void addCommentShouldRejectMissingArticleId() throws Exception
    {
        BlogComment comment = validComment();
        comment.setArticleId(null);

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500));

        verify(blogCommentService, never()).insertBlogComment(any(BlogComment.class));
    }

    @Test
    void addCommentShouldRejectEmptyContent() throws Exception
    {
        BlogComment comment = validComment();
        comment.setContent("   ");

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500));

        verify(blogCommentService, never()).insertBlogComment(any(BlogComment.class));
    }

    @Test
    void addCommentShouldRejectContentTooLong() throws Exception
    {
        BlogComment comment = validComment();
        comment.setContent("a".repeat(501));

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500));

        verify(blogCommentService, never()).insertBlogComment(any(BlogComment.class));
    }

    @Test
    void addCommentShouldRejectMissingNickname() throws Exception
    {
        BlogComment comment = validComment();
        comment.setNickname("  ");

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500));

        verify(blogCommentService, never()).insertBlogComment(any(BlogComment.class));
    }

    @Test
    void addCommentShouldIgnoreForgedUserIdAndCreateTime() throws Exception
    {
        BlogComment comment = validComment();
        comment.setUserId(999L);
        java.util.Date forged = new java.util.Date(4102444800000L); // 2100-01-01
        comment.setCreateTime(forged);
        when(blogCommentService.insertBlogComment(any(BlogComment.class))).thenReturn(1);

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<BlogComment> captor = ArgumentCaptor.forClass(BlogComment.class);
        verify(blogCommentService).insertBlogComment(captor.capture());
        assertNull(captor.getValue().getUserId(), "匿名评论不得保留请求体伪造的 userId");
        assertTrue(captor.getValue().getCreateTime().before(forged), "评论时间必须由服务端生成");
    }

    @Test
    void addCommentShouldRejectUnpublishedArticle() throws Exception
    {
        BlogArticle draft = new BlogArticle();
        draft.setId(1L);
        draft.setStatus(0L);
        draft.setDelFlag(0L);
        when(blogArticleService.selectBlogArticleById(1L)).thenReturn(draft);

        perform(validComment())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("文章不存在或未发布"));

        verify(blogCommentService, never()).insertBlogComment(any(BlogComment.class));
    }

    @Test
    void addCommentShouldSubmitWithReviewStatusByDefault() throws Exception
    {
        BlogComment comment = validComment();
        when(blogCommentService.insertBlogComment(any(BlogComment.class))).thenReturn(1);

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));

        verify(blogCommentService).insertBlogComment(any(BlogComment.class));
    }

    /**
     * 登录用户（含新注册的博客用户）提交评论时不带昵称：应按账号信息补全后放行。
     * 曾经补全写在校验之后，登录态评论一律被拒成"昵称不能为空"。
     */
    @Test
    void addCommentShouldFillNicknameFromAccountWhenLoggedIn() throws Exception
    {
        BlogComment comment = validComment();
        comment.setNickname(null);
        when(blogCommentService.insertBlogComment(any(BlogComment.class))).thenReturn(1);

        SysUser account = new SysUser();
        account.setNickName("新注册用户");
        LoginUser loginUser = new LoginUser(100L, null, account, null);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));
        try
        {
            perform(comment)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        }
        finally
        {
            SecurityContextHolder.clearContext();
        }

        ArgumentCaptor<BlogComment> captor = ArgumentCaptor.forClass(BlogComment.class);
        verify(blogCommentService).insertBlogComment(captor.capture());
        assertEquals("新注册用户", captor.getValue().getNickname());
        assertEquals(100L, captor.getValue().getUserId());
    }

    private ResultActions perform(BlogComment comment)
        throws Exception
    {
        return mockMvc.perform(post("/blog/comment")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(comment)));
    }

    private BlogComment validComment()
    {
        BlogComment comment = new BlogComment();
        comment.setArticleId(1L);
        comment.setNickname("测试用户");
        comment.setContent("这是一条测试评论");
        return comment;
    }

    @Test
    void articleCommentsShouldNotExposeEmail() throws Exception
    {
        BlogComment comment = new BlogComment();
        comment.setId(1L);
        comment.setArticleId(1L);
        comment.setNickname("访客");
        comment.setContent("你好");
        comment.setEmail("secret@example.com"); // 实体即便带 email，前台接口也不允许输出
        when(blogCommentService.selectFrontCommentList(any())).thenReturn(List.of(comment));
        when(blogCommentService.selectFrontRepliesByRootIds(1L, List.of(1L))).thenReturn(List.of());

        mockMvc.perform(get("/blog/comment/article/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rows[0].nickname").value("访客"))
            .andExpect(jsonPath("$.rows[0].content").value("你好"))
            .andExpect(jsonPath("$.rows[0].email").doesNotExist());

        // 顶级评论分页查询一次；回复只按当前页的顶级评论 ID 取，不再重新查整篇文章
        verify(blogCommentService).selectFrontCommentList(any());
        verify(blogCommentService).selectFrontRepliesByRootIds(1L, List.of(1L));
        verify(blogCommentService, never()).selectBlogCommentList(any());
    }

    @Test
    void articleCommentsShouldNestRepliesUnderTheirThreadRoot() throws Exception
    {
        BlogComment top = comment(10L, 1L, null, "楼主", "沙发");
        BlogComment reply = comment(11L, 1L, 10L, "访客", "回复");
        BlogComment nestedReply = comment(12L, 1L, 11L, "路人", "回复的回复"); // 回复的回复也归到同一楼
        BlogComment otherThreadReply = comment(13L, 1L, null, "误标", "不该出现"); // parentId 为空的"回复"不进列表
        when(blogCommentService.selectFrontCommentList(any())).thenReturn(List.of(top));
        when(blogCommentService.selectFrontRepliesByRootIds(1L, List.of(10L)))
            .thenReturn(List.of(reply, nestedReply, otherThreadReply));

        mockMvc.perform(get("/blog/comment/article/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rows.length()").value(1))
            .andExpect(jsonPath("$.rows[0].id").value(10))
            .andExpect(jsonPath("$.rows[0].replies.length()").value(2))
            .andExpect(jsonPath("$.rows[0].replies[0].id").value(11))
            .andExpect(jsonPath("$.rows[0].replies[1].id").value(12))
            // 分页总数 = 顶级评论数（只有一页一条）
            .andExpect(jsonPath("$.total").value(1));

        ArgumentCaptor<BlogComment> captor = ArgumentCaptor.forClass(BlogComment.class);
        verify(blogCommentService).selectFrontCommentList(captor.capture());
        BlogComment topQuery = captor.getValue();
        assertEquals(Boolean.TRUE, topQuery.getParams().get("topLevelOnly"));
        assertEquals("newest", topQuery.getParams().get("sort"));
        // 回复查询只带当前页楼层 ID，且只调用一次
        ArgumentCaptor<List<Long>> rootCaptor = ArgumentCaptor.forClass(List.class);
        verify(blogCommentService).selectFrontRepliesByRootIds(org.mockito.ArgumentMatchers.eq(1L), rootCaptor.capture());
        assertEquals(List.of(10L), rootCaptor.getValue());
    }

    @Test
    void articleCommentsShouldNormalizeUnknownSortToNewest() throws Exception
    {
        when(blogCommentService.selectFrontCommentList(any())).thenReturn(List.of());

        mockMvc.perform(get("/blog/comment/article/1").param("sort", "id desc; drop table blog_comment"))
            .andExpect(status().isOk());

        ArgumentCaptor<BlogComment> captor = ArgumentCaptor.forClass(BlogComment.class);
        verify(blogCommentService).selectFrontCommentList(captor.capture());
        assertEquals("newest", captor.getValue().getParams().get("sort"));
    }

    @Test
    void articleCommentsShouldPassOldestSortToQuery() throws Exception
    {
        when(blogCommentService.selectFrontCommentList(any())).thenReturn(List.of());

        mockMvc.perform(get("/blog/comment/article/1").param("sort", "oldest"))
            .andExpect(status().isOk());

        ArgumentCaptor<BlogComment> captor = ArgumentCaptor.forClass(BlogComment.class);
        verify(blogCommentService).selectFrontCommentList(captor.capture());
        assertEquals("oldest", captor.getValue().getParams().get("sort"));
    }

    @Test
    void addCommentShouldRejectReplyToUnknownParent() throws Exception
    {
        BlogComment comment = validComment();
        comment.setParentId(999L);
        when(blogCommentService.selectBlogCommentById(999L)).thenReturn(null);

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("回复的评论不存在或不属于当前文章"));

        verify(blogCommentService, never()).insertBlogComment(any(BlogComment.class));
    }

    @Test
    void addCommentShouldRejectReplyFromAnotherArticle() throws Exception
    {
        BlogComment comment = validComment();
        comment.setParentId(5L);
        when(blogCommentService.selectBlogCommentById(5L)).thenReturn(comment(5L, 2L, null, "别处", "另一篇的评论"));

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("回复的评论不存在或不属于当前文章"));

        verify(blogCommentService, never()).insertBlogComment(any(BlogComment.class));
    }

    @Test
    void addCommentShouldReturnFreshCommentCountAfterPublish() throws Exception
    {
        BlogComment comment = validComment();
        when(blogCommentService.insertBlogComment(any(BlogComment.class))).thenReturn(1);
        when(blogCommentService.selectBlogCommentCount(any(BlogComment.class))).thenReturn(8L);

        perform(comment)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data.commentCount").value(8));

        ArgumentCaptor<BlogComment> countCaptor = ArgumentCaptor.forClass(BlogComment.class);
        verify(blogCommentService).selectBlogCommentCount(countCaptor.capture());
        assertEquals(1L, countCaptor.getValue().getArticleId());
        assertEquals("1", countCaptor.getValue().getStatus());
    }

    @Test
    void articleCommentsShouldBeHiddenWhenArticleMissingOrUnpublished() throws Exception
    {
        when(blogArticleService.selectBlogArticleById(999L)).thenReturn(null);

        mockMvc.perform(get("/blog/comment/article/999"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.total").value(0))
            .andExpect(jsonPath("$.rows").isEmpty());

        verify(blogCommentService, never()).selectFrontCommentList(any(BlogComment.class));
    }

    @Test
    void deleteMyCommentShouldReturnFreshCommentCount() throws Exception
    {
        BlogComment existing = comment(5L, 1L, null, "博主", "待删除");
        existing.setUserId(100L);
        when(blogCommentService.selectBlogCommentById(5L)).thenReturn(existing);
        when(blogCommentService.deleteBlogCommentById(5L)).thenReturn(1);
        when(blogCommentService.selectBlogCommentCount(any(BlogComment.class))).thenReturn(7L);

        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(new LoginUser(100L, null, new SysUser(), null), null, List.of()));
        try
        {
            mockMvc.perform(delete("/blog/comment/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.commentCount").value(7));
        }
        finally
        {
            SecurityContextHolder.clearContext();
        }
    }

    private BlogComment comment(Long id, Long articleId, Long parentId, String nickname, String content)
    {
        BlogComment comment = new BlogComment();
        comment.setId(id);
        comment.setArticleId(articleId);
        comment.setParentId(parentId);
        comment.setNickname(nickname);
        comment.setContent(content);
        return comment;
    }

    @Test
    void articleDetailShouldNotCountViewsWhenArticleMissing() throws Exception
    {
        when(blogArticleService.selectBlogArticleById(999L)).thenReturn(null);

        mockMvc.perform(get("/blog/article/999"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("文章不存在"));

        verify(blogArticleService, never()).addViewCount(anyLong(), any());
        verify(blogVisitLogService, never()).recordVisit(anyString(), anyLong(), anyString(), any(), any());
    }

    @Test
    void addArticleViewShouldRejectMissingArticle() throws Exception
    {
        when(blogArticleService.selectBlogArticleById(999L)).thenReturn(null);

        mockMvc.perform(post("/blog/article/view/999"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.msg").value("文章不存在或未发布"));

        verify(blogArticleService, never()).addViewCount(anyLong(), any());
    }

    @Test
    void rssShouldFallBackToRequestHostWhenBlogUrlMissing() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey("blog_url")).thenReturn(null);
        when(blogArticleService.selectBlogArticleListForExport(any(BlogArticle.class))).thenReturn(List.of());

        mockMvc.perform(get("/blog/rss")
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "blog.example.com"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("https://blog.example.com")));
    }

    @Test
    void categoryArticlesShouldIncludeAllDescendantsWhenRequested() throws Exception
    {
        BlogCategory parent = new BlogCategory();
        parent.setId(1L);
        parent.setParentId(0L);
        BlogCategory child = new BlogCategory();
        child.setId(2L);
        child.setParentId(1L);
        BlogCategory grandchild = new BlogCategory();
        grandchild.setId(3L);
        grandchild.setParentId(2L);

        when(blogCategoryService.selectCategoryListForFront(any(BlogCategory.class)))
            .thenReturn(List.of(parent, child, grandchild));
        when(blogArticleService.selectBlogArticleList(any(BlogArticle.class)))
            .thenReturn(List.of());

        mockMvc.perform(get("/blog/article/category/1").param("includeChildren", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<BlogArticle> captor = ArgumentCaptor.forClass(BlogArticle.class);
        verify(blogArticleService).selectBlogArticleList(captor.capture());
        assertEquals(List.of(1L, 2L, 3L), captor.getValue().getCategoryIds());
    }

    @Test
    void rssShouldLimitToTenArticles() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey(anyString())).thenReturn("博客");
        java.util.concurrent.atomic.AtomicReference<com.github.pagehelper.Page<?>> captured =
            new java.util.concurrent.atomic.AtomicReference<>();
        when(blogArticleService.selectBlogArticleListForExport(any())).thenAnswer(invocation -> {
            captured.set(com.github.pagehelper.PageHelper.getLocalPage());
            return List.of();
        });

        mockMvc.perform(get("/blog/rss")).andExpect(status().isOk());

        // 旧实现是把全部已发布文章（含正文）拉进内存再截前 10 条
        assertNotNull(captured.get(), "RSS 必须用 PageHelper 限制条数");
        assertEquals(1, captured.get().getPageNum());
        assertEquals(10, captured.get().getPageSize());
    }
}
