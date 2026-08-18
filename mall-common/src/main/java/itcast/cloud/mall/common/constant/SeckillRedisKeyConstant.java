package itcast.cloud.mall.common.constant;

public final class SeckillRedisKeyConstant {
    public static final String STOCK_PREFIX = "seckill:stock:";
    public static final String LOCK_STOCK_PREFIX = "seckill:lock:stock:";
    public static final String IDEMPOTENT_STOCK_PREFIX = "que:lock:stock:";

    public static String stockKey(Integer activityId, Long skuId) {
        return STOCK_PREFIX + activityId + ":" + skuId;
    }
    public static String stockLockKey(Integer activityId, Long skuId) {
        return LOCK_STOCK_PREFIX + activityId + ":" + skuId;
    }
}