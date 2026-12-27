package com.zhi.system.mapper;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 标签云 SQL 的 H2 行为测试：用 CTE + ROW_NUMBER 取代逐标签相关子查询后，
 * article_count 与 latest_article_* 仍要正确。
 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@MapperScan("com.zhi.system.mapper")
@TestPropertySource(properties = {
    "mybatis.mapperLocations=classpath:mapper/system/BlogTagMapper.xml",
    "mybatis.typeAliasesPackage=com.zhi.system.domain",
    "spring.sql.init.mode=always"
})
@Sql(scripts = "/schema.sql")
class BlogTagCloudMapperTest
{
    @Autowired
    private BlogTagMapper blogTagMapper;

    @Test
    @Sql(statements = {
        "DELETE FROM blog_article_tag",
        "DELETE FROM blog_article",
        "DELETE FROM blog_tag",
        "INSERT INTO blog_tag (id, name, description, color, del_flag, create_time) VALUES (1, 'Java', 'desc', '#112233', '0', '2026-01-01 00:00:00')",
        "INSERT INTO blog_tag (id, name, description, color, del_flag, create_time) VALUES (2, '空标签', 'desc', '#445566', '0', '2026-01-02 00:00:00')",
        "INSERT INTO blog_tag (id, name, description, color, del_flag, create_time) VALUES (3, '已删标签', 'desc', '#778899', '1', '2026-01-03 00:00:00')",
        "INSERT INTO blog_article (id, title, status, del_flag, create_time) VALUES (11, '旧文章', 1, '0', '2026-01-01 10:00:00')",
        "INSERT INTO blog_article (id, title, status, del_flag, create_time) VALUES (12, '新文章', 1, '0', '2026-02-01 10:00:00')",
        "INSERT INTO blog_article (id, title, status, del_flag, create_time) VALUES (13, '草稿', 0, '0', '2026-03-01 10:00:00')",
        "INSERT INTO blog_article (id, title, status, del_flag, create_time) VALUES (14, '已删文章', 1, '1', '2026-03-01 10:00:00')",
        "INSERT INTO blog_article_tag (article_id, tag_id) VALUES (11, 1), (12, 1), (13, 1), (14, 1)"
    })
    void tagCloudCountsVisibleArticlesAndPicksLatest()
    {
        List<Map<String, Object>> rows = blogTagMapper.getTagCloud();

        assertEquals(2, rows.size(), "已删除的标签不应出现");
        assertEquals(1L, ((Number) firstValue(rows.get(0), "id")).longValue());
        assertEquals(2L, ((Number) firstValue(rows.get(0), "article_count")).longValue(),
                "只算已发布且未删除的文章");
        assertEquals(12L, ((Number) firstValue(rows.get(0), "latest_article_id")).longValue());
        assertEquals("新文章", firstValue(rows.get(0), "latest_article_title"));

        assertEquals(2L, ((Number) firstValue(rows.get(1), "id")).longValue());
        assertEquals(0L, ((Number) firstValue(rows.get(1), "article_count")).longValue());
        assertNull(firstValue(rows.get(1), "latest_article_id"));
    }

    private static Object firstValue(Map<String, Object> row, String column)
    {
        return row.entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase(column))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }
}
