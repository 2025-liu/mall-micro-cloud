package itcast.cloud.mall.services.seckill.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;

/**
 * <p>
 * 
 * </p>
 *
 * @author Yjson
 * @since 2026-08-06
 */
@Getter
@Setter
@ToString
@TableName("seckill_goods")
public class SeckillGoods implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    /**
     * spu ID
     */
    @TableField("spu_id")
    private String spuId;

    /**
     * sku ID
     */
    @TableField("sku_id")
    private String skuId;

    /**
     * 标题
     */
    @TableField("sku_name")
    private String skuName;

    /**
     * 商品图片
     */
    @TableField("image")
    private String image;

    /**
     * 原价格
     */
    @TableField("price")
    private Integer price;

    /**
     * 秒杀价格
     */
    @TableField("secki11_price")
    private Integer secki11Price;

    /**
     * 秒杀商品数
     */
    @TableField("num")
    private Integer num;

    /**
     * 剩余库存数
     */
    @TableField("store_count")
    private Integer storeCount;

    /**
     * 描述
     */
    @TableField("content")
    private String content;

    /**
     * 活动ID
     */
    @TableField("activity_id")
    private Integer activityId;
}
