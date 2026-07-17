package itcast.cloud.mall.exercise.aop;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@interface OperationLog {
    String value() default "";        // 操作描述
    String module() default "系统";   // 所属模块
}