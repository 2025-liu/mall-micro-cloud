package itcast.cloud.mall.exercise.redis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 商品缓存服务单元测试
 * @author Yjson
 * @date 2026/6/21 11:00
 */
@ExtendWith(MockitoExtension.class)
class ProductCacheServiceImplTest {
    @Mock
    private ProductMapper productMapper;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    @InjectMocks
    private ProductCacheServiceImpl productService;

    private Product testProduct;

    @BeforeEach
    void setUp() {
        testProduct = Product.builder()
                .id(1L)
                .name("测试商品")
                .price(new BigDecimal("99.99"))
                .stock(100)
                .status(1)
                .createTime(LocalDateTime.now())
                .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    @DisplayName("缓存命中场景")
    void testCacheHit() {
        // Given
        when(valueOperations.get(anyString())).thenReturn(testProduct);

        // When
        Product result = productService.getProductByIdManual(1L);

        // Then
        assertNotNull(result);
        assertEquals("测试商品", result.getName());
        verify(productMapper, never()).selectById(any()); // 未查库
    }

    @Test
    @DisplayName("缓存未命中场景")
    void testCacheMiss() {
        // Given
        when(valueOperations.get(anyString())).thenReturn(null);
        when(valueOperations.setIfAbsent(anyString(), any(), anyLong(), any()))
                .thenReturn(true);
        when(productMapper.selectById(1L)).thenReturn(testProduct);

        // When
        Product result = productService.getProductByIdManual(1L);

        // Then
        assertNotNull(result);
        assertEquals("测试商品", result.getName());
        verify(productMapper, times(1)).selectById(1L); // 查库一次
        verify(valueOperations, times(1)).set(anyString(), any(), anyLong(), any());
    }

    @Test
    @DisplayName("并发获取锁失败重试")
    void testLockAcquisitionFailed() {
        // Given
        when(valueOperations.get(anyString()))
                .thenReturn(null)           // 第一次未命中
                .thenReturn(testProduct);   // 重试时命中
        when(valueOperations.setIfAbsent(anyString(), any(), anyLong(), any()))
                .thenReturn(false);         // 获取锁失败

        // When
        Product result = productService.getProductByIdManual(1L);

        // Then
        assertNotNull(result);
        assertEquals("测试商品", result.getName());
    }
}