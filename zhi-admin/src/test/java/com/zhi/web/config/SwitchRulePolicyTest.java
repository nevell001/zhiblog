package com.zhi.web.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 功能开关口径守卫（源码级契约，跨产物）：
 * 断言「整棵后端源码里没有绕过 BlogSwitchUtils 的手写开关判定」，
 * 这件事只能扫描文件，无法靠挂载单个组件覆盖。
 *
 * <p>口径：只有 false / "false" / "0" / 0 视为关闭，其余（含缺行）都视为开启。
 * 历史回归：曾出现把 "1" 当关闭、以及各接口各写一份 equals("true") 的情况。
 * 允许的手写比较只有注册开关 {@code sys.account.registerUser}——它按版本约定
 * 只认字面量 "true"（默认关闭），与功能开关规则相反。
 */
class SwitchRulePolicyTest
{
    /** 与功能开关无关、允许直接比较字面量的配置键。 */
    private static final List<String> ALLOWED_KEYS = List.of("sys.account.registerUser");

    private static final String QUOTE = String.valueOf((char) 34);

    /** 匹配手写 true/false 字面量判定：x.equals("true") 或 "false".equals(x)。 */
    private static boolean hasLiteralSwitch(String line) {
        return line.contains(".equals(" + QUOTE + "true" + QUOTE)
                || line.contains(".equals(" + QUOTE + "false" + QUOTE)
                || line.contains(QUOTE + "true" + QUOTE + ".equals(")
                || line.contains(QUOTE + "false" + QUOTE + ".equals(");
    }

    @Test
    @DisplayName("功能开关不得手写 equals(\"true\")，必须走 BlogSwitchUtils")
    void switchesMustUseBlogSwitchUtils() throws IOException
    {
        Path root = repoRoot();
        List<String> offenders = new ArrayList<>();
        // zhi-admin 是启动模块（前台公开接口在这里），zhi-framework/zhi-system/zhi-common 各自扫一遍

        List<Path> scans = List.of(root.resolve("zhi-admin"), root.resolve("zhi-framework"),
                root.resolve("zhi-system"), root.resolve("zhi-common"));
        for (Path scanRoot : scans)
        try (Stream<Path> files = Files.walk(scanRoot))
        {
            files.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.toString().contains("/src/test/"))
                    .filter(p -> !p.getFileName().toString().equals("BlogSwitchUtils.java"))
                    // 该处是 JSON 值类型转换（把 "true" 转成布尔），不是开关判定，与口径无关
                    .filter(p -> !p.getFileName().toString().equals("BlogFrontController.java"))
                    .forEach(p -> collectOffenders(root, p, offenders));
        }

        assertTrue(offenders.isEmpty(),
                "以下位置手写了 true/false 字符串判定，请改用 BlogSwitchUtils.isOn/isOff：\n"
                        + String.join("\n", offenders));
    }

    private void collectOffenders(Path root, Path file, List<String> offenders)
    {
        String source;
        try
        {
            source = Files.readString(file);
        }
        catch (IOException e)
        {
            return;
        }
        String[] lines = source.split("\n");
        for (int i = 0; i < lines.length; i++)
        {
            String line = lines[i];
            if (line.trim().startsWith("*") || line.trim().startsWith("//"))
            {
                continue;
            }
            if (!hasLiteralSwitch(line))
            {
                continue;
            }
            if (ALLOWED_KEYS.stream().anyMatch(line::contains))
            {
                continue;
            }
            offenders.add(root.relativize(file) + ":" + (i + 1) + "  " + line.trim());
        }
    }

    @Test
    @DisplayName("BlogSwitchUtils 本身仍按「只有 false/0 是关闭」的规则判定")
    void switchUtilsKeepsItsContract()
    {
        assertFalse(com.zhi.common.utils.BlogSwitchUtils.isOn("false"));
        assertFalse(com.zhi.common.utils.BlogSwitchUtils.isOn("0"));
        assertFalse(com.zhi.common.utils.BlogSwitchUtils.isOn(" FALSE "));
        assertTrue(com.zhi.common.utils.BlogSwitchUtils.isOn("true"));
        assertTrue(com.zhi.common.utils.BlogSwitchUtils.isOn(null));
        assertTrue(com.zhi.common.utils.BlogSwitchUtils.isOn(""));
        assertTrue(com.zhi.common.utils.BlogSwitchUtils.isOn("1"));
    }

    private Path repoRoot()
    {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.exists(p.resolve("zhi-admin"))
                || (p != null && !Files.exists(p.resolve("pom.xml"))))
        {
            p = p.getParent();
        }
        if (p == null)
        {
            throw new IllegalStateException("找不到仓库根（含 pom.xml 的目录）");
        }
        return p;
    }
}