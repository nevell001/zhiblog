package com.zhi.system.controller;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.zhi.common.annotation.Log;
import com.zhi.common.core.controller.BaseController;
import com.zhi.common.core.domain.AjaxResult;
import com.zhi.common.enums.BusinessType;
import com.zhi.common.exception.ServiceException;
import com.zhi.common.utils.StringUtils;
import com.zhi.common.utils.ModernDateUtils;
import com.zhi.system.domain.BlogArticle;
import com.zhi.system.domain.BlogArticleRevision;
import com.zhi.system.domain.BlogCategory;
import com.zhi.system.domain.BlogTag;
import com.zhi.system.service.IBlogArticleService;
import com.zhi.common.utils.html.MarkdownUtil;
import com.zhi.system.service.IBlogCategoryService;
import com.zhi.system.service.IBlogTagService;
import com.zhi.common.utils.poi.ExcelUtil;
import com.zhi.common.core.page.TableDataInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 文章管理Controller
 * 
 * @author nevell
 * @date 2025-11-14
 */
@RestController
@RequestMapping("/system/article")
public class BlogArticleController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(BlogArticleController.class);

    /**
     * 错误消息常量
     */
    private static final String MSG_SELECT_ARTICLES_TO_UPDATE = "请选择要更新的文章";
    private static final String PARAM_IS_TOP = "isTop";
    private static final String PARAM_IS_RECOMMEND = "isRecommend";

    @Autowired
    private IBlogArticleService blogArticleService;

    @Autowired
    private IBlogCategoryService blogCategoryService;

    @Autowired
    private IBlogTagService blogTagService;

    /**
     * 查询文章列表
     */
    @PreAuthorize("@ss.hasPermi('blog:article:list')")
    @GetMapping("/list")
    public TableDataInfo list(BlogArticle blogArticle)
    {
        startPage();
        List<BlogArticle> list = blogArticleService.selectBlogArticleList(blogArticle);
        return getDataTable(list);
    }

    /**
     * 导出文章列表
     */
    @PreAuthorize("@ss.hasPermi('blog:article:export')")
    @Log(title = "文章管理", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, BlogArticle blogArticle)
    {
        // 导出需要正文列，走专用查询（列表接口的查询已不含 longtext）
        List<BlogArticle> list = blogArticleService.selectBlogArticleListForExport(blogArticle);
        ExcelUtil<BlogArticle> util = new ExcelUtil<BlogArticle>(BlogArticle.class);
        util.exportExcel(response, list, "文章数据");
    }

    /**
     * 获取当前登录用户的文章列表（用于个人中心）
     * 必须在 /{id} 端点之前定义，否则路径会被 /{id} 匹配
     */
    @GetMapping("/my")
    public TableDataInfo getMyArticles(BlogArticle blogArticle)
    {
        startPage();
        // 自动设置为当前登录用户的 ID
        Long currentUserId = getUserId();
        blogArticle.setAuthorId(currentUserId);
        List<BlogArticle> list = blogArticleService.selectBlogArticleList(blogArticle);
        return getDataTable(list);
    }

    /**
     * 获取文章详细信息
     */
    @PreAuthorize("@ss.hasPermi('blog:article:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        BlogArticle article = blogArticleService.selectBlogArticleById(id);
        if (article == null) {
            return error("文章不存在");
        }

        return success(article);
    }

    /**
     * 查询文章版本列表
     */
    @PreAuthorize("@ss.hasPermi('blog:article:list')")
    @GetMapping("/{articleId}/revisions")
    public AjaxResult revisions(@PathVariable("articleId") Long articleId)
    {
        return success(blogArticleService.selectArticleRevisions(articleId));
    }

    /**
     * 查询文章版本详情
     */
    @PreAuthorize("@ss.hasPermi('blog:article:query')")
    @GetMapping("/revision/{revisionId}")
    public AjaxResult revision(@PathVariable("revisionId") Long revisionId)
    {
        BlogArticleRevision revision = blogArticleService.selectArticleRevision(revisionId);
        return revision == null ? error("文章版本不存在") : success(revision);
    }

    /**
     * 恢复到指定历史版本
     */
    @PreAuthorize("@ss.hasPermi('blog:article:edit')")
    @Log(title = "文章版本", businessType = BusinessType.UPDATE)
    @PutMapping("/revision/{revisionId}/restore")
    public AjaxResult restoreRevision(@PathVariable("revisionId") Long revisionId)
    {
        try
        {
            int result = blogArticleService.restoreArticleRevision(revisionId);
            return result > 0 ? success("已恢复到该版本") : error("恢复失败");
        }
        catch (ServiceException | IllegalArgumentException e)
        {
            return warn(e.getMessage());
        }
    }

    /**
     * 新增文章
     */
    @PreAuthorize("@ss.hasPermi('blog:article:add')")
    @Log(title = "文章管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody Map<String, Object> params)
    {
        // 解析文章信息
        BlogArticle blogArticle = parseArticleFromParams(params);
        if (blogArticle.getFormat() == null) {
            blogArticle.setFormat("html");
        }

        // 解析标签ID列表
        List<Long> tagIds = parseTagIds(params.get("tagIds"));

        // 插入文章
        int result = blogArticleService.insertBlogArticle(blogArticle);
        if (result > 0) {
            // 关联标签
            if (tagIds != null && !tagIds.isEmpty()) {
                blogArticleService.insertArticleTagRelations(blogArticle.getId(), tagIds);
            }
            blogArticleService.refreshLatestRevisionTags(blogArticle.getId());
            return success("文章创建成功");
        } else {
            return error("文章创建失败");
        }
    }

    /**
     * 修改文章
     */
    @PreAuthorize("@ss.hasPermi('blog:article:edit')")
    @Log(title = "文章管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody Map<String, Object> params)
    {
        // 解析文章信息
        BlogArticle blogArticle = parseArticleFromParams(params);

        // 解析标签ID列表
        List<Long> tagIds = parseTagIds(params.get("tagIds"));

        // 更新文章
        int result = blogArticleService.updateBlogArticle(blogArticle);
        if (result > 0) {
            // 仅当显式传入 tagIds 时更新标签关联，避免漏传清空文章标签
            if (tagIds != null) {
                blogArticleService.updateArticleTagRelations(blogArticle.getId(), tagIds);
                blogArticleService.refreshLatestRevisionTags(blogArticle.getId());
            }
            return success("文章更新成功");
        } else {
            return error("文章更新失败");
        }
    }

    /**
     * 删除文章（移入回收站）
     */
    @PreAuthorize("@ss.hasPermi('blog:article:remove')")
    @Log(title = "文章管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable("ids") Long[] ids)
    {
        return toAjax(blogArticleService.deleteBlogArticleByIds(ids));
    }

    /**
     * 回收站：查询已删除文章列表
     */
    @PreAuthorize("@ss.hasPermi('blog:article:list')")
    @GetMapping("/recycle/list")
    public TableDataInfo recycleList(BlogArticle blogArticle)
    {
        blogArticle.setDelFlag(1L);
        startPage();
        List<BlogArticle> list = blogArticleService.selectBlogArticleList(blogArticle);
        return getDataTable(list);
    }

    /**
     * 回收站：恢复文章
     */
    @PreAuthorize("@ss.hasPermi('blog:article:edit')")
    @Log(title = "文章管理", businessType = BusinessType.UPDATE)
    @PutMapping("/recycle/restore/{ids}")
    public AjaxResult restore(@PathVariable("ids") Long[] ids)
    {
        try
        {
            return toAjax(blogArticleService.restoreBlogArticleByIds(ids));
        }
        catch (ServiceException e)
        {
            // 标题冲突等业务拒绝：warn 返回 601，前端按警告提示而非“服务器错误”
            return warn(e.getMessage());
        }
    }

    /**
     * 回收站：彻底删除文章（不可恢复）
     */
    @PreAuthorize("@ss.hasPermi('blog:article:remove')")
    @Log(title = "文章管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/recycle/{ids}")
    public AjaxResult purge(@PathVariable("ids") Long[] ids)
    {
        return toAjax(blogArticleService.deleteRecycleBinByIds(ids));
    }

    /**
     * 获取分类和标签选项
     */
    @PreAuthorize("@ss.hasPermi('blog:article:query')")
    @GetMapping("/options")
    public AjaxResult getOptions()
    {
        Map<String, Object> result = new HashMap<>();

        // 获取分类列表
        BlogCategory categoryQuery = new BlogCategory();
        categoryQuery.setDelFlag("0");
        categoryQuery.setStatus(1);
        List<BlogCategory> categories = blogCategoryService.selectBlogCategoryList(categoryQuery);
        result.put("categories", categories);

        // 获取标签列表
        BlogTag tagQuery = new BlogTag();
        tagQuery.setDelFlag(0);
        List<BlogTag> tags = blogTagService.selectBlogTagList(tagQuery);
        result.put("tags", tags);

        return success(result);
    }

    /**
     * 批量更新文章状态
     */
    @PreAuthorize("@ss.hasPermi('blog:article:edit')")
    @Log(title = "文章管理", businessType = BusinessType.UPDATE)
    @PutMapping("/status")
    public AjaxResult updateStatus(@RequestBody Map<String, Object> params)
    {
        List<Long> ids = toLongIds(params.get("ids"));
        Integer status = toInteger(params.get("status"));

        if (ids == null || ids.isEmpty()) {
            return error(MSG_SELECT_ARTICLES_TO_UPDATE);
        }
        if (status == null) {
            return error("文章状态值无效");
        }

        int result = blogArticleService.updateArticleStatus(ids, status);
        return toAjax(result);
    }

    /**
     * 批量更新文章置顶状态
     */
    @PreAuthorize("@ss.hasPermi('blog:article:edit')")
    @Log(title = "文章管理", businessType = BusinessType.UPDATE)
    @PutMapping("/top")
    public AjaxResult updateTopStatus(@RequestBody Map<String, Object> params)
    {
        List<Long> ids = toLongIds(params.get("ids"));
        Integer isTop = toInteger(params.get(PARAM_IS_TOP));

        if (ids == null || ids.isEmpty()) {
            return error(MSG_SELECT_ARTICLES_TO_UPDATE);
        }
        if (isTop == null) {
            return error("置顶状态值无效");
        }

        int result = blogArticleService.updateArticleTopStatus(ids, isTop);
        return toAjax(result);
    }

    /**
     * 批量更新文章推荐状态
     */
    @PreAuthorize("@ss.hasPermi('blog:article:edit')")
    @Log(title = "文章管理", businessType = BusinessType.UPDATE)
    @PutMapping("/recommend")
    public AjaxResult updateRecommendStatus(@RequestBody Map<String, Object> params)
    {
        List<Long> ids = toLongIds(params.get("ids"));
        Integer isRecommend = toInteger(params.get(PARAM_IS_RECOMMEND));

        if (ids == null || ids.isEmpty()) {
            return error(MSG_SELECT_ARTICLES_TO_UPDATE);
        }
        if (isRecommend == null) {
            return error("推荐状态值无效");
        }

        int result = blogArticleService.updateArticleRecommendStatus(ids, isRecommend);
        return toAjax(result);
    }

    /**
     * 搜索文章
     */
    @PreAuthorize("@ss.hasPermi('blog:article:list')")
    @GetMapping("/search")
    public TableDataInfo search(@RequestParam("keyword") String keyword, BlogArticle blogArticle)
    {
        startPage();
        List<BlogArticle> list = blogArticleService.searchArticles(keyword, blogArticle);
        return getDataTable(list);
    }

    /**
     * 根据分类获取文章
     */
    @PreAuthorize("@ss.hasPermi('blog:article:list')")
    @GetMapping("/category/{categoryId}")
    public TableDataInfo getByCategory(@PathVariable("categoryId") Long categoryId, BlogArticle blogArticle)
    {
        blogArticle.setCategoryId(categoryId);
        startPage();
        List<BlogArticle> list = blogArticleService.selectBlogArticleList(blogArticle);
        return getDataTable(list);
    }

    /**
     * 根据标签获取文章
     */
    @PreAuthorize("@ss.hasPermi('blog:article:list')")
    @GetMapping("/tag/{tagId}")
    public TableDataInfo getByTag(@PathVariable("tagId") Long tagId)
    {
        startPage();
        List<BlogArticle> list = blogArticleService.selectArticlesByTagId(tagId);
        return getDataTable(list);
    }

    /**
     * 从参数中解析文章对象
     */
    private BlogArticle parseArticleFromParams(Map<String, Object> params) {
        BlogArticle article = new BlogArticle();

        if (params.get("id") != null) {
            article.setId(Long.valueOf(params.get("id").toString()));
        }
        if (params.get("title") != null) {
            article.setTitle(params.get("title").toString());
        }
        if (params.get("summary") != null) {
            article.setSummary(params.get("summary").toString());
        }
        if (params.get("content") != null) {
            article.setContent(params.get("content").toString());
        }
        if (params.get("coverUrl") != null) {
            article.setCoverUrl(params.get("coverUrl").toString());
        }
        if (params.get("categoryId") != null) {
            String categoryIdStr = params.get("categoryId").toString();
            try {
                // 检查是否为有效的数字字符串
                if (!categoryIdStr.isEmpty() && !categoryIdStr.equals("NaN")) {
                    article.setCategoryId(Long.valueOf(categoryIdStr));
                }
            } catch (NumberFormatException e) {
                // 忽略无效的 categoryId 参数
                log.warn("无效的 categoryId 参数: {}", categoryIdStr);
            }
        }
        if (params.get("status") != null) {
            article.setStatus(Long.valueOf(params.get("status").toString()));
        }
        if (params.get("publishTime") != null) {
            String publishTimeStr = params.get("publishTime").toString().trim();
            if (!publishTimeStr.isEmpty()) {
                java.time.LocalDateTime parsed = ModernDateUtils.parseDateTime(publishTimeStr);
                if (parsed != null) {
                    article.setPublishTime(ModernDateUtils.toDate(parsed));
                } else {
                    log.warn("无效的发布时间参数: {}", publishTimeStr);
                }
            }
        }
        if (params.get(PARAM_IS_TOP) != null) {
            article.setIsTop(Long.valueOf(params.get(PARAM_IS_TOP).toString()));
        }
        if (params.get(PARAM_IS_RECOMMEND) != null) {
            article.setIsRecommend(Long.valueOf(params.get(PARAM_IS_RECOMMEND).toString()));
        }
        if (params.get("authorId") != null) {
            article.setAuthorId(Long.valueOf(params.get("authorId").toString()));
        }
        if (params.get("authorName") != null) {
            article.setAuthorName(params.get("authorName").toString());
        }

        // Markdown 文章：保存源码并由服务端渲染 HTML 双写。
        // 没传 format 时不要强行改成 html —— 编辑接口是部分更新，漏传不能把 Markdown 文章打回 html。
        String formatValue = params.get("format") == null ? null : params.get("format").toString();
        if (params.get("contentMd") != null) {
            article.setContentMd(params.get("contentMd").toString());
        }
        if (formatValue != null) {
            boolean markdown = "markdown".equalsIgnoreCase(formatValue);
            article.setFormat(markdown ? "markdown" : "html");
            if (markdown && StringUtils.isNotEmpty(article.getContentMd())) {
                article.setContent(MarkdownUtil.toHtml(article.getContentMd()));
            }
        }

        return article;
    }
    
    /** JSON 数组经 Jackson 反序列化后元素常是 Integer；统一转成 Long，避免 ClassCastException。 */
    private static List<Long> toLongIds(Object idsObj) {
        if (!(idsObj instanceof List<?> raw)) {
            return null;
        }
        List<Long> ids = new java.util.ArrayList<>(raw.size());
        for (Object value : raw) {
            try {
                ids.add(Long.valueOf(String.valueOf(value)));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return ids;
    }

    private static Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 解析标签ID列表
     */
    @SuppressWarnings("unchecked")
    private List<Long> parseTagIds(Object tagIdsObj) {
        // 没传（或不是数组）返回 null，表示“不动标签”；显式传 [] 才表示“清空标签”。
        if (!(tagIdsObj instanceof List)) {
            return null;
        }
        List<Long> tagIds = new java.util.ArrayList<>();
        for (Object tagIdObj : (List<Object>) tagIdsObj) {
            if (tagIdObj instanceof Number) {
                tagIds.add(((Number) tagIdObj).longValue());
            } else if (tagIdObj instanceof String) {
                try {
                    tagIds.add(Long.parseLong((String) tagIdObj));
                } catch (NumberFormatException e) {
                    // 忽略无效的数字
                }
            }
        }
        return tagIds;
    }
}
