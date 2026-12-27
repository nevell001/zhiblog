package com.zhi.system.mapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 回收站 del_flag 契约守卫（源码级契约：断言的是整个 mapper 目录里每条语句的过滤条件，
 * 只能扫描 XML，无法用挂载组件覆盖）。
 *
 * <p>发布出去的语句必须默认只看未删除行（{@code del_flag = 0}），否则回收站里的文章
 * 会漏到前台列表/导出里。后台管理列表是唯一例外：它必须带上
 * {@code <choose><when delFlag != null>} + {@code <otherwise>del_flag = 0</otherwise>}
 * 的开关，否则回收站页面取不到已删除行。
 *
 * <p>历史回归：曾经把 {@code selectBlogArticleList} 的 otherwise 分支改成 {@code 1=1}，
 * 回收站文章直接出现在前台列表里；单测全绿，只有上站才发现。
 */
class RecycleBinDelFlagContractTest
{
    /** 后台允许按 delFlag 切换的管理列表语句。 */
    // 同一个 mapper 有多条管理列表，key 必须带语句名，否则 Map 会吞掉后面的条目
    private static final List<String[]> MANAGED_LISTS = List.of(
            new String[] {"BlogArticleMapper.xml", "selectBlogArticleList"},
            new String[] {"BlogArticleMapper.xml", "selectBlogArticleListForExport"});

    /**
     * 只看博客内容域里带回收站的 mapper：系统表（字典/角色菜单/用户）没有 del_flag 语义，
     * 计数类 UPDATE（浏览数/评论数）也不适用。
     */
    private static final List<String> SCOPED_MAPPERS = List.of(
            "BlogArticleMapper.xml", "BlogPageMapper.xml", "BlogFriendLinkMapper.xml");

    private static final Pattern STATEMENT = Pattern.compile(
            "<(select|update|insert|delete)\\s+id=\"([A-Za-z0-9_]+)\"");

    @Test
    @DisplayName("Mapper 语句必须显式过滤 del_flag，或走白名单里的回收站开关")
    void statementsFilterDelFlag() throws IOException
    {
        Path mapperDir = repoRoot().resolve("zhi-system/src/main/resources/mapper/system");
        List<String> offenders = new ArrayList<>();

        try (Stream<Path> files = Files.list(mapperDir))
        {
            files.filter(p -> SCOPED_MAPPERS.contains(p.getFileName().toString()))
                    .forEach(p -> checkFile(p.getFileName().toString(), mapperDir.resolve(p.getFileName()), offenders));
        }

        assertTrue(offenders.isEmpty(),
                "以下语句没有显式过滤 del_flag，回收站里的数据可能漏到前台：\n"
                        + String.join("\n", offenders));
    }

    @Test
    @DisplayName("回收站管理列表必须保留 otherwise=del_flag 0 的默认分支")
    void managedListsKeepSafeDefault() throws IOException
    {
        Path mapperDir = repoRoot().resolve("zhi-system/src/main/resources/mapper/system");
        List<String> offenders = new ArrayList<>();

        for (String[] e : MANAGED_LISTS)
        {
            String xml = Files.readString(mapperDir.resolve(e[0]));
            String body = statementBody(xml, e[1]);
            if (body == null)
            {
                offenders.add(e[0] + "  找不到语句 " + e[1]);
                continue;
            }
            boolean hasWhen = body.contains("<when test=\"delFlag != null");
            boolean safeDefault = Pattern.compile("<otherwise>\\s*(and\\s+)?(ba\\.)?del_flag\\s*=\\s*'?0'?\\s*</otherwise>")
                    .matcher(body).find();
            if (!hasWhen || !safeDefault)
            {
                offenders.add(e[0] + "#" + e[1] + "  缺少 delFlag 开关或 otherwise 不是 del_flag=0");
            }
        }

        assertTrue(offenders.isEmpty(),
                "回收站管理列表的默认过滤已不安全：\n" + String.join("\n", offenders));
    }

