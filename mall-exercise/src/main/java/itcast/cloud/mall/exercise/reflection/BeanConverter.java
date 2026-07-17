package itcast.cloud.mall.exercise.reflection;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;


/**
 * 通用DTO转换器
 * 练习重点: 反射获取字段 + 字段值复制
 * @author Yjson
 * @date 2026/6/17 15:41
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
        if(source == null){
            return null;
        }

        try {
            // 【步骤1】创建目标对象实例
            T target = targetClass.getDeclaredConstructor().newInstance();

            // 【步骤2】获取源对象的所有字段
            Class<?> sourceClass = source.getClass();
            Field[] sourceFields  =sourceClass.getDeclaredFields();


            // 【步骤3】遍历字段并复制
            for (Field sourceField  : sourceFields ) {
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
                    if(value != null && isTypeCompatible(sourceField.getType(),
                            targetField.getType())){
                        // 设置到目标对象
                        targetField.set(target,value);
                    }
                } catch (NoSuchFieldException e) {
                    // 目标类没有该字段，跳过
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
        if(sourceList == null){
            return null;
        }

        List<T> targetList = new ArrayList<T>();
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
        if(source == null){
            return null;
        }

        try {
            T target = targetClass.getDeclaredConstructor().newInstance();

            Field[] sourceFields = targetClass.getDeclaredFields();
            for (Field sourceField : sourceFields ) {
                sourceField.setAccessible(true);
                String fieldName = sourceField.getName();

                try {
                    Field targetField = targetClass.getDeclaredField(fieldName);
                    targetField.setAccessible(true);

                    Object value = sourceField.get(source);

                    // 【关键】只复制非空值
                    if(value == null){
                        targetField.set(targetClass,value);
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
