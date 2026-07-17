package itcast.cloud.mall.exercise.aop;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * 缓存注解 - 标记方法结果需要缓存
 * @author Yjson
 * @date 2026/6/19 15:15
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Cacheable {

    /**
     * 缓存模块名(用于构建key前缀)
     */
    String value() default "";

    /**
     * 缓存key的前缀
     */
    String key() default "";

    /**
     * 缓存过期时间, -1表示永不过期
     */
    long expire() default -1;

    /**
     * 缓存过期单位, 默认秒
     */
    TimeUnit timeUnit() default TimeUnit.SECONDS;
}