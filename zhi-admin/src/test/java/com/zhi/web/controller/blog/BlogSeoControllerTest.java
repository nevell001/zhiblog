package com.zhi.web.controller.blog;

import com.zhi.system.domain.BlogPage;
import com.zhi.system.service.IBlogArticleService;
import com.zhi.system.service.IBlogPageService;
import com.zhi.system.service.IBlogSettingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * /sitemap.xml 与 /robots.txt 测试。
 *
 * <p>审计发现两个问题：未配置「站点访问地址」时站点地图回落到 {@code http://localhost:3000}
 * （搜索引擎会收录 localhost），以及后台「Robots规则」设置根本没人读。</p>
 */
class BlogSeoControllerTest
{
    private IBlogSettingService blogSettingService;

    private IBlogArticleService blogArticleService;

    private IBlogPageService blogPageService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp()
    {
        blogSettingService = mock(IBlogSettingService.class);
        BlogSeoController controller = new BlogSeoController();
        ReflectionTestUtils.setField(controller, "blogSettingService", blogSettingService);
        blogArticleService = mock(IBlogArticleService.class);
        ReflectionTestUtils.setField(controller, "blogArticleService", blogArticleService);
        blogPageService = mock(IBlogPageService.class);
        ReflectionTestUtils.setField(controller, "blogPageService", blogPageService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private String body(String path, String host, int port) throws Exception
    {
        MvcResult result = mockMvc.perform(get(path).header("Host", host).secure(true)
                .with(request -> {
                    request.setScheme("https");
                    request.setServerName(host);
                    request.setServerPort(port);
                    return request;
                }))
            .andExpect(status().isOk())
            .andReturn();
        return result.getResponse().getContentAsString();
    }

    @Test
    @DisplayName("未配置站点访问地址时，站点地图用请求域名而不是 localhost")
    void sitemapFallsBackToRequestHost() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey(anyString())).thenReturn(null);
        when(blogPageService.selectBlogPageBySlug("about")).thenReturn(new BlogPage());

        String xml = body("/sitemap.xml", "blog.example.com", 443);

        assertFalse(xml.contains("localhost"), "站点地图绝不能出现 localhost：\n" + xml);
        assertTrue(xml.contains("<loc>https://blog.example.com/</loc>"), xml);
        assertTrue(xml.contains("https://blog.example.com/blog/about"), xml);
        assertTrue(xml.contains("https://blog.example.com/blog/guestbook"),
                "guestbook_enabled 未配置时应按开启处理");
        verify(blogArticleService).selectSitemapArticles();
    }

    @Test
    @DisplayName("没有已发布的关于页时 sitemap 不输出 /blog/about")
    void sitemapOmitsAboutWhenPageMissing() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey("blog_url")).thenReturn("https://blog.example.com");
        when(blogPageService.selectBlogPageBySlug("about")).thenReturn(null);

        String xml = body("/sitemap.xml", "blog.example.com", 443);

        assertFalse(xml.contains("/blog/about"), "没有关于页时不应输出 /blog/about：\n" + xml);
    }

    @Test
    @DisplayName("留言板关闭时 sitemap 不再输出 /blog/guestbook")
    void sitemapOmitsGuestbookWhenDisabled() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey("blog_url")).thenReturn("https://blog.example.com");
        when(blogSettingService.selectSettingValueByKey("guestbook_enabled")).thenReturn("false");

        String xml = body("/sitemap.xml", "blog.example.com", 443);

        assertFalse(xml.contains("/blog/guestbook"), "关闭的留言板不应出现在 sitemap：\n" + xml);
    }

    @Test
    @DisplayName("配置了站点访问地址时优先使用它")
    void sitemapPrefersConfiguredSiteUrl() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey(anyString())).thenReturn("https://myblog.example.com/");

        String xml = body("/sitemap.xml", "internal-host:8080", 8080);

        assertTrue(xml.contains("<loc>https://myblog.example.com/</loc>"), xml);
        assertFalse(xml.contains("internal-host"), xml);
    }

    @Test
    @DisplayName("Robots规则含 noindex 时整站关闭爬虫抓取")
    void robotsHonoursNoindexSetting() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey("blog_url")).thenReturn("https://blog.example.com");
        when(blogSettingService.selectSettingValueByKey("seo_robots")).thenReturn("noindex,nofollow");

        String txt = body("/robots.txt", "blog.example.com", 443);

        assertTrue(txt.contains("Disallow: /"), txt);
        assertFalse(txt.contains("Allow: /"), "noindex 时不应再声明 Allow: /\n" + txt);
        assertTrue(txt.contains("Sitemap: https://blog.example.com/sitemap.xml"), txt);
    }

    @Test
    @DisplayName("Robots规则为常规值时保持默认抓取策略")
    void robotsDefaultsToAllow() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey("blog_url")).thenReturn("https://blog.example.com");
        when(blogSettingService.selectSettingValueByKey("seo_robots")).thenReturn("index,follow");

        String txt = body("/robots.txt", "blog.example.com", 443);

        assertTrue(txt.contains("Allow: /"), txt);
        assertTrue(txt.contains("Disallow: /admin"), txt);
    }
}
