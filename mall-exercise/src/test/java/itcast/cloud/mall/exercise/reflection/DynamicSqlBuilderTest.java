package itcast.cloud.mall.exercise.reflection;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/17 20:53
 */
class DynamicSqlBuilderTest {
    @Test
    void testGetTableName() {
        String tableName = DynamicSqlBuilder.getTableName(TestEntity.class);
        assertEquals("test_table", tableName);
    }

    @Test
    void testGetColumnNames() {
        var columns = DynamicSqlBuilder.getColumnNames(TestEntity.class);

        assertTrue(columns.contains("id"));
        assertTrue(columns.contains("user_name"));
        assertTrue(columns.contains("user_age"));
        assertEquals(3, columns.size());
    }

    @Test
    void testBuildSelectSql() {
        String sql = DynamicSqlBuilder.buildSelectSql(TestEntity.class);
        assertEquals("SELECT id, user_name, user_age FROM test_table", sql);
    }

    @Test
    void testBuildSelectSqlWithExclude() {
        String sql = DynamicSqlBuilder.buildSelectSql(TestEntity.class, "user_age");
        assertEquals("SELECT id, user_name FROM test_table", sql);
    }

    @Test
    void testBuildInsertSql() {
        TestEntity entity = new TestEntity();
        entity.setId(1L);
        entity.setUserName("张三");
        entity.setUserAge(25);

        String sql = DynamicSqlBuilder.buildInsertSql(entity);

        assertTrue(sql.startsWith("INSERT INTO test_table"));
        assertTrue(sql.contains("id"));
        assertTrue(sql.contains("user_name"));
        assertTrue(sql.contains("'张三'"));
    }

    @Test
    void testBuildUpdateSql() {
        TestEntity entity = new TestEntity();
        entity.setId(1L);
        entity.setUserName("李四");
        entity.setUserAge(30);

        String sql = DynamicSqlBuilder.buildUpdateSql(entity, 1L);

        assertTrue(sql.startsWith("UPDATE test_table SET"));
        assertTrue(sql.contains("user_name = '李四'"));
        assertTrue(sql.contains("WHERE id = 1"));
    }

    @Test
    void testCamelToUnderscore() {
        assertEquals("user_name", DynamicSqlBuilder.camelToUnderscore("userName"));
        assertEquals("sku_name", DynamicSqlBuilder.camelToUnderscore("skuName"));
        assertEquals("id", DynamicSqlBuilder.camelToUnderscore("id"));
    }

    // 测试用实体类
    @Data
    @TableName("test_table")
    static class TestEntity {
        @TableId("id")
        private Long id;

        @TableField("user_name")
        private String userName;

        @TableField("user_age")
        private Integer userAge;
    }
}