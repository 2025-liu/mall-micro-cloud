package itcast.cloud.mall.exercise.reflection;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * @author Yjson
 * @date 2026/6/17 20:12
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
        if(tableName !=null && !tableName.value().isEmpty()){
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
            if("serialVersionUID".equals(field.getName())){
                continue;
            }

            // 【核心】读取字段注解
            String columnName = getColumnName(field);
            if(columnName != null && !columnName.isEmpty()){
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
        if(tableField != null && !tableField.value().isEmpty()){
            return tableField.value();
        }

        // 读取@TableId注解
        TableId tableId = field.getAnnotation(TableId.class);
        if(tableId != null && !tableId.value().isEmpty()){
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
            if("serialVersionUID".equals(field.getName())){
                continue;
            }

            try {
                field.setAccessible(true);
                Object value = field.get(entity);

                // 只插入非空字段
                if(value != null){
                    String columnName = getColumnName(field);
                    columns.add(columnName);

                    // 处理不同类型的值
                    if(value instanceof String){
                        values.add("'" + value + "'");
                    }else{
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

        List<String> setClauses  = new ArrayList<>();
        String idColumn = "id";

        Field[] fields = entityClass.getDeclaredFields();
        for (Field field : fields) {
            if("serialVersionUID".equals(field.getName())){
                continue;
            }

            try {
                field.setAccessible(true);
                Object value = field.get(entity);

                // 检查是否为主键
                TableId tableId = field.getAnnotation(TableId.class);
                if(tableId != null){
                    idColumn = getColumnName(field);
                    continue;
                }

                // 只更新非空字段
                if(value != null){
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
    static String camelToUnderscore(String camelCase) {
        if(camelCase == null || camelCase.isEmpty()){
            return camelCase;
        }

        StringBuilder result = new StringBuilder();
        for (int i = 0; i < camelCase.length(); i++) {
            char ch = camelCase.charAt(i);
            if (Character.isUpperCase(ch)) {
                if(i>0){
                    result.append("_");
                }
                result.append(Character.toLowerCase(ch));
            }else{
                result.append(ch);
            }
        }
        return result.toString();
    }
}
