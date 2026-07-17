package itcast.cloud.mall.exercise.aop;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 权限注解
 * @author Yjson
 * @date 2026/6/19 16:26
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RequirePermission {
    String[] value() default {}; // 所需权限

    Logical logical() default Logical.OR; // 逻辑关系

    enum Logical {
        AND,    // 必须全部拥有
        OR      // 拥有任意一个即可
    }
}
