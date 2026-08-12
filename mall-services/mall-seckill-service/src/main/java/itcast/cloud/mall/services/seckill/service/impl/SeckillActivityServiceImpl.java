package itcast.cloud.mall.services.seckill.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import itcast.cloud.mall.api.seckill.dto.SeckillActivityDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.seckill.domain.entity.SeckillActivity;
import itcast.cloud.mall.services.seckill.mapper.SeckillActivityMapper;
import itcast.cloud.mall.services.seckill.service.ISeckillActivityService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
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
public class SeckillActivityServiceImpl extends ServiceImpl<SeckillActivityMapper, SeckillActivity> implements ISeckillActivityService {

    /**
     * 获取秒杀活动列表
     *
     * @return
     */
    @Override
    public List<SeckillActivityDTO> listActivity() {
        LambdaQueryChainWrapper<SeckillActivity> wrapper = new LambdaQueryChainWrapper<>(baseMapper);
        List<SeckillActivity> list= wrapper
                // 展示未结束的活动
                .gt(SeckillActivity::getEndTime, LocalDateTime.now())
                .orderByAsc(SeckillActivity::getStartTime)
                .last("limit 5") // 最多显示5条
                .list();
        return JsonUtils.toList(JsonUtils.toJson(list), SeckillActivityDTO.class);
    }

    /**
     * 获取当天的所有活动
     *
     * @return
     */
    @Override
    public List<SeckillActivityDTO> listAllByToday() {
        LambdaQueryChainWrapper<SeckillActivity> wrapper = new LambdaQueryChainWrapper<>(baseMapper);
        // 当天的一天的起止时间
        LocalDateTime startTime = LocalDateTime.now().withHour(0).withMinute(0).withSecond(0);
        LocalDateTime endTime = LocalDateTime.now().withHour(23).withMinute(59).withSecond(59);
        List<SeckillActivity> list = wrapper.between(SeckillActivity::getStartTime, startTime, endTime).list();
        return JsonUtils.toList(JsonUtils.toJson(list), SeckillActivityDTO.class);
    }
}
