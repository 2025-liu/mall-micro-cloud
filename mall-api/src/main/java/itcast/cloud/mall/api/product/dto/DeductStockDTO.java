package itcast.cloud.mall.api.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.HashMap;

/**
 * 库存扣减请求参数
 * <p>
 * 请求体格式：JSON 对象，Key=商品SKU_ID，Value=扣减数量
 * 示例：{"10001": 1, "10002": 2}
 * </p>
 *
 * @author Yjson
 * @since 2026-07-28
 */
@Schema(description = "库存扣减请求参数，Key=商品SKU_ID，Value=扣减数量，示例：{\"10001\": 1, \"10002\": 2}")
public class DeductStockDTO extends HashMap<Long, Integer> {
}