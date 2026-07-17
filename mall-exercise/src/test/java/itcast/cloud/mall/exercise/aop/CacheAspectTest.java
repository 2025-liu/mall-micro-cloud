package itcast.cloud.mall.exercise.aop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/19 15:54
 */
@SpringBootTest
class CacheAspectTest {

    @Autowired
    private CacheTestService testService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void testCacheHit() {
        // 第一次调用,缓存未命中
        String result1 = testService.getCategoryName(1);
        assertEquals("电子产品", result1);

        // 第二次调用,缓存命中
        String result2 = testService.getCategoryName(1);
        assertEquals("电子产品", result2);

        // 验证缓存存在
        String cacheKey = "mall:cache:category:CacheTestService.getCategoryName:1";
        String cacheValue = redisTemplate.opsForValue().get(cacheKey);
        assertNotNull(cacheValue);
    }

    @Test
    void testCacheEvict() {
        // 先缓存
        testService.getCategoryName(1);

        // 更新数据,清除缓存
        testService.updateCategory(1, "新分类名");

        // 验证缓存已清除
        String cacheKey = "mall:cache:category:CacheTestService.getCategoryName:1";
        String cacheValue = redisTemplate.opsForValue().get(cacheKey);
        assertNull(cacheValue);
    }
}