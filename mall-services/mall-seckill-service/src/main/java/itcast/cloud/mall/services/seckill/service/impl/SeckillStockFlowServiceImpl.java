package itcast.cloud.mall.services.seckill.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsUpdateDTO;
import itcast.cloud.mall.api.seckill.dto.StockDeductMessageDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.seckill.domain.entity.SeckillGoods;
import itcast.cloud.mall.services.seckill.domain.entity.SeckillStockFlow;
import itcast.cloud.mall.services.seckill.mapper.SeckillGoodsMapper;
import itcast.cloud.mall.services.seckill.mapper.SeckillStockFlowMapper;
import itcast.cloud.mall.services.seckill.service.ISeckillGoodsService;
import itcast.cloud.mall.services.seckill.service.ISeckillStockFlowService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Yjson
 * @date 2026/8/18 12:51
 */
@Slf4j
@Service
public class SeckillStockFlowServiceImpl extends ServiceImpl<SeckillStockFlowMapper, SeckillStockFlow> implements ISeckillStockFlowService {

    @Autowired
    private ISeckillGoodsService seckillGoodsService;
    @Autowired
    private SeckillGoodsMapper seckillGoodsMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordStockFlow(StockDeductMessageDTO dto) {
        // 1. 写入流水表（初始状态：0-待同步）
        SeckillStockFlow flow = new SeckillStockFlow();
        flow.setActivityId(dto.getActivityId());
        flow.setSkuId(String.valueOf(dto.getSkuId()));
        flow.setQuantity(dto.getQuantity());
        flow.setBeforeStock(dto.getBeforeStock());
        flow.setAfterStock(dto.getAfterStock());
        flow.setStatus(0);
        flow.setTransactionId(dto.getTransactionId());
        baseMapper.insert(flow); // MyBatis-Plus 返回自增 id，flow.id 已回填

        // 2. 原子更新库存（条件：仅当 DB 旧值 == 消息 beforeStock 时才更新，防乱序覆盖）
        boolean updated = seckillGoodsService.update(null, new LambdaUpdateWrapper<SeckillGoods>()
                .eq(SeckillGoods::getActivityId, dto.getActivityId())
                .eq(SeckillGoods::getSkuId, String.valueOf(dto.getSkuId()))
                .eq(SeckillGoods::getStoreCount, dto.getBeforeStock())   // 乐观并发控制
                .set(SeckillGoods::getStoreCount, dto.getAfterStock()));

        // 3. 更新流水状态
        if (updated) {
            flow.setStatus(1);    // 已同步
        } else {
            flow.setStatus(2);    // 同步失败（库存已被更新，旧消息被跳过）
        }
        baseMapper.updateById(flow);
    }
}
