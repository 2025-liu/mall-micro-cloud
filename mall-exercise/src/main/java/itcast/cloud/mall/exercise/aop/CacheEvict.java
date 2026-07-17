package itcast.cloud.mall.exercise.aop;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 缓存清除注解 - 标记方法执行后清除缓存
 * @author Yjson
 * @date 2026/6/19 15:13
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface CacheEvict {

    /**
     * 缓存模块名(用于构建key前缀)
     */
    String value() default "";

    /**
     * 要清除的缓存key前缀, 为空则清除所有
     */
    String key() default "";

    /**
     * 是否清除所有缓存
     */
    boolean allEntries() default false;
}