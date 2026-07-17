# Java反射机制实战练习

> **编写说明**: 本文档基于云商城项目实际业务场景,由20年Java架构经验的后端架构师编写
> **适用场景**: 动态数据处理、DTO转换、通用工具开发等核心业务
> **前置知识**: Java类加载机制、注解基础、泛型基础

---

## 练习1: 通用DTO转换器

### 业务场景
商城系统中存在大量Entity与DTO之间的转换需求,如`SkuInfo`→`ProductDTO`、`Category`→`CategoryDTO`。手动编写转换代码繁琐且容易出错,需要开发通用的转换工具。

### 技术要点
- `Class.getDeclaredFields()`获取字段
- `Field.setAccessible()`打破封装
- `Field.get()`/`Field.set()`字段读写
- 异常处理与性能考虑

### 思维链

```
源对象 Source
    ↓
获取Class对象
    ↓
获取所有字段
    ↓
遍历字段
    ├─ 目标类有同名字段? ─ 是 → 获取字段值 → 设置到目标对象
    └─ 目标类无同名字段? ─ 否 → 跳过
    ↓
返回目标对象
```

### 步骤分解

1. 获取源对象和目标类的Class对象
2. 遍历源对象的所有字段(包括私有字段)
3. 在目标类中查找同名字段
4. 复制字段值(类型检查)
5. 返回目标对象

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 通用DTO转换器
 * 练习重点: 反射获取字段 + 字段值复制
 */
public class BeanConverter {

    /**
     * 对象属性复制(同名且类型兼容的字段)
     * @param source 源对象
     * @param targetClass 目标类
     * @param <T> 目标类型
     * @return 目标对象
     */
    public static <T> T copy(Object source, Class<T> targetClass) {
        if (source == null) {
            return null;
        }

        try {
            // 【步骤1】创建目标对象实例
            T target = targetClass.getDeclaredConstructor().newInstance();

            // 【步骤2】获取源对象的所有字段
            Class<?> sourceClass = source.getClass();
            Field[] sourceFields = sourceClass.getDeclaredFields();

            // 【步骤3】遍历字段并复制
            for (Field sourceField : sourceFields) {
                // 打破封装,访问私有字段
                sourceField.setAccessible(true);

                // 获取字段名
                String fieldName = sourceField.getName();

                try {
                    // 在目标类中查找同名字段
                    Field targetField = targetClass.getDeclaredField(fieldName);
                    targetField.setAccessible(true);

                    // 获取源字段值
                    Object value = sourceField.get(source);

                    // 类型检查
                    if (value != null && isTypeCompatible(sourceField.getType(),
                                                          targetField.getType())) {
                        // 设置到目标对象
                        targetField.set(target, value);
                    }
                } catch (NoSuchFieldException e) {
                    // 目标类没有该字段,跳过
                }
            }

            return target;

        } catch (Exception e) {
            throw new RuntimeException("对象复制失败", e);
        }
    }

    /**
     * 批量转换List
     * @param sourceList 源列表
     * @param targetClass 目标类
     * @param <S> 源类型
     * @param <T> 目标类型
     * @return 目标列表
     */
    public static <S, T> List<T> copyList(List<S> sourceList, Class<T> targetClass) {
        if (sourceList == null) {
            return null;
        }

        List<T> targetList = new ArrayList<>();
        for (S source : sourceList) {
            targetList.add(copy(source, targetClass));
        }
        return targetList;
    }

    /**
     * 类型兼容性检查
     */
    private static boolean isTypeCompatible(Class<?> sourceType, Class<?> targetType) {
        // 相同类型
        if (sourceType.equals(targetType)) {
            return true;
        }

        // 基本类型与包装类兼容
        if (sourceType.isPrimitive() || targetType.isPrimitive()) {
            return isPrimitiveWrapperCompatible(sourceType, targetType);
        }

        // 父类/子类关系
        return targetType.isAssignableFrom(sourceType);
    }

    /**
     * 基本类型与包装类兼容性检查
     */
    private static boolean isPrimitiveWrapperCompatible(Class<?> type1, Class<?> type2) {
        if (type1 == int.class || type1 == Integer.class) {
            return type2 == int.class || type2 == Integer.class;
        }
        if (type1 == long.class || type1 == Long.class) {
            return type2 == long.class || type2 == Long.class;
        }
        if (type1 == double.class || type1 == Double.class) {
            return type2 == double.class || type2 == Double.class;
        }
        if (type1 == boolean.class || type1 == Boolean.class) {
            return type2 == boolean.class || type2 == Boolean.class;
        }
        return false;
    }

