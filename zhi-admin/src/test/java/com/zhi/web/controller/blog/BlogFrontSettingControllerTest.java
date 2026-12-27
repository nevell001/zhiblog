package com.zhi.web.controller.blog;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.zhi.common.cache.UnifiedCacheManager;
import com.zhi.system.domain.SysConfig;
import com.zhi.system.service.IBlogSettingService;
import com.zhi.system.service.ISysConfigService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 公开博客设置接口：theme_color 必须匿名可见，否则换主题色对访客不生效。
 */
class BlogFrontSettingControllerTest
{
    private final ISysConfigService configService = mock(ISysConfigService.class);

    private final IBlogSettingService blogSettingService = mock(IBlogSettingService.class);

    private final UnifiedCacheManager unifiedCacheManager = mock(UnifiedCacheManager.class);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp()
    {
        BlogFrontSettingController controller = new BlogFrontSettingController();
        ReflectionTestUtils.setField(controller, "configService", configService);
        ReflectionTestUtils.setField(controller, "blogSettingService", blogSettingService);
        ReflectionTestUtils.setField(controller, "unifiedCacheManager", unifiedCacheManager);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        when(configService.selectConfigList(any(SysConfig.class))).thenReturn(List.of());
    }

    @Test
    @DisplayName("公开设置返回 blog_setting 的 theme_color")
    void publicSettingsExposeThemeColor() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            return "theme_color".equals(key) ? "#1d4ed8" : null;
        });

        mockMvc.perform(get("/common/blog/setting"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.theme_color").value("#1d4ed8"));
    }

    @Test
    @DisplayName("theme_color 缺省时回落到默认竹青")
    void missingThemeColorFallsBackToDefault() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey(anyString())).thenReturn(null);

        mockMvc.perform(get("/common/blog/setting"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.theme_color").value("#0f766e"));
    }

    @Test
    @DisplayName("公开设置返回 blog_setting 的 page_size")
    void publicSettingsExposePageSize() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            return "page_size".equals(key) ? "10" : null;
        });

        mockMvc.perform(get("/common/blog/setting"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.page_size").value("10"));
    }

    @Test
    @DisplayName("page_size 缺省时回落到默认 5")
    void missingPageSizeFallsBackToDefault() throws Exception
    {
        when(blogSettingService.selectSettingValueByKey(anyString())).thenReturn(null);

        mockMvc.perform(get("/common/blog/setting"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.page_size").value("5"));
    }
}
