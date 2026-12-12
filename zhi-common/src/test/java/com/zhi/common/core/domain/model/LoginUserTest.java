package com.zhi.common.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhi.common.core.domain.entity.SysUser;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * LoginUser 权限与缓存序列化行为。
 */
class LoginUserTest
{
    @Test
    void authoritiesMirrorPermissions()
    {
        LoginUser loginUser = new LoginUser();
        loginUser.setPermissions(Set.of("monitor:actuator:list", "blog:article:list"));

        assertEquals(2, loginUser.getAuthorities().size());
        assertTrue(loginUser.getAuthorities().stream()
            .anyMatch(authority -> "monitor:actuator:list".equals(authority.getAuthority())));
    }

    @Test
    void authoritiesAreEmptyWhenPermissionsMissing()
    {
        LoginUser loginUser = new LoginUser();
        assertTrue(loginUser.getAuthorities().isEmpty());

        loginUser.setPermissions(Set.of());
        assertTrue(loginUser.getAuthorities().isEmpty());
    }

    @Test
    void authoritiesAreNotSerializedIntoRedisCache() throws Exception
    {
        SysUser user = new SysUser();
        user.setUserName("test");
        user.setPassword("test-password");

        LoginUser loginUser = new LoginUser();
        loginUser.setUser(user);
        loginUser.setPermissions(Set.of("monitor:actuator:list"));

        String json = new ObjectMapper().writeValueAsString(loginUser);

        assertFalse(json.contains("authorities"));
    }
}