    /**
     * 忽略空值的复制
     */
    public static <T> T copyNonNull(Object source, Class<T> targetClass) {
        if (source == null) {
            return null;
        }

        try {
            T target = targetClass.getDeclaredConstructor().newInstance();

            Field[] sourceFields = source.getClass().getDeclaredFields();
            for (Field sourceField : sourceFields) {
                sourceField.setAccessible(true);
                String fieldName = sourceField.getName();

                try {
                    Field targetField = targetClass.getDeclaredField(fieldName);
                    targetField.setAccessible(true);

                    Object value = sourceField.get(source);

                    // 【关键】只复制非空值
                    if (value != null) {
                        targetField.set(target, value);
                    }
                } catch (NoSuchFieldException ignored) {
                }
            }

            return target;

        } catch (Exception e) {
            throw new RuntimeException("对象复制失败", e);
        }
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import lombok.Data;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BeanConverterTest {

    @Test
    void testCopy() {
        // 准备源对象
        SkuEntity source = new SkuEntity();
        source.setId(1L);
        source.setSkuName("iPhone 15");
        source.setPrice(6999.0);
        source.setStock(100);
        source.setInternalField("内部字段"); // DTO中没有的字段

        // 执行转换
        SkuDTO target = BeanConverter.copy(source, SkuDTO.class);

        // 验证结果
        assertNotNull(target);
        assertEquals(1L, target.getId());
        assertEquals("iPhone 15", target.getSkuName());
        assertEquals(6999.0, target.getPrice());
        assertEquals(100, target.getStock());
    }

    @Test
    void testCopyList() {
        SkuEntity entity1 = new SkuEntity();
        entity1.setId(1L);
        entity1.setSkuName("商品1");
        entity1.setPrice(1000.0);

        SkuEntity entity2 = new SkuEntity();
        entity2.setId(2L);
        entity2.setSkuName("商品2");
        entity2.setPrice(2000.0);

        List<SkuEntity> entities = Arrays.asList(entity1, entity2);

        List<SkuDTO> dtos = BeanConverter.copyList(entities, SkuDTO.class);

        assertEquals(2, dtos.size());
        assertEquals("商品1", dtos.get(0).getSkuName());
        assertEquals("商品2", dtos.get(1).getSkuName());
    }

    @Test
    void testCopyNonNull() {
        SkuEntity source = new SkuEntity();
        source.setId(1L);
        source.setSkuName(null); // null值

        SkuDTO target = BeanConverter.copyNonNull(source, SkuDTO.class);

        assertEquals(1L, target.getId());
        assertNull(target.getSkuName());
    }

    @Test
    void testCopyWithNullSource() {
        SkuDTO result = BeanConverter.copy(null, SkuDTO.class);
        assertNull(result);
    }

    // 测试用实体类
    @Data
    static class SkuEntity {
        private Long id;
        private String skuName;
        private Double price;
        private Integer stock;
        private String internalField;
    }

    // 测试用DTO
    @Data
    static class SkuDTO {
        private Long id;
        private String skuName;
        private Double price;
        private Integer stock;
    }
}
```

</details>

### 架构师点评

> **反射性能考虑**:
> - 反射比直接调用慢10-100倍
> - 高频场景建议缓存Field对象
> - 考虑使用`setAccessible(true)`减少安全检查
> - 生产环境推荐使用MapStruct、BeanUtils等成熟框架
>
> **反射安全性**:
> - 可能破坏封装性
> - 需要异常处理
> - 模块化系统(JPMS)可能限制反射访问

---

## 练习2: 动态SQL构建器

### 业务场景
商城后台查询功能需要根据用户输入动态构建查询条件,如动态排序字段、动态筛选字段等。使用反射可以动态获取实体类字段,生成SQL片段。

### 技术要点
- `Class.getDeclaredFields()`获取字段列表
- `Field.getAnnotation()`获取字段注解
- `String`动态拼接SQL
- 字段名映射(驼峰转下划线)

### 思维链

```
实体类: SkuInfo
    ↓
反射获取字段: [id, skuName, price, brandId]
    ↓
字段名转换: [id, sku_name, price, brand_id]
    ↓
注解读取: @TableField("sku_name")
    ↓
生成SQL片段: "id, sku_name, price, brand_id"
```

### 步骤分解

1. 获取实体类的所有字段
2. 读取字段注解获取数据库列名
3. 过滤不需要的字段
4. 拼接SQL片段

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 动态SQL构建器
 * 练习重点: 反射读取注解 + 动态SQL生成
 */
public class DynamicSqlBuilder {

    /**
     * 获取表名
     * @param entityClass 实体类
     * @return 表名
     */
    public static String getTableName(Class<?> entityClass) {
        // 【核心】读取类上的@TableName注解
        TableName tableName = entityClass.getAnnotation(TableName.class);
        if (tableName != null && !tableName.value().isEmpty()) {
            return tableName.value();
        }

        // 默认使用类名转下划线
        return camelToUnderscore(entityClass.getSimpleName());
    }

    /**
     * 获取所有列名(用于SELECT)
     * @param entityClass 实体类
     * @return 列名列表
     */
    public static List<String> getColumnNames(Class<?> entityClass) {
        List<String> columnNames = new ArrayList<>();

        // 【核心】获取所有字段
        Field[] fields = entityClass.getDeclaredFields();

        for (Field field : fields) {
            // 跳过serialVersionUID
            if ("serialVersionUID".equals(field.getName())) {
                continue;
            }

            // 【核心】读取字段注解
            String columnName = getColumnName(field);
            if (columnName != null) {
                columnNames.add(columnName);
            }
        }

        return columnNames;
    }

    /**
     * 获取单个字段的列名
     * @param field 字段
     * @return 列名
     */
    private static String getColumnName(Field field) {
        // 优先读取@TableField注解
        TableField tableField = field.getAnnotation(TableField.class);
        if (tableField != null && !tableField.value().isEmpty()) {
            return tableField.value();
        }

        // 读取@TableId注解
        TableId tableId = field.getAnnotation(TableId.class);
        if (tableId != null && !tableId.value().isEmpty()) {
            return tableId.value();
        }

        // 默认驼峰转下划线
        return camelToUnderscore(field.getName());
    }

    /**
     * 生成SELECT语句
     * @param entityClass 实体类
     * @param excludeFields 排除的字段
     * @return SELECT语句
     */
    public static String buildSelectSql(Class<?> entityClass, String... excludeFields) {
        String tableName = getTableName(entityClass);
        List<String> columnNames = getColumnNames(entityClass);

        // 过滤排除字段
        if (excludeFields != null && excludeFields.length > 0) {
            List<String> excludeList = List.of(excludeFields);
            columnNames = columnNames.stream()
                    .filter(col -> !excludeList.contains(col))
                    .collect(Collectors.toList());
        }

        // 拼接SQL
        return String.format("SELECT %s FROM %s",
                String.join(", ", columnNames), tableName);
    }

    /**
     * 生成INSERT语句
     * @param entity 实体对象
     * @return INSERT语句
     */
    public static String buildInsertSql(Object entity) {
        if (entity == null) {
            throw new IllegalArgumentException("实体对象不能为空");
        }

        Class<?> entityClass = entity.getClass();
        String tableName = getTableName(entityClass);

        List<String> columns = new ArrayList<>();
        List<String> values = new ArrayList<>();

        Field[] fields = entityClass.getDeclaredFields();
        for (Field field : fields) {
            if ("serialVersionUID".equals(field.getName())) {
                continue;
            }

            try {
                field.setAccessible(true);
                Object value = field.get(entity);

                // 只插入非空字段
                if (value != null) {
                    String columnName = getColumnName(field);
                    columns.add(columnName);

                    // 处理不同类型的值
                    if (value instanceof String) {
                        values.add("'" + value + "'");
                    } else {
                        values.add(String.valueOf(value));
                    }
                }
            } catch (IllegalAccessException e) {
                // 忽略无法访问的字段
            }
        }

        return String.format("INSERT INTO %s (%s) VALUES (%s)",
                tableName,
                String.join(", ", columns),
                String.join(", ", values));
    }

    /**
     * 生成UPDATE语句(只更新非空字段)
     * @param entity 实体对象
     * @param id 主键ID
     * @return UPDATE语句
     */
    public static String buildUpdateSql(Object entity, Object id) {
        if (entity == null) {
            throw new IllegalArgumentException("实体对象不能为空");
        }

        Class<?> entityClass = entity.getClass();
        String tableName = getTableName(entityClass);

        List<String> setClauses = new ArrayList<>();
        String idColumn = "id";

        Field[] fields = entityClass.getDeclaredFields();
        for (Field field : fields) {
            if ("serialVersionUID".equals(field.getName())) {
                continue;
            }

            try {
                field.setAccessible(true);
                Object value = field.get(entity);

                // 检查是否为主键
                TableId tableId = field.getAnnotation(TableId.class);
                if (tableId != null) {
                    idColumn = getColumnName(field);
                    continue;
                }

                // 只更新非空字段
                if (value != null) {
                    String columnName = getColumnName(field);
                    String valueStr = (value instanceof String)
                            ? "'" + value + "'"
                            : String.valueOf(value);
                    setClauses.add(columnName + " = " + valueStr);
                }
            } catch (IllegalAccessException e) {
                // 忽略
            }
        }

        return String.format("UPDATE %s SET %s WHERE %s = %s",
                tableName,
                String.join(", ", setClauses),
                idColumn,
                id);
    }

    /**
     * 驼峰转下划线
     */
    private static String camelToUnderscore(String camelCase) {
        if (camelCase == null || camelCase.isEmpty()) {
            return camelCase;
        }

        StringBuilder result = new StringBuilder();
        for (int i = 0; i < camelCase.length(); i++) {
            char ch = camelCase.charAt(i);
            if (Character.isUpperCase(ch)) {
                if (i > 0) {
                    result.append('_');
                }
                result.append(Character.toLowerCase(ch));
            } else {
                result.append(ch);
            }
        }
        return result.toString();
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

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
```

</details>

### 架构师点评

> **注解驱动开发优势**:
> - 配置与代码分离
> - 元数据可被框架读取
> - 减少XML配置
>
> **SQL注入风险**:
> - 本示例用于学习,生产环境请使用PreparedStatement
> - 字符串拼接SQL存在注入风险
> - 推荐使用MyBatis-Plus等安全框架
>
> **反射性能优化**:
> - 缓存Field和Annotation信息
> - 使用`setAccessible(true)`减少安全检查
> - 批量操作时复用反射结果

---

## 练习3: 通用验证框架

### 业务场景
商城系统中需要对请求参数进行验证,如字段非空、长度限制、范围限制等。使用反射可以开发通用的验证框架,通过注解声明验证规则。

### 技术要点
- 自定义注解定义
- `Field.getAnnotation()`获取注解
- 注解参数读取
- 验证逻辑实现

### 思维链

```
DTO对象 + 注解
    ↓
@NotNull(message="不能为空")
@Length(min=1, max=50)
private String userName;
    ↓
反射读取字段和注解
    ↓
执行验证逻辑
    ↓
返回验证结果
```

### 步骤分解

1. 定义验证注解
2. 通过反射获取字段注解
3. 读取注解参数
4. 执行验证逻辑
5. 收集验证结果

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import java.lang.annotation.*;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 通用验证框架
 * 练习重点: 自定义注解 + 反射读取注解 + 验证逻辑
 */
public class ValidationFramework {

    /**
     * 非空验证注解
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface NotNull {
        String message() default "字段不能为空";
    }

    /**
     * 长度验证注解
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface Length {
        int min() default 0;
        int max() default Integer.MAX_VALUE;
        String message() default "字段长度不符合要求";
    }

    /**
     * 范围验证注解
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface Range {
        double min() default Double.MIN_VALUE;
        double max() default Double.MAX_VALUE;
        String message() default "数值不在有效范围内";
    }

    /**
     * 正则验证注解
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface Pattern {
        String regex();
        String message() default "格式不正确";
    }

    /**
     * 验证结果
     */
    public static class ValidationResult {
        private boolean valid;
        private List<String> errors;

        public ValidationResult() {
            this.errors = new ArrayList<>();
            this.valid = true;
        }

        public void addError(String error) {
            this.errors.add(error);
            this.valid = false;
        }

        public boolean isValid() {
            return valid;
        }

        public List<String> getErrors() {
            return errors;
        }
    }

    /**
     * 验证对象
     * @param object 待验证对象
     * @return 验证结果
     */
    public static ValidationResult validate(Object object) {
        ValidationResult result = new ValidationResult();

        if (object == null) {
            result.addError("对象不能为空");
            return result;
        }

        Class<?> clazz = object.getClass();
        Field[] fields = clazz.getDeclaredFields();

        for (Field field : fields) {
            field.setAccessible(true);

            try {
                Object value = field.get(object);

                // 【核心】验证@NotNull
                validateNotNull(field, value, result);

                // 【核心】验证@Length
                validateLength(field, value, result);

                // 【核心】验证@Range
                validateRange(field, value, result);

                // 【核心】验证@Pattern
                validatePattern(field, value, result);

            } catch (IllegalAccessException e) {
                result.addError("无法访问字段: " + field.getName());
            }
        }

        return result;
    }

    /**
     * 验证@NotNull注解
     */
    private static void validateNotNull(Field field, Object value,
                                        ValidationResult result) {
        NotNull notNull = field.getAnnotation(NotNull.class);
        if (notNull != null && value == null) {
            result.addError(field.getName() + ": " + notNull.message());
        }
    }

    /**
     * 验证@Length注解
     */
    private static void validateLength(Field field, Object value,
                                       ValidationResult result) {
        Length length = field.getAnnotation(Length.class);
        if (length != null && value != null && value instanceof String) {
            String strValue = (String) value;
            if (strValue.length() < length.min() || strValue.length() > length.max()) {
                result.addError(field.getName() + ": " + length.message());
            }
        }
    }

    /**
     * 验证@Range注解
     */
    private static void validateRange(Field field, Object value,
                                      ValidationResult result) {
        Range range = field.getAnnotation(Range.class);
        if (range != null && value != null && value instanceof Number) {
            double numValue = ((Number) value).doubleValue();
            if (numValue < range.min() || numValue > range.max()) {
                result.addError(field.getName() + ": " + range.message());
            }
        }
    }

    /**
     * 验证@Pattern注解
     */
    private static void validatePattern(Field field, Object value,
                                        ValidationResult result) {
        Pattern pattern = field.getAnnotation(Pattern.class);
        if (pattern != null && value != null && value instanceof String) {
            String strValue = (String) value;
            if (!strValue.matches(pattern.regex())) {
                result.addError(field.getName() + ": " + pattern.message());
            }
        }
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import lombok.Data;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ValidationFrameworkTest {

    @Test
    void testValidateNotNull() {
        TestDTO dto = new TestDTO();
        dto.setUserName(null); // 违反@NotNull

        ValidationFramework.ValidationResult result =
            ValidationFramework.validate(dto);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("不能为空")));
    }

    @Test
    void testValidateLength() {
        TestDTO dto = new TestDTO();
        dto.setUserName("ab"); // 长度小于3
        dto.setEmail("test@example.com");

        ValidationFramework.ValidationResult result =
            ValidationFramework.validate(dto);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("长度")));
    }

