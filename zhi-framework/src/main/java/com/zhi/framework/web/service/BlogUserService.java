package com.zhi.framework.web.service;

import com.zhi.common.cache.UnifiedCacheManager;
import com.zhi.common.constant.CacheConstants;
import com.zhi.common.constant.Constants;
import com.zhi.common.core.domain.AjaxResult;
import com.zhi.common.core.domain.entity.SysRole;
import com.zhi.common.core.domain.entity.SysUser;
import com.zhi.common.core.domain.model.BlogRegisterBody;
import com.zhi.common.exception.ServiceException;
import com.zhi.common.exception.user.CaptchaException;
import com.zhi.common.exception.user.CaptchaExpireException;
import com.zhi.common.utils.DateUtils;
import com.zhi.common.utils.MessageUtils;
import com.zhi.common.utils.SecurityUtils;
import com.zhi.common.utils.StringUtils;
import com.zhi.framework.manager.AsyncManager;
import com.zhi.framework.manager.factory.AsyncFactory;
import com.zhi.system.mapper.SysRoleMapper;
import com.zhi.system.service.IBlogEmailService;
import com.zhi.system.service.ISysConfigService;
import com.zhi.system.service.ISysUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 博客用户服务
 * 用于博客前台用户注册登录
 *
 * @author nevell
 * @date 2025-01-26
 */
@Service
public class BlogUserService
{
    private static final Logger log = LoggerFactory.getLogger(BlogUserService.class);

    /** 博客用户类型标识 */
    private static final String USER_TYPE_BLOG = "01";

    /** 博客用户角色Key */
    private static final String BLOG_USER_ROLE_KEY = "blog_user";

    @Autowired
    private ISysUserService userService;

    @Autowired
    private ISysConfigService configService;

    @Autowired
    private UnifiedCacheManager unifiedCacheManager;

    @Autowired
    private IBlogEmailService emailService;

    @Autowired
    private SysRoleMapper roleMapper;

    /**
     * 注册博客用户
     *
     * @param registerBody 注册信息
     * @return 结果
     */
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult registerBlogUser(BlogRegisterBody registerBody)
    {
        String username = registerBody.getUsername();
        String password = registerBody.getPassword();
        String email = registerBody.getEmail();
        String emailCode = registerBody.getEmailCode();

        // 1. 校验图形验证码
        boolean captchaEnabled = configService.selectCaptchaEnabled();
        if (captchaEnabled)
        {
            validateCaptcha(username, registerBody.getCode(), registerBody.getUuid());
        }

        // 2. 无副作用的校验全部前置：唯一性、密码一致性、角色配置
        //    只有全部通过才消费邮箱验证码，失败用异常抛出让 @Transactional 回滚（不能 return error）
        SysUser checkUser = new SysUser();
        checkUser.setUserName(username);
        if (!userService.checkUserNameUnique(checkUser))
        {
            return AjaxResult.error("用户名已存在");
        }
        if (!checkEmailUnique(email))
        {
            return AjaxResult.error("邮箱已被使用");
        }
        if (!password.equals(registerBody.getConfirmPassword()))
        {
            return AjaxResult.error("两次输入的密码不一致");
        }
        SysRole blogRole = roleMapper.checkRoleKeyUnique(BLOG_USER_ROLE_KEY);
        if (blogRole == null)
        {
            log.error("博客用户角色不存在：role_key={}，请检查数据库初始化", BLOG_USER_ROLE_KEY);
            throw new ServiceException("系统配置异常，注册暂不可用，请联系管理员");
        }

        // 3. 校验邮箱验证码（这步会消费验证码，必须放在所有可能失败的校验之后）
        if (!emailService.verifyCode(email, emailCode, IBlogEmailService.CODE_TYPE_REGISTER))
        {
            return AjaxResult.error("邮箱验证码错误或已过期");
        }

        // 4. 创建博客用户
        SysUser blogUser = new SysUser();
        blogUser.setUserName(username);
        blogUser.setNickName(StringUtils.isNotEmpty(registerBody.getNickname())
            ? registerBody.getNickname()
            : username);
        blogUser.setEmail(email);
        blogUser.setPassword(SecurityUtils.encryptPassword(password));
        blogUser.setStatus("0"); // 正常状态
        blogUser.setPwdUpdateDate(DateUtils.getNowDate());
        blogUser.setUserType(USER_TYPE_BLOG); // 设置为博客用户类型

        // 5. 保存用户并分配角色：任何一步失败都要抛异常让事务回滚（验证码已消费则恢复）
        boolean regFlag = userService.registerUser(blogUser);
        if (!regFlag)
        {
            throw new ServiceException("注册失败，请联系系统管理人员");
        }
        userService.insertUserAuth(blogUser.getUserId(), new Long[]{blogRole.getRoleId()});
        log.info("博客用户注册成功并分配角色：username={}, roleId={}", username, blogRole.getRoleId());

        // 6. 记录注册日志
        AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.REGISTER,
                MessageUtils.message("user.register.success")));

        return AjaxResult.success("注册成功");
    }

    /**
     * 校验邮箱是否唯一
     *
     * @param email 邮箱地址
     * @return true=唯一, false=不唯一
     */
    public boolean checkEmailUnique(String email)
    {
        if (StringUtils.isEmpty(email))
        {
            return false;
        }

        SysUser user = new SysUser();
        user.setEmail(email);
        return userService.checkEmailUnique(user);
    }

    /**
     * 校验验证码
     *
     * @param username 用户名
     * @param code 验证码
     * @param uuid 唯一标识
     */
    private void validateCaptcha(String username, String code, String uuid)
    {
        if (StringUtils.isEmpty(code) || StringUtils.isEmpty(uuid))
        {
            throw new CaptchaException();
        }

        String verifyKey = CacheConstants.CAPTCHA_CODE_KEY + uuid;
        String captcha = unifiedCacheManager.get(verifyKey, String.class);
        unifiedCacheManager.delete(verifyKey);

        if (captcha == null)
        {
            throw new CaptchaExpireException();
        }

        if (!code.equalsIgnoreCase(captcha))
        {
            throw new CaptchaException();
        }
    }
}
