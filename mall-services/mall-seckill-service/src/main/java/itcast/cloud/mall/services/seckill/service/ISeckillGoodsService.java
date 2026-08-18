package itcast.cloud.mall.services.seckill.service;

import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsUpdateDTO;
import itcast.cloud.mall.services.seckill.domain.entity.SeckillGoods;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author Yjson
 * @since 2026-08-06
 */
public interface ISeckillGoodsService extends IService<SeckillGoods> {
    /**
     * 按活动id查询
     */
    List<SeckillGoodsDTO> listByActivityId(Integer activityId);
    /**
     * 按活动id删除
     */
    Boolean removeByActivityId(Integer activityId);
    /**
     * 按活动id修改
     */
    Boolean updateByActivityId(SeckillGoodsUpdateDTO seckillGoods);

    SeckillGoodsDTO updateByActivityIdAndSkuId(Integer activityId, String s);
}