    @Test
    void testValidateRange() {
        TestDTO dto = new TestDTO();
        dto.setUserName("张三");
        dto.setAge(200); // 超出范围
        dto.setEmail("test@example.com");

        ValidationFramework.ValidationResult result =
            ValidationFramework.validate(dto);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("范围")));
    }

    @Test
    void testValidatePattern() {
        TestDTO dto = new TestDTO();
        dto.setUserName("张三");
        dto.setEmail("invalid-email"); // 不符合邮箱格式
        dto.setAge(25);

        ValidationFramework.ValidationResult result =
            ValidationFramework.validate(dto);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("格式")));
    }

    @Test
    void testValidateSuccess() {
        TestDTO dto = new TestDTO();
        dto.setUserName("张三");
        dto.setAge(25);
        dto.setEmail("test@example.com");

        ValidationFramework.ValidationResult result =
            ValidationFramework.validate(dto);

        assertTrue(result.isValid());
        assertEquals(0, result.getErrors().size());
    }

    @Test
    void testValidateNullObject() {
        ValidationFramework.ValidationResult result =
            ValidationFramework.validate(null);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("对象不能为空")));
    }

    // 测试用DTO
    @Data
    static class TestDTO {
        @ValidationFramework.NotNull(message = "用户名不能为空")
        @ValidationFramework.Length(min = 3, max = 20, message = "用户名长度应为3-20")
        private String userName;

        @ValidationFramework.Range(min = 0, max = 150, message = "年龄应在0-150之间")
        private Integer age;

        @ValidationFramework.Pattern(regex = "^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$",
                                     message = "邮箱格式不正确")
        private String email;
    }
}
```

</details>

### 架构师点评

> **验证框架设计模式**:
> - **注解驱动**: 声明式验证,代码简洁
> - **责任链模式**: 多个验证器链式处理
> - **组合模式**: 一个字段可有多个验证注解
>
> **生产环境建议**:
> - 使用JSR-303(Bean Validation)标准
> - 推荐Hibernate Validator实现
> - 支持国际化错误消息
> - 添加分组验证功能
>
> **性能优化**:
> - 缓存验证注解信息
> - 避免重复解析注解
> - 并行验证多个字段

---

## 练习4: 动态代理实现数据权限

### 业务场景
商城后台需要对数据访问进行权限控制,如:
- 只能查看自己创建的商品
- 只能查看自己部门的数据
- 敏感字段自动脱敏

使用动态代理可以在不修改业务代码的情况下,实现通用的权限控制。

### 技术要点
- `Proxy.newProxyInstance()`创建代理
- `InvocationHandler`接口实现
- 方法拦截与增强
- 反射调用原方法

### 思维链

```
原始Service方法调用
    ↓
