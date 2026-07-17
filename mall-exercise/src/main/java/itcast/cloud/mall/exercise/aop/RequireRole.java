package itcast.cloud.mall.exercise.aop;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 角色注解
 * @author Yjson
 * @date 2026/6/19 16:29
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RequireRole {
    String[] value() default {};    // 所需角色

    Logical logical() default Logical.OR;

    enum Logical {
        AND, OR
    }
}