    @Test
    @DisplayName("彻底删除与恢复语句必须只命中回收站里的行（del_flag='1'）")
    void permanentDeleteAndRestoreOnlyTouchRecycled() throws IOException
    {
        Path mapperDir = repoRoot().resolve("zhi-system/src/main/resources/mapper/system");
        String xml = Files.readString(mapperDir.resolve("BlogArticleMapper.xml"));

        List<String> offenders = new ArrayList<>();
        for (String id : List.of("restoreBlogArticleByIds", "deleteBlogArticlePermanentlyByIds",
                "selectRecycledArticleIdsByIds"))
        {
            String body = statementBody(xml, id);
            if (body == null)
            {
                offenders.add("找不到语句 " + id);
                continue;
            }
            if (!body.contains("del_flag = '1'"))
            {
                offenders.add("BlogArticleMapper.xml#" + id + "  未限制 del_flag = '1'");
            }
        }

        assertTrue(offenders.isEmpty(),
                "恢复/彻底删除可能作用到正常文章：\n" + String.join("\n", offenders));
    }

    @Test
    @DisplayName("更新与删除语句必须只作用在未删除的行（del_flag = '0'）")
    void updateAndDeleteOnlyTouchLiveRows() throws IOException
    {
        Path mapperDir = repoRoot().resolve("zhi-system/src/main/resources/mapper/system");
        List<String> offenders = new ArrayList<>();

        for (String mapper : SCOPED_MAPPERS)
        {
            String xml = Files.readString(mapperDir.resolve(mapper));
            Matcher m = STATEMENT.matcher(xml);
            while (m.find())
            {
                String kind = m.group(1);
                String id = m.group(2);
                if (!"update".equals(kind) && !"delete".equals(kind))
                {
                    continue;
                }
                // 计数类 UPDATE 与文章专属语句（彻底删除只认 del_flag='1'、发布/置顶按主键）不走本规则，
                // 前者已在 permanentDeleteAndRestoreOnlyTouchRecycled 里单独约束
                if (id.startsWith("increase") || id.startsWith("add") || id.startsWith("change")
                        || id.equals("updateBlogArticle") || id.equals("updateArticleTopStatus")
                        || id.equals("updateArticleRecommendStatus") || id.equals("publishScheduledArticles")
                        || id.equals("deleteBlogArticlePermanentlyByIds"))
                {
                    continue;
                }
                String body = statementBody(xml, id);
                if (body == null)
                {
                    continue;
                }
                if (!body.contains("del_flag = '" + "0" + "'"))
                {
                    offenders.add(mapper + "#" + id + "  更新/删除未限定 del_flag = 0");
                }
            }
        }

        assertTrue(offenders.isEmpty(),
                "以下写语句可能改到/删到回收站里的行：\n" + String.join("\n", offenders));
    }

    private void checkFile(String fileName, Path file, List<String> offenders)
    {
        String xml;
        try
        {
            xml = Files.readString(file);
        }
        catch (IOException e)
        {
            return;
        }
        Matcher m = STATEMENT.matcher(xml);
        while (m.find())
        {
            String kind = m.group(1);
            String id = m.group(2);
            // insert 语句的 del_flag 由列默认值/choose 决定，不参与「列表过滤」判定
            if ("insert".equals(kind) || id.startsWith("increase")
                    || id.equals("addViewCount") || id.equals("addIncrementViewCount")
                    || id.equals("changeCommentCount") || id.endsWith("ById"))
            {
                continue;
            }
            String body = statementBody(xml, id);
            if (body == null)
            {
                continue;
            }
            boolean whitelisted = MANAGED_LISTS.stream().anyMatch(e -> e[0].equals(fileName) && e[1].equals(id));
            if (whitelisted)
            {
                continue;
            }
            if (!body.contains("del_flag"))
            {
                offenders.add(fileName + "#" + id + "  未出现 del_flag 过滤");
            }
        }
    }

    /** 取出某个语句标签内的内容（按同名标签配对，容忍嵌套）。 */
    private String statementBody(String xml, String id)
    {
        Pattern open = Pattern.compile("<(select|update|insert|delete)\\s+id=\"" + Pattern.quote(id) + "\"[^>]*>");
        Matcher m = open.matcher(xml);
        if (!m.find())
        {
            return null;
        }
        String kind = m.group(1);
        int start = m.end();
        int end = xml.indexOf("</" + kind + ">", start);
        return end < 0 ? null : xml.substring(start, end);
    }

    private Path repoRoot()
    {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !(Files.exists(p.resolve("zhi-system")) && Files.exists(p.resolve("pom.xml"))))
        {
            p = p.getParent();
        }
        if (p == null)
        {
            throw new IllegalStateException("找不到仓库根");
        }
        return p;
    }
}