代理对象拦截
    ↓
权限校验(前置处理)
    ↓
执行原方法
    ↓
数据脱敏(后置处理)
    ↓
返回处理后的结果
```

### 步骤分解

1. 定义`InvocationHandler`实现类
2. 在`invoke`方法中添加权限校验
3. 反射调用原方法
4. 对返回结果进行脱敏处理
5. 创建代理对象

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

/**
 * 数据权限代理
 * 练习重点: 动态代理 + 方法拦截 + 权限控制
 */
public class DataPermissionProxy implements InvocationHandler {

    private Object target; // 被代理对象
    private String currentUser; // 当前用户

    public DataPermissionProxy(Object target, String currentUser) {
        this.target = target;
        this.currentUser = currentUser;
    }

    /**
     * 创建代理对象
     */
    @SuppressWarnings("unchecked")
    public static <T> T createProxy(T target, String currentUser) {
        return (T) Proxy.newProxyInstance(
            target.getClass().getClassLoader(),
            target.getClass().getInterfaces(),
            new DataPermissionProxy(target, currentUser)
        );
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        // 【步骤1】前置处理:权限校验
        checkPermission(method);

        // 【步骤2】执行原方法
        Object result = method.invoke(target, args);

        // 【步骤3】后置处理:数据脱敏
        result = desensitizeData(result);

        return result;
    }

    /**
     * 权限校验
     */
    private void checkPermission(Method method) {
        // 检查方法上的权限注解
        PermissionRequired permission = method.getAnnotation(PermissionRequired.class);

        if (permission != null) {
            String requiredRole = permission.role();

            // 模拟权限校验逻辑
            if (!hasPermission(currentUser, requiredRole)) {
                throw new SecurityException(
                    "用户[" + currentUser + "]没有[" + requiredRole + "]权限"
                );
            }
        }
    }

    /**
     * 模拟权限检查
     */
    private boolean hasPermission(String user, String role) {
        // 实际项目中从数据库或缓存查询用户权限
        // 这里简化为: admin用户拥有所有权限
        return "admin".equals(user) || "user".equals(role);
    }

    /**
     * 数据脱敏
     */
    private Object desensitizeData(Object data) {
        if (data == null) {
            return null;
        }

        // 如果是列表,处理每个元素
        if (data instanceof List) {
            List<?> list = (List<?>) data;
            for (Object item : list) {
                desensitizeObject(item);
            }
        } else {
            desensitizeObject(data);
        }

        return data;
    }

    /**
     * 对象脱敏处理
     */
    private void desensitizeObject(Object obj) {
        if (obj == null) {
            return;
        }

        Class<?> clazz = obj.getClass();

        // 遍历所有字段
        for (Field field : getAllFields(clazz)) {
            field.setAccessible(true);

            try {
                // 检查脱敏注解
                Desensitize desensitize = field.getAnnotation(Desensitize.class);
                if (desensitize != null) {
                    Object value = field.get(obj);
                    if (value instanceof String) {
                        String maskedValue = maskString(
                            (String) value,
                            desensitize.type()
                        );
                        field.set(obj, maskedValue);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * 获取类所有字段(包括父类)
     */
    private List<Field> getAllFields(Class<?> clazz) {
        List<Field> fields = new java.util.ArrayList<>();
        while (clazz != null && clazz != Object.class) {
            for (Field field : clazz.getDeclaredFields()) {
                fields.add(field);
            }
            clazz = clazz.getSuperclass();
        }
        return fields;
    }

    /**
     * 字符串脱敏
     */
    private String maskString(String value, DesensitizeType type) {
        if (value == null || value.isEmpty()) {
            return value;
        }

        switch (type) {
            case PHONE:
                // 手机号: 138****1234
                if (value.length() >= 7) {
                    return value.substring(0, 3) + "****" +
                           value.substring(value.length() - 4);
                }
                break;

            case EMAIL:
                // 邮箱: t***@example.com
                int atIndex = value.indexOf('@');
                if (atIndex > 1) {
                    return value.charAt(0) + "***" + value.substring(atIndex);
                }
                break;

            case ID_CARD:
                // 身份证: 110***********1234
                if (value.length() >= 15) {
                    return value.substring(0, 3) + "***********" +
                           value.substring(value.length() - 4);
                }
                break;

            case NAME:
                // 姓名: 张**
                if (value.length() > 1) {
                    return value.charAt(0) + "**";
                }
                break;

            default:
                return value;
        }

        return value;
    }

    /**
     * 权限注解
     */
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
    public @interface PermissionRequired {
        String role() default "user";
    }

    /**
     * 脱敏注解
     */
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @java.lang.annotation.Target(java.lang.annotation.ElementType.FIELD)
    public @interface Desensitize {
        DesensitizeType type();
    }

    /**
     * 脱敏类型
     */
    public enum DesensitizeType {
        PHONE,      // 手机号
        EMAIL,      // 邮箱
        ID_CARD,    // 身份证
        NAME,       // 姓名
        BANK_CARD   // 银行卡
    }

    /**
     * Field导入
     */
    private static class Field extends java.lang.reflect.Field {
        protected Field() {
            super(null, null, null, 0, 0, null, null);
        }

        // 代理方法,实际使用java.lang.reflect.Field
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import lombok.Data;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DataPermissionProxyTest {

    @Test
    void testPermissionCheck() {
        // 创建原始服务
        UserServiceImpl userService = new UserServiceImpl();

        // 创建代理(admin用户)
        UserService proxy = DataPermissionProxy.createProxy(userService, "admin");

        // 调用需要权限的方法
        String result = proxy.deleteUser(1L);
        assertEquals("删除用户成功: 1", result);
    }

    @Test
    void testPermissionDenied() {
        UserServiceImpl userService = new UserServiceImpl();
        UserService proxy = DataPermissionProxy.createProxy(userService, "guest");

        // 调用需要admin权限的方法,应该抛出异常
        assertThrows(SecurityException.class, () -> {
            proxy.deleteUser(1L);
        });
    }

    @Test
    void testDesensitization() {
        UserServiceImpl userService = new UserServiceImpl();
        UserService proxy = DataPermissionProxy.createProxy(userService, "admin");

        // 调用返回用户信息的方法
        UserDTO user = proxy.getUser(1L);

        // 验证脱敏效果
        assertEquals("张**", user.getName());
        assertEquals("138****1234", user.getPhone());
        assertEquals("t***@example.com", user.getEmail());
    }

    // 测试接口
    interface UserService {
        UserDTO getUser(Long id);
        String deleteUser(Long id);
    }

    // 测试实现类
    static class UserServiceImpl implements UserService {

        @Override
        public UserDTO getUser(Long id) {
            UserDTO user = new UserDTO();
            user.setId(id);
            user.setName("张三");
            user.setPhone("13812345678");
            user.setEmail("test@example.com");
            return user;
        }

        @Override
        @DataPermissionProxy.PermissionRequired(role = "admin")
        public String deleteUser(Long id) {
            return "删除用户成功: " + id;
        }
    }

    // 测试DTO
    @Data
    static class UserDTO {
        private Long id;

        @DataPermissionProxy.Desensitize(type = DataPermissionProxy.DesensitizeType.NAME)
        private String name;

        @DataPermissionProxy.Desensitize(type = DataPermissionProxy.DesensitizeType.PHONE)
        private String phone;

        @DataPermissionProxy.Desensitize(type = DataPermissionProxy.DesensitizeType.EMAIL)
        private String email;
    }
}
```

