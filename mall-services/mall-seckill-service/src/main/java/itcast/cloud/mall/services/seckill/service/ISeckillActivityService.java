package itcast.cloud.mall.services.seckill.service;

import itcast.cloud.mall.api.seckill.dto.SeckillActivityDTO;
import itcast.cloud.mall.services.seckill.domain.entity.SeckillActivity;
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
public interface ISeckillActivityService extends IService<SeckillActivity> {

    /**
     * 获取秒杀活动列表
     * @return
     */
    public List<SeckillActivityDTO> listActivity();

    /**
     * 获取当天的所有活动
     * @return
     */
    List<SeckillActivityDTO> listAllByToday();

}
