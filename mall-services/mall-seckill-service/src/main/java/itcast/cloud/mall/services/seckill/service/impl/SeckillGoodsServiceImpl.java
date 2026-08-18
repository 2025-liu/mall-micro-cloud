package itcast.cloud.mall.services.seckill.service.impl;

import com.alibaba.spring.util.BeanUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsUpdateDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.seckill.domain.entity.SeckillGoods;
import itcast.cloud.mall.services.seckill.mapper.SeckillGoodsMapper;
import itcast.cloud.mall.services.seckill.service.ISeckillGoodsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-08-06
 */
@Service
@CacheConfig(cacheNames = "seckill-goods")
public class SeckillGoodsServiceImpl extends ServiceImpl<SeckillGoodsMapper, SeckillGoods> implements ISeckillGoodsService {

    /**
     * 按活动id查询
     *
     * @param activityId
     */
    @Cacheable(key = "#activityId",unless = "#result.isEmpty()")
    @Override
    public List<SeckillGoodsDTO> listByActivityId(Integer activityId) {

        LambdaQueryChainWrapper<SeckillGoods> wrapper = new LambdaQueryChainWrapper<>(baseMapper);
        List<SeckillGoods> list = wrapper.eq(SeckillGoods::getActivityId, activityId).list();
        return JsonUtils.toList(JsonUtils.toJson(list), SeckillGoodsDTO.class);
    }

    /**
     * 按活动id删除
     *
     * @param activityId
     */
    @CacheEvict(key = "activityId",allEntries = true)
    @Override
    public Boolean removeByActivityId(Integer activityId) {
        LambdaUpdateChainWrapper<SeckillGoods> wrapper = new LambdaUpdateChainWrapper<>(baseMapper);
        boolean removed = wrapper.eq(SeckillGoods::getActivityId, activityId).remove();
        return removed;
    }


    /**
     * 按活动id修改
     *
     * @param seckillGoods
     */
    @CacheEvict(key = "#p0.activityId",allEntries = true)
    @Override
    public Boolean updateByActivityId(SeckillGoodsUpdateDTO seckillGoods) {
        SeckillGoods seckillGoodsEntity = JsonUtils.toObj(JsonUtils.toJson(seckillGoods), SeckillGoods.class);
        LambdaUpdateChainWrapper<SeckillGoods> updateWrapper = new LambdaUpdateChainWrapper<>(baseMapper);
        boolean updated = updateWrapper.eq(SeckillGoods::getActivityId, seckillGoodsEntity.getActivityId()).update();
        return updated;
    }

    @Override
    public SeckillGoodsDTO updateByActivityIdAndSkuId(Integer activityId, String skuId) {
        SeckillGoods goods = baseMapper.selectOne(
                new LambdaQueryWrapper<SeckillGoods>()
                        .eq(SeckillGoods::getActivityId,activityId)
                        .eq(SeckillGoods::getSkuId, skuId)
        );
        return JsonUtils.toObj(JsonUtils.toJson(goods), SeckillGoodsDTO.class);
    }


}