</details>

### 架构师点评

> **动态代理应用场景**:
> - AOP面向切面编程
> - 事务管理
> - 权限控制
> - 日志记录
> - 性能监控
> - 缓存
>
> **JDK动态代理 vs CGLIB**:
> - JDK: 基于接口,只能代理接口方法
> - CGLIB: 基于继承,可以代理类方法
> - Spring AOP: 自动选择代理方式
>
> **生产环境建议**:
> - 使用Spring AOP框架
> - 使用Shiro/Spring Security权限框架
> - 性能敏感场景考虑编译时增强

---

## 练习5: 泛型类型解析

### 业务场景
开发通用Dao或Service时,需要获取泛型参数的实际类型,如`BaseDao<User>`中的`User`类型。这在ORM框架中非常常见。

### 技术要点
- `Class.getGenericSuperclass()`获取泛型父类
- `ParameterizedType`接口
- `Type`体系结构
- 泛型擦除与保留

### 思维链

```
class UserDao extends BaseDao<User>
    ↓
getGenericSuperclass(): BaseDao<User>
    ↓
ParameterizedType: 参数化类型
    ↓
getActualTypeArguments(): [User.class]
    ↓
获取User类型,用于反射操作
```

### 步骤分解

1. 获取类的泛型父类
2. 判断是否为参数化类型
3. 获取泛型参数列表
4. 提取实际类型

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.HashMap;
import java.util.Map;

