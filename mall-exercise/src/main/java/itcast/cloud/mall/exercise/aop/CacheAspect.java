package itcast.cloud.mall.exercise.aop;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 自定义缓存切面
 * 练习重点: 缓存操作 + Key生成 + 过期时间
 * @author Yjson
 * @date 2026/6/19 15:11
 */
@Slf4j
@Aspect
@Component
public class CacheAspect {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 缓存前缀
     */
    private static final String CACHE_PREFIX = "mall:cache:";

    /**
     * 环绕通知: 缓存处理
     */
    @Around("@annotation(cacheable)")
    public Object cache(ProceedingJoinPoint joinPoint, Cacheable cacheable) throws Throwable {
        // 【步骤1】生成缓存Key
        String cacheKey = generateCacheKey(joinPoint,cacheable);

        // 【步骤2】尝试从缓存获取
        String cacheValue = redisTemplate.opsForValue().get(cacheKey);

        if(cacheValue != null){
            log.debug("缓存命中：{}",cacheKey);

            // 【步骤3】缓存命中,反序列化返回
            MethodSignature signature = (MethodSignature ) joinPoint.getSignature();
            Class<?> returnType = signature.getReturnType();

            return objectMapper.readValue(cacheValue,returnType);
        }


        log.debug("缓存未命中: {}", cacheKey);

        // 【步骤4】缓存未命中,执行方法
        Object result = joinPoint.proceed();

        if(result != null){
            // 【步骤5】将结果存入缓存
            String jsonValue = objectMapper.writeValueAsString(result);

            if(cacheable.expire() > 0){
                redisTemplate.opsForValue().set(
                        cacheKey,
                        jsonValue,
                        cacheable.expire(),
                        cacheable.timeUnit()
                );
            }else{
                redisTemplate.opsForValue().set(cacheKey,jsonValue);
            }

            log.debug("缓存写入：{}",cacheKey);
        }

        return result;
    }

    /**
     * 清除缓存
     */
    @Around("@annotation(cacheEvict)")
    public Object evictCache(ProceedingJoinPoint joinPoint, CacheEvict cacheEvict) throws Throwable {
        // 【步骤1】生成缓存Key
        String cacheKey = generateCacheKey(joinPoint,cacheEvict);

        // 【步骤2】执行方法
        Object result = joinPoint.proceed();

        // 【步骤3】清除缓存
        if(cacheEvict.allEntries()){
            // 清除所有匹配的缓存
            redisTemplate.delete(redisTemplate.keys(cacheKey + "*"));
            log.debug("清除所有缓存: {}", cacheKey);
        }else{
            // 清除指定前缀的所有缓存
            redisTemplate.delete(redisTemplate.keys(cacheKey + "*"));
            log.debug("清除缓存: {}", cacheKey);
        }

        return result;
    }

    /**
     * 生成缓存Key
     */
    private String generateCacheKey(ProceedingJoinPoint joinPoint, Cacheable cacheable) {
        StringBuilder keyBuilder = new StringBuilder(CACHE_PREFIX);

        // 添加模块名
        keyBuilder.append(cacheable.value()).append(":");

        // 添加类名和方法名
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = signature.getName();
        keyBuilder.append(className).append(".").append(methodName);

        // 添加参数
        Object[] args = joinPoint.getArgs();
        if(args != null && args.length > 0){
            keyBuilder.append(":");
            for(Object arg : args){
                keyBuilder.append(arg != null ? arg.toString() : "null");
            }
        }

        return keyBuilder.toString();
    }

    /**
     * 重载方法
     */
    private String generateCacheKey(ProceedingJoinPoint joinPoint, CacheEvict cacheEvict) {
        StringBuilder keyBuilder = new StringBuilder(CACHE_PREFIX);
        keyBuilder.append(cacheEvict.value()).append(":");
        return keyBuilder.toString();
    }
}
