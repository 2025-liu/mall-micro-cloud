package itcast.cloud.mall.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.HashMap;

/**
 * 库存恢复请求参数
 * <p>
 * 请求体格式：JSON 对象，Key=商品SKU_ID，Value=恢复数量
 * 示例：{"10001": 2, "10002": 1}
 * </p>
 *
 * @author Claude
 * @since 2026-08-18
 */
@Schema(description = "库存恢复请求参数，Key=商品SKU_ID，Value=恢复数量，示例：{\"10001\": 2, \"10002\": 1}")
public class RestoreStockDTO extends HashMap<Long, Integer> {
}