/**
 * 泛型类型解析器
 * 练习重点: Type体系 + ParameterizedType + 泛型参数获取
 */
public class GenericTypeResolver {

    /**
     * 获取父类的泛型参数类型
     * @param clazz 子类
     * @param index 泛型参数索引
     * @return 泛型参数的实际类型
     */
    public static Class<?> getSuperClassGenericType(Class<?> clazz, int index) {
        // 【步骤1】获取泛型父类类型
        Type genericSuperclass = clazz.getGenericSuperclass();

        // 【步骤2】判断是否为参数化类型
        if (!(genericSuperclass instanceof ParameterizedType)) {
            return Object.class;
        }

        // 【步骤3】获取泛型参数列表
        ParameterizedType parameterizedType = (ParameterizedType) genericSuperclass;
        Type[] actualTypeArguments = parameterizedType.getActualTypeArguments();

        // 【步骤4】获取指定索引的泛型参数
        if (index >= actualTypeArguments.length || index < 0) {
            return Object.class;
        }

        Type typeArgument = actualTypeArguments[index];

        // 【步骤5】转换为Class对象
        if (typeArgument instanceof Class) {
            return (Class<?>) typeArgument;
        }

        // 如果是类型变量,返回Object
        if (typeArgument instanceof TypeVariable) {
            return Object.class;
        }

        return Object.class;
    }

