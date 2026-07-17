package itcast.cloud.mall.exercise.reflection;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 *
 * 通用验证框架
 * 练习重点: 自定义注解 + 反射读取注解 + 验证逻辑
 * @author Yjson
 * @date 2026/6/17 21:12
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
    public @interface Pattern  {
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
            if(strValue.length()<length.min() || strValue.length()>length.max()) {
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