    /**
     * 获取父类的第一个泛型参数类型
     */
    public static Class<?> getSuperClassGenericType(Class<?> clazz) {
        return getSuperClassGenericType(clazz, 0);
    }

    /**
     * 获取接口的泛型参数类型
     * @param clazz 实现类
     * @param interfaceClass 接口类
     * @param index 泛型参数索引
     * @return 泛型参数的实际类型
     */
    public static Class<?> getInterfaceGenericType(Class<?> clazz,
                                                   Class<?> interfaceClass,
                                                   int index) {
        // 【步骤1】获取所有实现的接口
        Type[] genericInterfaces = clazz.getGenericInterfaces();

        // 【步骤2】查找目标接口
        for (Type genericInterface : genericInterfaces) {
            if (genericInterface instanceof ParameterizedType) {
                ParameterizedType parameterizedType = (ParameterizedType) genericInterface;
                Type rawType = parameterizedType.getRawType();

                if (rawType.equals(interfaceClass)) {
                    Type[] actualTypeArguments = parameterizedType.getActualTypeArguments();

                    if (index >= 0 && index < actualTypeArguments.length) {
                        Type typeArgument = actualTypeArguments[index];
                        if (typeArgument instanceof Class) {
                            return (Class<?>) typeArgument;
                        }
                    }
                }
            }
        }

        return Object.class;
    }

    /**
     * 解析方法返回值的泛型类型
     * @param method 方法
     * @return 泛型类型Map
     */
    public static Map<String, Class<?>> resolveMethodReturnTypeGeneric(MethodInfo method) {
        Map<String, Class<?>> result = new HashMap<>();

        Type genericReturnType = method.getGenericReturnType();

        if (genericReturnType instanceof ParameterizedType) {
            ParameterizedType parameterizedType = (ParameterizedType) genericReturnType;
            Type[] typeArguments = parameterizedType.getActualTypeArguments();

            for (int i = 0; i < typeArguments.length; i++) {
                Type typeArg = typeArguments[i];
                if (typeArg instanceof Class) {
                    result.put("T" + i, (Class<?>) typeArg);
                }
            }
        }

        return result;
    }

    /**
     * 检查类型是否为参数化类型
     */
    public static boolean isParameterizedType(Type type) {
        return type instanceof ParameterizedType;
    }

    /**
     * 获取参数化类型的原始类型
     */
    public static Class<?> getRawType(Type type) {
        if (type instanceof Class) {
            return (Class<?>) type;
        }

        if (type instanceof ParameterizedType) {
            ParameterizedType parameterizedType = (ParameterizedType) type;
            Type rawType = parameterizedType.getRawType();
            if (rawType instanceof Class) {
                return (Class<?>) rawType;
            }
        }

        return Object.class;
    }

    /**
     * 方法信息(简化版)
     */
    public static class MethodInfo {
        private Type genericReturnType;

        public Type getGenericReturnType() {
            return genericReturnType;
        }

        public void setGenericReturnType(Type genericReturnType) {
            this.genericReturnType = genericReturnType;
        }
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.reflection;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GenericTypeResolverTest {

    @Test
    void testGetSuperClassGenericType() {
        // UserDao extends BaseDao<User>
        Class<?> genericType = GenericTypeResolver.getSuperClassGenericType(UserDao.class);

        assertEquals(User.class, genericType);
    }

    @Test
    void testGetSuperClassGenericTypeWithIndex() {
        // ProductDao extends BaseDao<Product, Long>
        Class<?> entityType = GenericTypeResolver.getSuperClassGenericType(
            ProductDao.class, 0);
        Class<?> idType = GenericTypeResolver.getSuperClassGenericType(
            ProductDao.class, 1);

        assertEquals(Product.class, entityType);
        assertEquals(Long.class, idType);
    }

    @Test
    void testGetInterfaceGenericType() {
        // UserServiceImpl implements UserService<User>
        Class<?> genericType = GenericTypeResolver.getInterfaceGenericType(
            UserServiceImpl.class, UserService.class, 0);

        assertEquals(User.class, genericType);
    }

    @Test
    void testIsParameterizedType() {
        // List<String>是参数化类型
        assertTrue(GenericTypeResolver.isParameterizedType(
            new TypeReference<List<String>>() {}.getType()
        ));

        // String不是参数化类型
        assertFalse(GenericTypeResolver.isParameterizedType(String.class));
    }

    @Test
    void testGetRawType() {
        // List<String>的原始类型是List
        Class<?> rawType = GenericTypeResolver.getRawType(
            new TypeReference<List<String>>() {}.getType()
        );

        assertEquals(List.class, rawType);
    }

    // 测试用类
    static class BaseDao<T> {
        protected Class<T> entityClass;

        @SuppressWarnings("unchecked")
        public BaseDao() {
            this.entityClass = (Class<T>) GenericTypeResolver.getSuperClassGenericType(
                this.getClass()
            );
        }
    }

    static class UserDao extends BaseDao<User> {
    }

    static class BaseDao2<T, ID> {
    }

    static class ProductDao extends BaseDao2<Product, Long> {
    }

    interface UserService<T> {
    }

    static class UserServiceImpl implements UserService<User> {
    }

    static class User {
        private Long id;
        private String name;
    }

    static class Product {
        private Long id;
        private String name;
    }

    /**
     * 类型引用工具类,用于获取泛型类型
     */
    static abstract class TypeReference<T> {
        private final Type type;

        protected TypeReference() {
            Type superClass = getClass().getGenericSuperclass();
            if (superClass instanceof ParameterizedType) {
                this.type = ((ParameterizedType) superClass).getActualTypeArguments()[0];
            } else {
                throw new RuntimeException("Missing type parameter");
            }
        }

        public Type getType() {
            return type;
        }
    }
}
```

</details>

### 架构师点评

> **Type体系结构**:
> - `Class`: 原始类型,如String、List
> - `ParameterizedType`: 参数化类型,如List<String>
> - `TypeVariable`: 类型变量,如T、E
> - `GenericArrayType`: 泛型数组类型
> - `WildcardType`: 通配符类型,如? extends Number
>
> **泛型擦除**:
> - Java泛型在编译时擦除
> - 运行时无法直接获取泛型参数类型
> - 通过继承保留泛型信息
> - Spring等框架广泛使用此技术
>
> **实际应用**:
> - MyBatis-Plus的BaseMapper
> - Spring Data JPA的Repository
> - Hibernate的GenericDao
> - 通用Service基类

---

## 总结

本章节通过5个实战练习,深入讲解了Java反射机制在商城项目中的应用:

| 练习 | 核心技术 | 业务场景 | 难度 |
|------|---------|---------|------|
| 1. DTO转换器 | Field操作 | 对象转换 | ⭐⭐ |
| 2. SQL构建器 | 注解读取 | 动态SQL | ⭐⭐⭐ |
| 3. 验证框架 | 自定义注解 | 参数校验 | ⭐⭐⭐ |
| 4. 数据权限代理 | 动态代理 | AOP权限 | ⭐⭐⭐⭐ |
| 5. 泛型解析 | Type体系 | 泛型获取 | ⭐⭐⭐⭐ |

### 核心API速查表

```java
// ==================== Class操作 ====================
Class.forName("类全名")         // 加载类
clazz.newInstance()            // 创建实例
clazz.getDeclaredFields()      // 获取所有字段
clazz.getDeclaredMethods()     // 获取所有方法
clazz.getAnnotation(注解.class) // 获取类注解

// ==================== Field操作 ====================
field.setAccessible(true)      // 打破封装
field.get(obj)                 // 获取字段值
field.set(obj, value)          // 设置字段值
field.getAnnotation(注解.class) // 获取字段注解

// ==================== Method操作 ====================
method.setAccessible(true)     // 打破封装
method.invoke(obj, args)       // 调用方法
method.getAnnotation(注解.class) // 获取方法注解

// ==================== 动态代理 ====================
Proxy.newProxyInstance(loader, interfaces, handler)
InvocationHandler.invoke(proxy, method, args)

// ==================== 泛型操作 ====================
clazz.getGenericSuperclass()   // 获取泛型父类
ParameterizedType              // 参数化类型
getActualTypeArguments()       // 获取泛型参数
```

### 进阶学习路径

1. **类加载机制**: 学习ClassLoader、双亲委派模型
2. **字节码操作**: 学习ASM、Javassist、ByteBuddy
3. **AOP框架**: 学习Spring AOP、AspectJ
4. **模块化系统**: 学习JPMS对反射的限制
